package com.ayuvexa.backend.compensation;

import static com.ayuvexa.backend.compensation.Incomes.longs;
import static com.ayuvexa.backend.compensation.Incomes.texts;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.compensation.ClosingType.Period;
import com.ayuvexa.backend.compensation.Incomes.NewIncome;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The pair-matching engine of specification section 5.4. */
@Component
class MatchingClosing implements Closing {

	private final JdbcClient jdbc;
	private final Incomes incomes;
	private final ClubBonuses clubs;
	private final PayoutLimit payoutLimit;

	MatchingClosing(JdbcClient jdbc, Incomes incomes, ClubBonuses clubs, PayoutLimit payoutLimit) {
		this.jdbc = jdbc;
		this.incomes = incomes;
		this.clubs = clubs;
		this.payoutLimit = payoutLimit;
	}

	/**
	 * @param packageCap zero without a package, or if the package has no cap of its own
	 * @param paidThisWeek by earlier daily closings of the same week
	 */
	private record Volume(long id, String code, boolean active, long carryLeft, long carryRight, long newLeft,
			long newRight, BigDecimal paidThisWeek, BigDecimal packageCap) {
	}

	private record Line(Volume volume, PairMatching.Result match) {
	}

	@Override
	public Result calculate(Period period, PlanSettings.Values plan, BigDecimal sales) {
		BigDecimal percent = plan.number("matching.percent");
		List<Line> lines = volumes(period).stream()
			.map(volume -> new Line(volume, match(volume, percent, cap(period, plan, volume))))
			.toList();
		BigDecimal companyCap = plan.limit("matching.company_cap_pct");
		List<Line> matched = companyCap == null ? lines
				: withinLimit(lines, sales.max(BigDecimal.ZERO).multiply(companyCap).movePointLeft(2), bonuses(lines));
		List<NewIncome> others = new ArrayList<>(leadership(period, plan.number("leadership.percent"), matched));
		others.addAll(clubs.calculate(period, plan));

		PayoutLimit.Budget budget = payoutLimit.of(period, plan, sales);
		BigDecimal wanted = bonuses(matched).add(gross(others));
		boolean tooMuch = budget.remaining() != null && wanted.compareTo(budget.remaining()) > 0;
		List<Line> payable = tooMuch ? withinLimit(matched, budget.remaining(), wanted) : matched;
		List<NewIncome> payableOthers = !tooMuch ? others : others.stream()
			.map(income -> income.withGross(PayoutLimit.reduce(income.gross(), budget.remaining(), wanted)))
			.filter(income -> income.gross().signum() > 0).toList();
		return new Result() {

			@Override
			public Totals totals() {
				return new Totals(payable.size(), payable.stream().mapToLong(line -> line.match().matchedBv()).sum(),
						bonuses(payable).add(gross(payableOthers)),
						sum(payable.stream().map(line -> line.match().capped()).toList())
							.add(gross(others).subtract(gross(payableOthers))));
			}

			@Override
			public void save(long runId) {
				write(runId, period, percent, payable);
				incomes.create(payableOthers);
				jdbc.sql("UPDATE closing_runs SET payout_overrun = :overrun WHERE id = :run")
					.param("overrun", budget.overrun()).param("run", runId).update();
			}

		};
	}

	/**
	 * Members with new BV, and active members who can match without any: an ID that was inactive may have
	 * carried BV forward on both sides. For everyone else nothing would change.
	 */
	private List<Volume> volumes(Period period) {
		return jdbc.sql("""
				SELECT m.id, m.code, m.status = 'ACTIVE' AS active, m.carry_forward_left_bv AS carry_left,
				       m.carry_forward_right_bv AS carry_right, COALESCE(p.left_bv, 0) AS new_left,
				       COALESCE(p.right_bv, 0) AS new_right, COALESCE(w.paid, 0) AS paid_this_week,
				       COALESCE(k.weekly_cap, 0) AS package_cap
				FROM members m
				LEFT JOIN member_period_bv p ON p.member_id = m.id AND p.period_type = :type AND p.period_start = :start
				LEFT JOIN (SELECT c.member_id, SUM(c.amount) AS paid
				           FROM matching_closings c JOIN closing_runs r ON r.id = c.run_id
				           WHERE r.period_start >= :week AND r.period_start < :start GROUP BY c.member_id) w ON w.member_id = m.id
				LEFT JOIN LATERAL (SELECT ap.weekly_cap FROM activations a JOIN activation_packages ap ON ap.code = a.package_code
				                   WHERE a.member_id = m.id ORDER BY a.id DESC LIMIT 1) k ON TRUE
				WHERE COALESCE(p.left_bv, 0) <> 0 OR COALESCE(p.right_bv, 0) <> 0
				   OR (m.status = 'ACTIVE' AND m.carry_forward_left_bv > 0 AND m.carry_forward_right_bv > 0)
				ORDER BY m.id""")
			.param("type", period.type().bvPeriod())
			.param("start", period.start())
			.param("week", BusinessTime.weekStart(period.start()))
			.query(Volume.class)
			.list();
	}

	private static BigDecimal cap(Period period, PlanSettings.Values plan, Volume volume) {
		return PairMatching.cap(period.type() == ClosingType.DAILY, plan, volume.packageCap(), volume.paidThisWeek());
	}

	/** An inactive member earns nothing, and all the BV is carried forward. */
	private static PairMatching.Result match(Volume volume, BigDecimal percent, BigDecimal cap) {
		long left = volume.carryLeft() + volume.newLeft();
		long right = volume.carryRight() + volume.newRight();
		return volume.active() ? PairMatching.match(left, right, percent, cap)
				: new PairMatching.Result(0, left, right, BigDecimal.ZERO, BigDecimal.ZERO);
	}

	private record Direct(long memberId, long sponsorId, String sponsor) {
	}

	private record Sponsor(long id, String code) {
	}

	/** A share of the matching bonus of the members someone sponsored, in one income per closing. */
	private List<NewIncome> leadership(Period period, BigDecimal percent, List<Line> lines) {
		Map<Long, BigDecimal> bonusOf = lines.stream().filter(line -> line.match().bonus().signum() > 0)
			.collect(Collectors.toMap(line -> line.volume().id(), line -> line.match().bonus()));
		if (percent.signum() == 0 || bonusOf.isEmpty()) {
			return List.of();
		}
		Map<Sponsor, BigDecimal> bySponsor = new LinkedHashMap<>();
		jdbc.sql("""
				SELECT m.id AS member_id, s.id AS sponsor_id, s.code AS sponsor FROM members m JOIN members s ON s.id = m.sponsor_id
				WHERE m.id = ANY(:ids) AND s.status = 'ACTIVE' ORDER BY s.id""")
			.param("ids", bonusOf.keySet().toArray(Long[]::new))
			.query(Direct.class)
			.list()
			.forEach(direct -> bySponsor.merge(new Sponsor(direct.sponsorId(), direct.sponsor()),
					bonusOf.get(direct.memberId()), BigDecimal::add));
		String label = IncomeReader.label(period.type(), period.start());
		return bySponsor.entrySet().stream()
			.map(entry -> NewIncome.of(entry.getKey().id(), "leadership-bonus",
					"%s leadership: %s%% of your directs' matching".formatted(label, percent.stripTrailingZeros().toPlainString()),
					entry.getValue().multiply(percent).movePointLeft(2).setScale(0, RoundingMode.HALF_UP),
					"LEAD:" + period.start() + ":" + entry.getKey().code()))
			.filter(income -> income.gross().signum() > 0)
			.toList();
	}

	/**
	 * Everyone gives up the same share. Rounding down keeps the total within the limit.
	 * @param total what the limit applies to; can include more than these lines
	 */
	private static List<Line> withinLimit(List<Line> lines, BigDecimal limit, BigDecimal total) {
		if (total.compareTo(limit) <= 0) {
			return lines;
		}
		return lines.stream().map(line -> {
			var match = line.match();
			BigDecimal bonus = PayoutLimit.reduce(match.bonus(), limit, total);
			return new Line(line.volume(), new PairMatching.Result(match.matchedBv(), match.carryLeft(),
					match.carryRight(), bonus, match.capped().add(match.bonus()).subtract(bonus)));
		}).toList();
	}

	private void write(long runId, Period period, BigDecimal percent, List<Line> lines) {
		jdbc.sql("""
				WITH line AS (
				  SELECT * FROM unnest(:members::bigint[], :newLeft::bigint[], :newRight::bigint[], :left::bigint[], :right::bigint[],
				                       :matched::bigint[], :carryLeft::bigint[], :carryRight::bigint[], :amounts::numeric[], :capped::numeric[])
				    AS l(member, new_left, new_right, left_bv, right_bv, matched, carry_left, carry_right, amount, capped)
				), carried AS (
				  UPDATE members m SET carry_forward_left_bv = line.carry_left, carry_forward_right_bv = line.carry_right
				  FROM line WHERE m.id = line.member
				)
				INSERT INTO matching_closings (run_id, member_id, new_left, new_right, left_bv, right_bv, matched_bv,
				                               carry_left, carry_right, match_percent, amount, capped_amount)
				SELECT :run, member, new_left, new_right, left_bv, right_bv, matched, carry_left, carry_right, :percent, amount, capped
				FROM line""")
			.param("run", runId)
			.param("percent", percent)
			.param("members", longs(lines, line -> line.volume().id()))
			.param("newLeft", longs(lines, line -> line.volume().newLeft()))
			.param("newRight", longs(lines, line -> line.volume().newRight()))
			.param("left", longs(lines, line -> line.volume().carryLeft() + line.volume().newLeft()))
			.param("right", longs(lines, line -> line.volume().carryRight() + line.volume().newRight()))
			.param("matched", longs(lines, line -> line.match().matchedBv()))
			.param("carryLeft", longs(lines, line -> line.match().carryLeft()))
			.param("carryRight", longs(lines, line -> line.match().carryRight()))
			.param("amounts", texts(lines, line -> line.match().bonus().toPlainString()))
			.param("capped", texts(lines, line -> line.match().capped().toPlainString()))
			.update();
		String label = IncomeReader.label(period.type(), period.start());
		incomes.create(lines.stream().filter(line -> line.match().bonus().signum() > 0)
			.map(line -> NewIncome.of(line.volume().id(), "matching-bonus",
					"%s matching (%d BV matched)".formatted(label, line.match().matchedBv()), line.match().bonus(),
					"MATCH:" + period.start() + ":" + line.volume().code()).matched(line.match().matchedBv()))
			.toList());
	}

	private static BigDecimal gross(List<NewIncome> incomes) {
		return sum(incomes.stream().map(NewIncome::gross).toList());
	}

	private static BigDecimal bonuses(List<Line> lines) {
		return sum(lines.stream().map(line -> line.match().bonus()).toList());
	}

	private static BigDecimal sum(List<BigDecimal> amounts) {
		return amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
	}

}
