package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;

import com.ayuvexa.backend.common.Json;
import com.fasterxml.jackson.annotation.JsonInclude;

/** @param memberName only for administrators; the fields after it depend on the type */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Income(String id, String type, String description, Instant date, BigDecimal gross, BigDecimal tds,
		BigDecimal adminCharge, BigDecimal net, String memberId, String status, String memberName, Long matchedBv,
		String gift, String fromMemberId, Long baseBv) {

	static final String SELECT = """
			SELECT i.*, m.code AS member_code, m.name AS member_name, source.code AS source_code
			FROM incomes i JOIN members m ON m.id = i.member_id LEFT JOIN members source ON source.id = i.source_member_id
			WHERE i.status <> 'CANCELLED' """ + " ";

	static final String NEWEST_FIRST = " ORDER BY i.income_date DESC, i.id DESC";

	static Income map(ResultSet row, boolean withName) throws SQLException {
		return new Income(row.getString("code"), row.getString("type"), row.getString("description"),
				row.getTimestamp("income_date").toInstant(), row.getBigDecimal("gross"), row.getBigDecimal("tds"),
				row.getBigDecimal("admin_charge"), row.getBigDecimal("net"), row.getString("member_code"),
				Json.lower(row.getString("status")), withName ? row.getString("member_name") : null,
				row.getObject("matched_bv", Long.class), row.getString("gift"), row.getString("source_code"),
				row.getObject("base_bv", Long.class));
	}

}
