package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;

import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.common.error.ApiException;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class Ranks {

	private final JdbcClient jdbc;
	private final Clock clock;

	Ranks(JdbcClient jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	/** @param qualifyDp only the first three ranks have this condition */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Rank(int level, String name, BigDecimal qualifyDp, long selfBv, long promoBv, BigDecimal growthBonus,
			long maintBv, BigDecimal maintBonus, String gift, String giftIcon) {
	}

	/**
	 * All volumes are those that count for ranks: orders from their delivery on, and activations.
	 * @param current null when unranked; {@code next} is null at the top
	 */
	public record RankProgress(Rank current, Rank next, long selfBv, BigDecimal selfDp, long leftBv, long rightBv,
			long monthLeftBv, long monthRightBv, boolean maintained) {
	}

	private record Totals(int rankLevel, long selfBv, BigDecimal selfDp, long leftBv, long rightBv, long monthLeft,
			long monthRight) {
	}

	public List<Rank> all() {
		return jdbc.sql("""
				SELECT level, name, qualify_dp, self_bv, promo_bv, growth_bonus, maint_bv, maint_bonus, gift, gift_icon
				FROM ranks ORDER BY level""").query(Rank.class).list();
	}

	public RankProgress progress(String memberCode) {
		Totals t = jdbc.sql("""
				SELECT m.rank_level, m.rank_self_bv AS self_bv, m.rank_self_dp AS self_dp,
				       m.rank_left_bv AS left_bv, m.rank_right_bv AS right_bv,
				       COALESCE(p.left_bv, 0) AS month_left, COALESCE(p.right_bv, 0) AS month_right
				FROM members m
				LEFT JOIN member_period_bv p ON p.member_id = m.id AND p.period_type = 'MONTH' AND p.period_start = :month
				WHERE m.code = :code
				""")
			.param("month", BusinessTime.monthStart(BusinessTime.today(clock)))
			.param("code", memberCode)
			.query(Totals.class)
			.optional()
			.orElseThrow(() -> ApiException.notFound("Member not found"));
		List<Rank> ranks = all();
		Rank current = find(ranks, t.rankLevel());
		return new RankProgress(current, find(ranks, t.rankLevel() + 1), t.selfBv(), t.selfDp(), t.leftBv(),
				t.rightBv(), t.monthLeft(), t.monthRight(), current != null && t.monthLeft() >= current.maintBv()
						&& t.monthRight() >= current.maintBv());
	}

	private static Rank find(List<Rank> ranks, int level) {
		return ranks.stream().filter(rank -> rank.level() == level).findFirst().orElse(null);
	}

}
