package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.compensation.ClosingType.Period;
import com.ayuvexa.backend.compensation.Incomes.NewIncome;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The Global Activation Bonus and the Leadership Royalty (specification section 5.14). Everyone who joined with
 * the same package forms a club. Each closing shares a part of the PV of the club's new activations among the
 * members who were in it before the period began, so nobody is paid from their own package.
 */
@Component
class ClubBonuses {

	private final JdbcClient jdbc;

	ClubBonuses(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	private record Club(String code, String name, BigDecimal newPv) {
	}

	/** @param directs active members they sponsored into the same club; @param received pool bonuses so far */
	private record ClubMember(long id, String code, String club, BigDecimal ownPv, int directs, BigDecimal received) {
	}

	List<NewIncome> calculate(Period period, PlanSettings.Values plan) {
		boolean pool = plan.flag("pool.enabled");
		boolean royalty = plan.flag("royalty.enabled");
		if (!pool && !royalty) {
			return List.of();
		}
		List<Club> clubs = clubs(period);
		if (clubs.isEmpty()) {
			return List.of();
		}
		Map<String, List<ClubMember>> members = members(period).stream().collect(Collectors.groupingBy(ClubMember::club));
		List<NewIncome> incomes = new ArrayList<>();
		for (Club club : clubs) {
			List<ClubMember> inClub = members.getOrDefault(club.code(), List.of());
			if (pool) {
				incomes.addAll(pool(period, plan, club, inClub));
			}
			if (royalty) {
				int star = plan.number("royalty.star_directs").intValue();
				int crown = plan.number("royalty.crown_directs").intValue();
				incomes.addAll(royalty(period, club, "Crown", plan.number("royalty.crown_percent"),
						inClub.stream().filter(member -> member.directs() >= crown).toList()));
				incomes.addAll(royalty(period, club, "Star", plan.number("royalty.star_percent"),
						inClub.stream().filter(member -> member.directs() >= star && member.directs() < crown).toList()));
			}
		}
		return incomes;
	}

	/** Whoever has received the most a member can get no longer takes part. */
	private static List<NewIncome> pool(Period period, PlanSettings.Values plan, Club club, List<ClubMember> members) {
		BigDecimal multiple = plan.number("pool.cap_multiple");
		List<ClubMember> open = members.stream().filter(member -> left(member, multiple).signum() > 0).toList();
		BigDecimal share = share(club, plan.number("pool.percent"), open.size());
		if (share.signum() == 0) {
			return List.of();
		}
		return open.stream()
			.map(member -> NewIncome.of(member.id(), "pool-bonus",
					"Global activation bonus: " + club.name() + ", " + IncomeReader.label(period.type(), period.start()),
					share.min(left(member, multiple)), "POOL:" + period.start() + ":" + member.code()))
			.toList();
	}

	private static List<NewIncome> royalty(Period period, Club club, String title, BigDecimal percent,
			List<ClubMember> members) {
		BigDecimal share = share(club, percent, members.size());
		if (share.signum() == 0) {
			return List.of();
		}
		return members.stream()
			.map(member -> NewIncome.of(member.id(), "royalty-bonus",
					title + " royalty: " + club.name() + ", " + IncomeReader.label(period.type(), period.start()), share,
					"ROYALTY:" + period.start() + ":" + member.code()))
			.toList();
	}

	private static BigDecimal left(ClubMember member, BigDecimal multiple) {
		return member.ownPv().multiply(multiple).setScale(0, RoundingMode.DOWN).subtract(member.received());
	}

	/** 1 PV is worth ₹1. Rounded down, so that the shares never add up to more than the pool. */
	private static BigDecimal share(Club club, BigDecimal percent, int members) {
		return members == 0 ? BigDecimal.ZERO : club.newPv().multiply(percent).movePointLeft(2)
			.divide(BigDecimal.valueOf(members), 0, RoundingMode.DOWN);
	}

	private List<Club> clubs(Period period) {
		return jdbc.sql("""
				SELECT p.code, p.name, SUM(e.pv) AS new_pv
				FROM activations a JOIN bv_entries e ON e.source_type = 'ACTIVATION' AND e.source_ref = a.code
				JOIN activation_packages p ON p.code = a.package_code
				WHERE a.activated_at >= :from AND a.activated_at < :to
				GROUP BY p.code HAVING SUM(e.pv) > 0 ORDER BY p.code""")
			.param("from", Timestamp.from(BusinessTime.startOf(period.start())))
			.param("to", Timestamp.from(BusinessTime.startOf(period.next())))
			.query(Club.class)
			.list();
	}

	private List<ClubMember> members(Period period) {
		return jdbc.sql("""
				WITH joined AS (
				  SELECT m.id, m.code, m.sponsor_id, a.package_code AS club, e.pv
				  FROM activations a JOIN members m ON m.id = a.member_id AND m.status = 'ACTIVE'
				  JOIN bv_entries e ON e.source_type = 'ACTIVATION' AND e.source_ref = a.code
				  WHERE a.activated_at < :from
				    AND NOT EXISTS (SELECT 1 FROM activations later WHERE later.member_id = a.member_id AND later.id > a.id)
				)
				SELECT j.id, j.code, j.club, j.pv AS own_pv, COALESCE(d.directs, 0) AS directs, COALESCE(r.received, 0) AS received
				FROM joined j
				LEFT JOIN (SELECT sponsor_id, club, count(*) AS directs FROM joined GROUP BY sponsor_id, club) d
				  ON d.sponsor_id = j.id AND d.club = j.club
				LEFT JOIN (SELECT member_id, SUM(gross) AS received FROM incomes
				           WHERE type = 'pool-bonus' AND status <> 'CANCELLED' GROUP BY member_id) r ON r.member_id = j.id
				ORDER BY j.id""")
			.param("from", Timestamp.from(BusinessTime.startOf(period.start())))
			.query(ClubMember.class)
			.list();
	}

}
