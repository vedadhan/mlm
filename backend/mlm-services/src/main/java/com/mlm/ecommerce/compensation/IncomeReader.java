package com.mlm.ecommerce.compensation;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.util.List;
import java.util.Locale;

import com.mlm.ecommerce.common.BusinessTime;
import com.mlm.ecommerce.common.Json;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class IncomeReader {

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

	private final JdbcClient jdbc;

	IncomeReader(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** One closing of one member. {@code percent} and {@code cappedAmount} explain an amount below the matched BV. */
	record MatchingRow(String id, String week, Instant from, Instant to, long newLeft, long newRight, long leftBv,
			long rightBv, long matchedBv, long carryLeft, long carryRight, BigDecimal amount, BigDecimal percent,
			BigDecimal cappedAmount) {
	}

	/** Blank or missing filters do not filter. */
	public record Filter(String memberId, String type, String status) {
	}

	public List<Income> of(String memberCode, String type, String status) {
		return find(new Filter(memberCode, type, status), false);
	}

	public List<Income> recent(String memberCode, int limit) {
		return jdbc.sql(Income.SELECT + "AND m.code = :member" + Income.NEWEST_FIRST + " LIMIT :limit")
			.param("member", memberCode).param("limit", limit).query((row, n) -> Income.map(row, false)).list();
	}

	/** For administrators, with names. */
	public List<Income> all(Filter filter) {
		return find(filter, true);
	}

	List<Income> bySource(List<String> keys) {
		return jdbc.sql(Income.SELECT + "AND i.source_key = ANY(:keys)" + Income.NEWEST_FIRST)
			.param("keys", keys.toArray(String[]::new)).query((row, n) -> Income.map(row, true)).list();
	}

	private List<Income> find(Filter filter, boolean withName) {
		return jdbc.sql(Income.SELECT + """
				AND (:member = '' OR m.code = :member) AND (:type = '' OR i.type = :type)
				AND (:status = '' OR lower(i.status) = :status)""" + Income.NEWEST_FIRST)
			.param("member", Json.blankIfNull(filter.memberId()).trim().toUpperCase(Locale.ROOT))
			.param("type", Json.blankIfNull(filter.type()))
			.param("status", Json.blankIfNull(filter.status()))
			.query((row, n) -> Income.map(row, withName))
			.list();
	}

	List<MatchingRow> matching(String memberCode) {
		return jdbc.sql("""
				SELECT c.*, r.run_type, r.period_start, r.period_end
				FROM matching_closings c JOIN closing_runs r ON r.id = c.run_id JOIN members m ON m.id = c.member_id
				WHERE m.code = :code ORDER BY r.period_start DESC""")
			.param("code", memberCode)
			.query(IncomeReader::matchingRow)
			.list();
	}

	private static MatchingRow matchingRow(ResultSet row, int n) throws SQLException {
		LocalDate start = row.getObject("period_start", LocalDate.class);
		return new MatchingRow("WK" + row.getLong("id"), label(ClosingType.valueOf(row.getString("run_type")), start),
				BusinessTime.startOf(start), BusinessTime.startOf(row.getObject("period_end", LocalDate.class)),
				row.getLong("new_left"), row.getLong("new_right"), row.getLong("left_bv"), row.getLong("right_bv"),
				row.getLong("matched_bv"), row.getLong("carry_left"), row.getLong("carry_right"),
				row.getBigDecimal("amount"), row.getBigDecimal("match_percent"), row.getBigDecimal("capped_amount"));
	}

	/** Week 51, by the calendar; or 14 Dec for a daily closing. */
	static String label(ClosingType type, LocalDate start) {
		return type == ClosingType.WEEKLY ? "Week " + start.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) : DAY.format(start);
	}

}
