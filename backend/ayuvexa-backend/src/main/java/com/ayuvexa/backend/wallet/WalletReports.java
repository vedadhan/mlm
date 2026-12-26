package com.ayuvexa.backend.wallet;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import com.ayuvexa.backend.common.DateRange;
import com.ayuvexa.backend.common.Json;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class WalletReports {

	private static final String PERIOD = DateRange.sql("e.entry_date");

	private final JdbcClient jdbc;

	WalletReports(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	record IncomeSummary(BigDecimal balance, BigDecimal credited, BigDecimal debited, BigDecimal pendingWithdrawal) {
	}

	record TopupSummary(BigDecimal balance, BigDecimal credited, BigDecimal debited, BigDecimal pendingRequests) {
	}

	record ShoppingSummary(BigDecimal balance, BigDecimal credited, BigDecimal debited) {
	}

	record Entry(String id, Instant date, String description, String type, BigDecimal amount, String ref,
			String source, BigDecimal balance) {
	}

	/** @param type {@code credit} or {@code debit}; null fields do not filter */
	record EntryFilter(String type, String source, LocalDate from, LocalDate to) {
	}

	record Transaction(String id, String ref, Instant date, String memberId, String memberName, String category,
			String description, String type, BigDecimal amount) {
	}

	private record Totals(BigDecimal balance, BigDecimal credited, BigDecimal debited) {
	}

	IncomeSummary income(String memberCode) {
		Totals t = totals(memberCode, WalletType.INCOME);
		return new IncomeSummary(t.balance(), t.credited(), t.debited(), pending("withdrawals", memberCode));
	}

	TopupSummary topup(String memberCode) {
		Totals t = totals(memberCode, WalletType.TOPUP);
		return new TopupSummary(t.balance(), t.credited(), t.debited(), pending("fund_requests", memberCode));
	}

	ShoppingSummary shopping(String memberCode) {
		Totals t = totals(memberCode, WalletType.SHOPPING);
		return new ShoppingSummary(t.balance(), t.credited(), t.debited());
	}

	private Totals totals(String memberCode, WalletType type) {
		return jdbc.sql("""
				SELECT w.balance,
				       COALESCE(SUM(e.amount) FILTER (WHERE e.type = 'CREDIT'), 0) AS credited,
				       COALESCE(SUM(e.amount) FILTER (WHERE e.type = 'DEBIT'), 0) AS debited
				FROM wallets w JOIN members m ON m.id = w.member_id LEFT JOIN wallet_entries e ON e.wallet_id = w.id
				WHERE m.code = :code AND w.type = :type GROUP BY w.id""")
			.param("code", memberCode).param("type", type.name()).query(Totals.class).single();
	}

	/** @param table a constant from this class, never user input */
	private BigDecimal pending(String table, String memberCode) {
		return jdbc.sql("SELECT COALESCE(SUM(r.amount), 0) FROM " + table
				+ " r JOIN members m ON m.id = r.member_id WHERE m.code = :code AND r.status = 'PENDING'")
			.param("code", memberCode).query(BigDecimal.class).single();
	}

	/** Newest first. IDs are given while the wallet is locked, so they follow the running balance exactly. */
	List<Entry> entries(String memberCode, WalletType type, EntryFilter filter) {
		return jdbc.sql("""
				SELECT e.* FROM wallet_entries e JOIN wallets w ON w.id = e.wallet_id JOIN members m ON m.id = w.member_id
				WHERE m.code = :code AND w.type = :wallet
				  AND (:type = '' OR lower(e.type) = :type) AND (:source = '' OR e.source = :source)""" + PERIOD
				+ "ORDER BY e.id DESC")
			.param("code", memberCode)
			.param("wallet", type.name())
			.param("type", Json.blankIfNull(filter.type()).toLowerCase(Locale.ROOT))
			.param("source", Json.blankIfNull(filter.source()))
			.param("from", filter.from())
			.param("to", filter.to())
			.query((row, n) -> new Entry(row.getString("code"), row.getTimestamp("entry_date").toInstant(),
					row.getString("description"), Json.lower(row.getString("type")), row.getBigDecimal("amount"),
					row.getString("ref"), row.getString("source"), row.getBigDecimal("balance_after")))
			.list();
	}

	/** Every wallet movement in the company, newest first. */
	List<Transaction> transactions(String category, String memberCode, LocalDate from, LocalDate to) {
		return jdbc.sql("""
				SELECT e.*, w.type AS wallet, m.code AS member_code, m.name AS member_name
				FROM wallet_entries e JOIN wallets w ON w.id = e.wallet_id JOIN members m ON m.id = w.member_id
				WHERE (:member = '' OR m.code = :member)""" + PERIOD + "ORDER BY e.id DESC")
			.param("member", Json.blankIfNull(memberCode).trim().toUpperCase(Locale.ROOT))
			.param("from", from)
			.param("to", to)
			.query((row, n) -> {
				String source = row.getString("source");
				String type = Json.lower(row.getString("type"));
				String ref = row.getString("ref") + suffix(source, type, row.getString("code"))
						+ (row.getString("wallet").equals("SHOPPING") ? "-S" : "");
				return new Transaction(ref, ref, row.getTimestamp("entry_date").toInstant(),
						row.getString("member_code"), row.getString("member_name"), category(source),
						row.getString("description"), type, row.getBigDecimal("amount"));
			})
			.list()
			.stream()
			.filter(row -> category == null || category.isBlank() || Objects.equals(row.category(), category))
			.toList();
	}

	private static String category(String source) {
		return switch (source) {
			case "fund-request" -> "Fund added";
			case "withdrawal", "withdrawal-reversal" -> "Withdrawal";
			case "transfer" -> "Transfer";
			case "order", "order-refund" -> "Purchase";
			case "conversion" -> "Income to top-up";
			case "activation" -> "Activation";
			case "opening", "adjustment" -> "Adjustment";
			default -> "Income";
		};
	}

	/** One event can give several rows, and the page needs a different ID for each. */
	private static String suffix(String source, String type, String entryCode) {
		return switch (source) {
			case "transfer", "conversion" -> type.equals("debit") ? "-D" : "-C";
			case "withdrawal-reversal", "order-refund" -> "-R";
			case "opening", "adjustment" -> "-" + entryCode;
			default -> "";
		};
	}

}
