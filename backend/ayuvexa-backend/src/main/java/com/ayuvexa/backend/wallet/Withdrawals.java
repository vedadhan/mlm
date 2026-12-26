package com.ayuvexa.backend.wallet;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.DateRange;
import com.ayuvexa.backend.common.FieldEncryption;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.compensation.PlanSettings;
import com.ayuvexa.backend.member.MemberReader;
import com.ayuvexa.backend.member.MemberView;
import com.ayuvexa.backend.wallet.WalletLedger.Event;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Income paid out to the member's bank account. The money leaves the wallet when it is requested, so it cannot
 * be spent twice while the request waits; a rejection puts it back.
 */
@Service
class Withdrawals {

	private static final String SELECT = """
			SELECT w.*, m.code AS member_code, m.name AS member_name
			FROM withdrawals w JOIN members m ON m.id = w.member_id
			""";

	private final JdbcClient jdbc;
	private final WalletLedger ledger;
	private final WalletMembers members;
	private final MemberReader reader;
	private final PlanSettings settings;
	private final FieldEncryption encryption;
	private final AuditLog audit;
	private final JsonMapper json;

	Withdrawals(JdbcClient jdbc, WalletLedger ledger, WalletMembers members, MemberReader reader,
			PlanSettings settings, FieldEncryption encryption, AuditLog audit, JsonMapper json) {
		this.jdbc = jdbc;
		this.ledger = ledger;
		this.members = members;
		this.reader = reader;
		this.settings = settings;
		this.encryption = encryption;
		this.audit = audit;
		this.json = json;
	}

	/** The account as it was when the member asked. In the database the number is encrypted. */
	record BankAccount(String accountName, String accountNumber, String ifsc, String bankName, String branch) {
	}

	/** @param bank missing in the reply to a new request, which is stored for repeats and must not hold account numbers */
	record Withdrawal(String id, String memberId, String memberName, BigDecimal amount, BigDecimal charges,
			BigDecimal net, Instant requestedAt, Instant processedAt, String status, String utr, String remark,
			@JsonInclude(JsonInclude.Include.NON_NULL) BankAccount bank) {
	}

	@Transactional
	Withdrawal request(String memberCode, Transfers.AmountInput input) {
		var plan = settings.load();
		BigDecimal amount = Money.positive(input.amount());
		BigDecimal minimum = plan.number("withdrawal.min");
		if (amount.compareTo(minimum) < 0) {
			throw ApiException.invalid("Minimum withdrawal is " + Money.rupees(minimum));
		}
		MemberView member = reader.get(memberCode);
		if (!kycAllows(member, plan.text("withdrawal.kyc_policy"))) {
			throw ApiException.invalid("Complete your KYC before requesting a withdrawal");
		}
		MemberView.Bank bank = member.bank();
		if (bank.accountNumber().isBlank() || bank.ifsc().isBlank()) {
			throw ApiException.invalid("Your bank details have not been added yet. Please contact support.");
		}
		BigDecimal charges = amount.multiply(plan.number("withdrawal.charge_rate")).setScale(0, RoundingMode.HALF_UP);
		long memberId = members.get(memberCode).id();
		String code = jdbc.sql("SELECT 'WDR' || nextval('withdrawal_code_seq')").query(String.class).single();
		var snapshot = new BankAccount(bank.accountName(), encrypt(bank.accountNumber(), code), bank.ifsc(),
				bank.bankName(), bank.branch());
		ledger.debit(memberId, WalletType.INCOME, amount, new Event("withdrawal", code, "Withdrawal to bank account"));
		jdbc.sql("""
				INSERT INTO withdrawals (code, member_id, amount, charges, net, bank_snapshot, status, requested_at)
				VALUES (:code, :member, :amount, :charges, :net, :bank::jsonb, 'PENDING', now())""")
			.param("code", code)
			.param("member", memberId)
			.param("amount", amount)
			.param("charges", charges)
			.param("net", amount.subtract(charges))
			.param("bank", json.writeValueAsString(snapshot))
			.update();
		return get(code, "", false);
	}

	List<Withdrawal> of(String memberCode) {
		return jdbc.sql(SELECT + "WHERE m.code = :code ORDER BY w.id DESC").param("code", memberCode)
			.query((row, n) -> map(row, true)).list();
	}

	/** @param period when it was paid or rejected; for a pending one, when it was requested */
	List<Withdrawal> all(String status, String memberCode, DateRange period) {
		return jdbc.sql(SELECT + """
				WHERE (:status = '' OR lower(w.status) = :status) AND (:member = '' OR m.code = :member)"""
				+ DateRange.sql("COALESCE(w.processed_at, w.requested_at)") + "ORDER BY w.id DESC")
			.param("status", Json.blankIfNull(status))
			.param("member", Json.blankIfNull(memberCode).trim().toUpperCase(Locale.ROOT))
			.param("from", period.from())
			.param("to", period.to())
			.query((row, n) -> map(row, true))
			.list();
	}

	/** Approve only after the bank transfer has been made. */
	@Transactional
	Withdrawal review(CurrentUser admin, String code, ReviewInput decision) {
		ReviewInput review = decision.clean();
		if (!review.approved() && review.remark() == null) {
			throw ApiException.invalid("Enter a reason for the rejection");
		}
		Withdrawal request = get(code, " FOR UPDATE OF w", false);
		if (!request.status().equals("pending")) {
			throw ApiException.conflict("This request has already been reviewed");
		}
		// The current screen does not ask for the bank's reference yet
		String utr = !review.approved() ? null : review.utr() != null ? review.utr() : "PAY" + code.substring(3);
		jdbc.sql("""
				UPDATE withdrawals SET status = upper(:status), utr = :utr, remark = :remark, reviewed_by = :admin,
				  processed_at = now() WHERE code = :code""")
			.param("status", review.status())
			.param("utr", utr)
			.param("remark", review.remark())
			.param("admin", admin.userId())
			.param("code", code)
			.update();
		if (!review.approved()) {
			ledger.credit(members.get(request.memberId()).id(), WalletType.INCOME, request.amount(),
					new Event("withdrawal-reversal", code, "Withdrawal rejected, amount returned"));
		}
		audit.record(admin, review.approved() ? "withdrawal.approve" : "withdrawal.reject", "withdrawal", code,
				Map.of("status", "pending"), Map.of("status", review.status(), "memberId", request.memberId(),
						"amount", request.amount(), "utr", Json.blankIfNull(utr), "remark", Json.blankIfNull(review.remark())));
		return get(code, "", true);
	}

	private static boolean kycAllows(MemberView member, String policy) {
		return policy.equals("ANY") ? member.kyc().aadhaar().status().equals("approved")
				|| member.kyc().bank().status().equals("approved") : member.kycStatus().equals("approved");
	}

	private Withdrawal get(String code, String lock, boolean withBank) {
		return jdbc.sql(SELECT + "WHERE w.code = :code" + lock).param("code", code)
			.query((row, n) -> map(row, withBank)).optional()
			.orElseThrow(() -> ApiException.notFound("Withdrawal not found"));
	}

	private Withdrawal map(ResultSet row, boolean withBank) throws SQLException {
		String code = row.getString("code");
		Timestamp processed = row.getTimestamp("processed_at");
		BankAccount bank = null;
		if (withBank) {
			BankAccount stored = json.readValue(row.getString("bank_snapshot"), BankAccount.class);
			bank = new BankAccount(stored.accountName(), decrypt(stored.accountNumber(), code), stored.ifsc(),
					stored.bankName(), stored.branch());
		}
		return new Withdrawal(code, row.getString("member_code"), row.getString("member_name"),
				row.getBigDecimal("amount"), row.getBigDecimal("charges"), row.getBigDecimal("net"),
				row.getTimestamp("requested_at").toInstant(), processed == null ? null : processed.toInstant(),
				Json.lower(row.getString("status")), row.getString("utr"), row.getString("remark"), bank);
	}

	private String encrypt(String number, String code) {
		return Base64.getEncoder().encodeToString(encryption.encrypt(number, "withdrawal:" + code));
	}

	private String decrypt(String stored, String code) {
		return encryption.decrypt(Base64.getDecoder().decode(stored), "withdrawal:" + code);
	}

}
