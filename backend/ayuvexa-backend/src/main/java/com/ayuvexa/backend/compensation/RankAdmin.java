package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.compensation.Ranks.Rank;
import com.ayuvexa.backend.member.MemberReader;
import com.ayuvexa.backend.member.MemberView;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class RankAdmin {

	private static final BigDecimal MAX = new BigDecimal("1000000000000");

	private final JdbcClient jdbc;
	private final Ranks ranks;
	private final MemberReader members;
	private final AuditLog audit;

	RankAdmin(JdbcClient jdbc, Ranks ranks, MemberReader members, AuditLog audit) {
		this.jdbc = jdbc;
		this.ranks = ranks;
		this.members = members;
		this.audit = audit;
	}

	/** @param achievers members whose current rank is this one */
	record RankWithAchievers(@JsonUnwrapped Rank rank, List<MemberView> achievers) {
	}

	/** @param qualifyDp may be missing: only the first ranks have this condition */
	record RankInput(String name, BigDecimal qualifyDp, Long selfBv, Long promoBv, BigDecimal growthBonus, Long maintBv,
			BigDecimal maintBonus, String gift, String giftIcon) {
	}

	List<RankWithAchievers> all() {
		Map<Integer, List<MemberView>> byRank = members.ranked().stream().collect(Collectors.groupingBy(MemberView::rankLevel));
		return ranks.all().stream().map(rank -> new RankWithAchievers(rank, byRank.getOrDefault(rank.level(), List.of()))).toList();
	}

	/** For future promotions and closings only; ranks that were already awarded stay as they are. */
	@Transactional
	Rank update(CurrentUser admin, int level, RankInput input) {
		Rank before = find(level);
		String name = text(input.name(), 40, "rank name");
		if (ranks.all().stream().anyMatch(rank -> rank.level() != level && rank.name().equalsIgnoreCase(name))) {
			throw ApiException.invalid("Another rank already has this name");
		}
		String icon = input.giftIcon() == null || input.giftIcon().isBlank() ? before.giftIcon() : text(input.giftIcon(), 40, "gift icon");
		jdbc.sql("""
				UPDATE ranks SET name = :name, qualify_dp = :qualifyDp::numeric, self_bv = :selfBv, promo_bv = :promoBv,
				  growth_bonus = :growthBonus, maint_bv = :maintBv, maint_bonus = :maintBonus, gift = :gift, gift_icon = :icon
				WHERE level = :level""")
			.param("name", name)
			.param("qualifyDp", input.qualifyDp() == null ? null : amount(input.qualifyDp(), "self DP"))
			.param("selfBv", volume(input.selfBv(), "self BV"))
			.param("promoBv", volume(input.promoBv(), "promotion BV"))
			.param("growthBonus", amount(input.growthBonus(), "growth bonus"))
			.param("maintBv", volume(input.maintBv(), "monthly BV"))
			.param("maintBonus", amount(input.maintBonus(), "monthly bonus"))
			.param("gift", text(input.gift(), 120, "gift"))
			.param("icon", icon)
			.param("level", level)
			.update();
		Rank after = find(level);
		audit.record(admin, "rank.update", "rank", String.valueOf(level), before, after);
		return after;
	}

	private Rank find(int level) {
		return ranks.all().stream().filter(rank -> rank.level() == level).findFirst()
			.orElseThrow(() -> ApiException.notFound("Rank not found"));
	}

	private static String text(String value, int max, String field) {
		if (value == null || value.isBlank() || value.trim().length() > max) {
			throw ApiException.invalid("Enter a " + field + " of at most " + max + " characters");
		}
		return value.trim();
	}

	private static long volume(Long value, String field) {
		if (value == null || value < 0 || value > MAX.longValue()) {
			throw ApiException.invalid("Enter a valid " + field);
		}
		return value;
	}

	/** Whole rupees, as in the plan; deductions are whole rupees too. */
	private static BigDecimal amount(BigDecimal value, String field) {
		if (value == null || value.signum() < 0 || value.scale() < -9 || value.compareTo(MAX) >= 0
				|| value.stripTrailingZeros().scale() > 0) {
			throw ApiException.invalid("Enter the " + field + " in whole rupees");
		}
		return value;
	}

}
