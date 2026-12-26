package com.ayuvexa.backend.network;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;

import com.ayuvexa.backend.common.Company;
import com.ayuvexa.backend.common.Json;

/** What a member may see about others in their team. */
public record MemberSummary(String id, String name, String mobile, String city, String state, String position,
		String sponsorId, String sponsorName, String parentId, Instant joinedAt, Instant activatedAt, String status,
		int rankLevel, long selfBv, long leftBv, long rightBv, int leftCount, int rightCount, long carryForwardLeftBv,
		long carryForwardRightBv, BigDecimal packageAmount) {

	/** Expects the member row to be called {@code m}, joined with {@link #JOINS}. */
	static final String COLUMNS = """
			m.code, m.name, m.mobile, m.city, m.state, m.position, m.joined_at, m.activated_at, m.status, m.rank_level,
			m.self_bv, m.left_bv, m.right_bv, m.left_count, m.right_count,
			m.carry_forward_left_bv, m.carry_forward_right_bv,
			sponsor.code AS sponsor_code, sponsor.name AS sponsor_name, parent.code AS parent_code,
			(SELECT a.amount FROM activations a WHERE a.member_id = m.id ORDER BY a.activated_at DESC LIMIT 1) AS package_amount
			""";

	static final String JOINS = """
			LEFT JOIN members sponsor ON sponsor.id = m.sponsor_id
			LEFT JOIN members parent ON parent.id = m.parent_id
			""";

	static MemberSummary from(ResultSet row, int n) throws SQLException {
		String sponsor = row.getString("sponsor_code");
		var activated = row.getTimestamp("activated_at");
		return new MemberSummary(row.getString("code"), row.getString("name"), row.getString("mobile"),
				Json.blankIfNull(row.getString("city")), Json.blankIfNull(row.getString("state")),
				Json.lower(row.getString("position")), sponsor == null ? Company.ID : sponsor,
				sponsor == null ? Company.NAME : row.getString("sponsor_name"), row.getString("parent_code"),
				row.getTimestamp("joined_at").toInstant(), activated == null ? null : activated.toInstant(),
				Json.lower(row.getString("status")), row.getInt("rank_level"), row.getLong("self_bv"),
				row.getLong("left_bv"), row.getLong("right_bv"), row.getInt("left_count"), row.getInt("right_count"),
				row.getLong("carry_forward_left_bv"), row.getLong("carry_forward_right_bv"),
				row.getBigDecimal("package_amount"));
	}

}
