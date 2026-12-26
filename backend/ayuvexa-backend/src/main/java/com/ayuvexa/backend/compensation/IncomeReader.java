package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.util.List;
import java.util.Locale;

import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.common.DateRange;
import com.ayuvexa.backend.common.Json;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class IncomeReader {

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

	private final JdbcClient jdbc;

	IncomeReader(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * One closing of one member. {@code percent} and {@code cappedAmount} explain an amount below the matched BV.
	 * @param net after TDS and the admin charge
	 * @param memberId and the name: only for administrators
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record MatchingRow(String id, String week, Instant from, Instant to, long newLeft, long newRight, long leftBv,
			long rightBv, long matchedBv, long carryLeft, long carryRight, BigDecimal amount, BigDecimal percent,
			BigDecimal cappedAmount, BigDecimal net, String memberId, String memberName) {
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
		return matching(memberCode, DateRange.ALL, false);
	}

	/** @param period only closings that began in it; a blank member code means everyone */
	List<MatchingRow> matching(String memberCode, DateRange period, boolean withMember) {
		return jdbc.sql("""
				SELECT c.*, r.run_type, r.period_start, r.period_end, m.code AS member_code, m.name AS member_name,
				       COALESCE(i.net, 0) AS net
				FROM matching_closings c JOIN closing_runs r ON r.id = c.run_id JOIN members m ON m.id = c.member_id
				LEFT JOIN incomes i ON i.source_key = 'MATCH:' || to_char(r.period_start, 'YYYY-MM-DD') || ':' || m.code
				WHERE (:code = '' OR m.code = :code) AND (:from::date IS NULL OR r.period_start >= :from::date)
				  AND (:to::date IS NULL OR r.period_start <= :to::date)
				ORDER BY r.period_start DESC, c.id DESC""")
			.param("code", Json.blankIfNull(memberCode).trim().toUpperCase(Locale.ROOT))
			.param("from", period.from())
			.param("to", period.to())
			.query((row, n) -> matchingRow(row, withMember))
			.list();
	}

	private static MatchingRow matchingRow(ResultSet row, boolean withMember) throws SQLException {
		LocalDate start = row.getObject("period_start", LocalDate.class);
		return new MatchingRow("WK" + row.getLong("id"), label(ClosingType.valueOf(row.getString("run_type")), start),
				BusinessTime.startOf(start), BusinessTime.startOf(row.getObject("period_end", LocalDate.class)),
				row.getLong("new_left"), row.getLong("new_right"), row.getLong("left_bv"), row.getLong("right_bv"),
				row.getLong("matched_bv"), row.getLong("carry_left"), row.getLong("carry_right"),
				row.getBigDecimal("amount"), row.getBigDecimal("match_percent"), row.getBigDecimal("capped_amount"),
				row.getBigDecimal("net"), withMember ? row.getString("member_code") : null,
				withMember ? row.getString("member_name") : null);
	}

	/** Week 51, by the calendar; or 14 Dec for a daily closing. */
	static String label(ClosingType type, LocalDate start) {
		return type == ClosingType.WEEKLY ? "Week " + start.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) : DAY.format(start);
	}

}
