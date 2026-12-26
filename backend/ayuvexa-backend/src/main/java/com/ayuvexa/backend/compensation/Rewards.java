package com.ayuvexa.backend.compensation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The gifts that come with a rank, from promotion to delivery. */
@Service
class Rewards {

	private static final String SELECT = """
			SELECT a.*, m.code AS member_code, m.name AS member_name, r.name AS rank_name
			FROM member_ranks a JOIN members m ON m.id = a.member_id JOIN ranks r ON r.level = a.rank_level
			""";

	private final JdbcClient jdbc;
	private final AuditLog audit;

	Rewards(JdbcClient jdbc, AuditLog audit) {
		this.jdbc = jdbc;
		this.audit = audit;
	}

	/** @param status pending or delivered */
	record Reward(String id, String memberId, String memberName, int rankLevel, String rankName, String gift,
			Instant achievedAt, String status, Instant deliveredAt, String remark) {
	}

	/** @param status pending (not reached yet), achieved or delivered */
	record RewardStatus(int rankLevel, String rankName, String gift, long requiredBv, long leftBv, long rightBv,
			String status, Instant achievedAt, Instant deliveredAt) {
	}

	List<Reward> all() {
		return jdbc.sql(SELECT + "ORDER BY a.achieved_at DESC, a.id DESC").query(Rewards::map).list();
	}

	/** Every rank, lowest first, with how far the member has come. */
	List<RewardStatus> of(String memberCode) {
		return jdbc.sql("""
				SELECT r.level, r.name, COALESCE(a.gift, r.gift) AS gift, r.promo_bv,
				       m.rank_left_bv AS left_bv, m.rank_right_bv AS right_bv,
				       CASE a.delivery_status WHEN 'DELIVERED' THEN 'delivered' WHEN 'PENDING' THEN 'achieved' ELSE 'pending' END AS status,
				       a.achieved_at, a.delivered_at
				FROM members m CROSS JOIN ranks r LEFT JOIN member_ranks a ON a.member_id = m.id AND a.rank_level = r.level
				WHERE m.code = :code ORDER BY r.level""")
			.param("code", memberCode)
			.query((row, n) -> new RewardStatus(row.getInt("level"), row.getString("name"), row.getString("gift"),
					row.getLong("promo_bv"), row.getLong("left_bv"), row.getLong("right_bv"), row.getString("status"),
					instant(row, "achieved_at"), instant(row, "delivered_at")))
			.list();
	}

	@Transactional
	Reward deliver(CurrentUser admin, String code, String remark) {
		String note = remark == null || remark.isBlank() ? null : remark.trim();
		if (note != null && note.length() > 255) {
			throw ApiException.invalid("Use at most 255 characters for the remark");
		}
		int delivered = jdbc.sql("""
				UPDATE member_ranks SET delivery_status = 'DELIVERED', delivered_at = now(), remark = :remark
				WHERE code = :code AND delivery_status = 'PENDING'""").param("remark", note).param("code", code).update();
		Reward reward = jdbc.sql(SELECT + "WHERE a.code = :code").param("code", code).query(Rewards::map).optional()
			.orElseThrow(() -> ApiException.notFound("Reward not found"));
		if (delivered == 0) {
			throw ApiException.conflict("This reward is already delivered");
		}
		audit.record(admin, "reward.deliver", "reward", code, Map.of("status", "pending"), reward);
		return reward;
	}

	private static Reward map(ResultSet row, int n) throws SQLException {
		return new Reward(row.getString("code"), row.getString("member_code"), row.getString("member_name"),
				row.getInt("rank_level"), row.getString("rank_name"), row.getString("gift"), instant(row, "achieved_at"),
				Json.lower(row.getString("delivery_status")), instant(row, "delivered_at"), row.getString("remark"));
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		Timestamp value = row.getTimestamp(column);
		return value == null ? null : value.toInstant();
	}

}
