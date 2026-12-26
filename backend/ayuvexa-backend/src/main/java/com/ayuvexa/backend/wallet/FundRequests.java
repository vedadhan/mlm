package com.ayuvexa.backend.wallet;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.StoredFiles;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.compensation.PlanSettings;
import com.ayuvexa.backend.wallet.WalletLedger.Event;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Payments members made to the company's bank account, credited once an administrator has verified them. */
@Service
class FundRequests {

	private static final List<String> MODES = List.of("UPI", "NEFT", "IMPS", "RTGS");

	private static final String SELECT = """
			SELECT r.*, m.code AS member_code, m.name AS member_name
			FROM fund_requests r JOIN members m ON m.id = r.member_id
			""";

	private final JdbcClient jdbc;
	private final WalletLedger ledger;
	private final WalletMembers members;
	private final PlanSettings settings;
	private final AuditLog audit;
	private final StoredFiles files;

	FundRequests(JdbcClient jdbc, WalletLedger ledger, WalletMembers members, PlanSettings settings, AuditLog audit,
			StoredFiles files) {
		this.jdbc = jdbc;
		this.ledger = ledger;
		this.members = members;
		this.settings = settings;
		this.audit = audit;
		this.files = files;
	}

	record FundInput(BigDecimal amount, String mode, String utr) {
	}

	/** @param receiptUrl null until the member adds a picture or PDF of the payment */
	record FundRequest(String id, String memberId, String memberName, BigDecimal amount, String mode, String utr,
			Instant requestedAt, String status, String remark, String receiptUrl) {
	}

	@Transactional
	FundRequest submit(String memberCode, FundInput input) {
		var member = members.get(memberCode);
		BigDecimal amount = Money.positive(input.amount());
		BigDecimal minimum = settings.load().number("fund_request.min");
		if (amount.compareTo(minimum) < 0) {
			throw ApiException.invalid("Minimum amount is " + Money.rupees(minimum));
		}
		if (!MODES.contains(input.mode())) {
			throw ApiException.invalid("Select a payment mode");
		}
		// Stored in one form, so "upi 123456" and "UPI123456" are recognised as the same payment
		String utr = Json.blankIfNull(input.utr()).replaceAll("\\s", "").toUpperCase(Locale.ROOT);
		if (utr.length() < 6 || utr.length() > 60) {
			throw ApiException.invalid("Enter the UTR / transaction reference");
		}
		try {
			String code = jdbc.sql("""
					INSERT INTO fund_requests (code, member_id, amount, mode, utr, status, requested_at)
					VALUES ('FR' || nextval('fund_request_code_seq'), :member, :amount, :mode, :utr, 'PENDING', now())
					RETURNING code""")
				.param("member", member.id())
				.param("amount", amount)
				.param("mode", input.mode())
				.param("utr", utr)
				.query(String.class)
				.single();
			return get(code, "");
		}
		catch (DuplicateKeyException ex) {
			throw ApiException.invalid("This payment reference has already been submitted");
		}
	}

	/** Until the request is reviewed, a new receipt replaces the earlier one. */
	@Transactional
	FundRequest attachReceipt(String memberCode, String code, MultipartFile file) {
		StoredFiles.Upload receipt = StoredFiles.imageOrPdf(file);
		FundRequest request = get(code, " FOR UPDATE OF r");
		if (!request.memberId().equals(memberCode)) {
			throw notFound();
		}
		if (!request.status().equals("pending")) {
			throw ApiException.conflict("This request has already been reviewed");
		}
		jdbc.sql("UPDATE fund_requests SET receipt_file_id = :file WHERE code = :code")
			.param("file", files.save("receipts", receipt)).param("code", code).update();
		return get(code, "");
	}

	StoredFiles.StoredFile receipt(String memberCode, String code) {
		return jdbc.sql("""
				SELECT f.storage_key, f.file_name, f.content_type
				FROM fund_requests r JOIN stored_files f ON f.id = r.receipt_file_id JOIN members m ON m.id = r.member_id
				WHERE r.code = :code AND m.code = :member""")
			.param("code", code).param("member", memberCode).query(StoredFiles.StoredFile.class).optional()
			.orElseThrow(() -> ApiException.notFound("No receipt was uploaded for this request"));
	}

	List<FundRequest> of(String memberCode) {
		return jdbc.sql(SELECT + "WHERE m.code = :code ORDER BY r.id DESC").param("code", memberCode)
			.query(FundRequests::map).list();
	}

	List<FundRequest> all(String status) {
		return jdbc.sql(SELECT + "WHERE :status = '' OR lower(r.status) = :status ORDER BY r.id DESC")
			.param("status", Json.blankIfNull(status)).query(FundRequests::map).list();
	}

	@Transactional
	FundRequest review(CurrentUser admin, String code, ReviewInput decision) {
		ReviewInput review = decision.clean();
		FundRequest request = get(code, " FOR UPDATE OF r");
		if (!request.status().equals("pending")) {
			throw ApiException.conflict("This request has already been reviewed");
		}
		jdbc.sql("""
				UPDATE fund_requests SET status = upper(:status), remark = :remark, reviewed_by = :admin, reviewed_at = now()
				WHERE code = :code""")
			.param("status", review.status())
			.param("remark", review.remark())
			.param("admin", admin.userId())
			.param("code", code)
			.update();
		if (review.approved()) {
			ledger.credit(members.get(request.memberId()).id(), WalletType.TOPUP, request.amount(), new Event(
					"fund-request", code, "Fund added via %s (%s)".formatted(request.mode(), request.utr())));
		}
		audit.record(admin, review.approved() ? "fund-request.approve" : "fund-request.reject", "fund-request", code,
				Map.of("status", "pending"), Map.of("status", review.status(), "memberId", request.memberId(),
						"amount", request.amount(), "remark", Json.blankIfNull(review.remark())));
		return get(code, "");
	}

	private FundRequest get(String code, String lock) {
		return jdbc.sql(SELECT + "WHERE r.code = :code" + lock).param("code", code).query(FundRequests::map).optional()
			.orElseThrow(FundRequests::notFound);
	}

	private static ApiException notFound() {
		return ApiException.notFound("Fund request not found");
	}

	private static FundRequest map(ResultSet row, int n) throws SQLException {
		String code = row.getString("code");
		String member = row.getString("member_code");
		return new FundRequest(code, member, row.getString("member_name"),
				row.getBigDecimal("amount"), row.getString("mode"), row.getString("utr"),
				row.getTimestamp("requested_at").toInstant(), Json.lower(row.getString("status")),
				row.getString("remark"), row.getObject("receipt_file_id") == null ? null
						: "/api/members/" + member + "/fund-requests/" + code + "/receipt");
	}

}
