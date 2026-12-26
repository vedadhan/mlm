package com.mlm.ecommerce.wallet;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import com.mlm.ecommerce.common.error.ApiException;
import com.mlm.ecommerce.wallet.WalletLedger.Event;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Top-up funds sent to another member, and income moved to the member's own top-up wallet. */
@Service
class Transfers {

	private final JdbcClient jdbc;
	private final WalletLedger ledger;
	private final WalletMembers members;

	Transfers(JdbcClient jdbc, WalletLedger ledger, WalletMembers members) {
		this.jdbc = jdbc;
		this.ledger = ledger;
		this.members = members;
	}

	record TransferInput(String toId, BigDecimal amount, String remark) {
	}

	record Transfer(String id, String fromId, String toId, String toName, BigDecimal amount, Instant date,
			String remark) {
	}

	record AmountInput(BigDecimal amount) {
	}

	record Conversion(String id, String memberId, BigDecimal amount, Instant date) {
	}

	@Transactional
	Transfer send(String fromCode, TransferInput input) {
		var from = members.get(fromCode);
		if (input.toId() == null || input.toId().isBlank()) {
			throw ApiException.invalid("Enter a valid member ID");
		}
		var to = members.get(input.toId().trim().toUpperCase(Locale.ROOT));
		if (to.id() == from.id()) {
			throw ApiException.invalid("You cannot transfer to your own ID");
		}
		BigDecimal amount = Money.positive(input.amount());
		String remark = input.remark() == null ? "" : input.remark().trim();
		if (remark.length() > 255) {
			throw ApiException.invalid("Use at most 255 characters for the remark");
		}
		ledger.lockAll(from.id(), to.id());
		String code = jdbc.sql("""
				INSERT INTO fund_transfers (code, from_member_id, to_member_id, amount, remark, transferred_at)
				VALUES ('TRF' || nextval('transfer_code_seq'), :from, :to, :amount, :remark, now()) RETURNING code""")
			.param("from", from.id())
			.param("to", to.id())
			.param("amount", amount)
			.param("remark", remark)
			.query(String.class)
			.single();
		ledger.debit(from.id(), WalletType.TOPUP, amount,
				new Event("transfer", code, "Transfer to %s (%s)".formatted(to.name(), to.code())));
		ledger.credit(to.id(), WalletType.TOPUP, amount,
				new Event("transfer", code, "Transfer from %s (%s)".formatted(from.name(), from.code())));
		return sent(fromCode, code).get(0);
	}

	List<Transfer> sent(String fromCode) {
		return sent(fromCode, "");
	}

	private List<Transfer> sent(String fromCode, String code) {
		return jdbc.sql("""
				SELECT t.code AS id, f.code AS from_id, r.code AS to_id, r.name AS to_name, t.amount,
				       t.transferred_at AS date, t.remark
				FROM fund_transfers t JOIN members f ON f.id = t.from_member_id JOIN members r ON r.id = t.to_member_id
				WHERE f.code = :from AND (:code = '' OR t.code = :code) ORDER BY t.id DESC""")
			.param("from", fromCode)
			.param("code", code)
			.query((row, n) -> new Transfer(row.getString("id"), row.getString("from_id"), row.getString("to_id"),
					row.getString("to_name"), row.getBigDecimal("amount"), row.getTimestamp("date").toInstant(),
					row.getString("remark")))
			.list();
	}

	@Transactional
	Conversion convert(String memberCode, AmountInput input) {
		var member = members.get(memberCode);
		BigDecimal amount = Money.positive(input.amount());
		ledger.lockAll(member.id(), member.id());
		String code = jdbc.sql("""
				INSERT INTO wallet_conversions (code, member_id, amount, converted_at)
				VALUES ('CNV' || nextval('conversion_code_seq'), :member, :amount, now()) RETURNING code""")
			.param("member", member.id()).param("amount", amount).query(String.class).single();
		ledger.debit(member.id(), WalletType.INCOME, amount, new Event("conversion", code, "Moved to top-up wallet"));
		ledger.credit(member.id(), WalletType.TOPUP, amount, new Event("conversion", code, "Received from income wallet"));
		return conversions(memberCode, code).get(0);
	}

	List<Conversion> conversions(String memberCode) {
		return conversions(memberCode, "");
	}

	private List<Conversion> conversions(String memberCode, String code) {
		return jdbc.sql("""
				SELECT c.code, m.code AS member_code, c.amount, c.converted_at
				FROM wallet_conversions c JOIN members m ON m.id = c.member_id
				WHERE m.code = :member AND (:code = '' OR c.code = :code) ORDER BY c.id DESC""")
			.param("member", memberCode)
			.param("code", code)
			.query((row, n) -> new Conversion(row.getString("code"), row.getString("member_code"),
					row.getBigDecimal("amount"), row.getTimestamp("converted_at").toInstant()))
			.list();
	}

}
