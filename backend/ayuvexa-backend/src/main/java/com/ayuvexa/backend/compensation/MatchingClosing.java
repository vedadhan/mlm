package com.ayuvexa.backend.compensation;

import static com.ayuvexa.backend.compensation.Incomes.longs;
import static com.ayuvexa.backend.compensation.Incomes.texts;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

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

	MatchingClosing(JdbcClient jdbc, Incomes incomes) {
		this.jdbc = jdbc;
		this.incomes = incomes;
	}

	/** @param paidThisWeek by earlier daily closings of the same week */
	private record Volume(long id, String code, boolean active, long carryLeft, long carryRight, long newLeft,
			long newRight, BigDecimal paidThisWeek) {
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
		List<Line> payable = companyCap == null ? lines
				: withinCompanyCap(lines, sales.max(BigDecimal.ZERO).multiply(companyCap).movePointLeft(2));
		return new Result() {

			@Override
			public Totals totals() {
				return new Totals(payable.size(), payable.stream().mapToLong(line -> line.match().matchedBv()).sum(),
						bonuses(payable), sum(payable.stream().map(line -> line.match().capped()).toList()));
			}

			@Override
			public void save(long runId) {
				write(runId, period, percent, payable);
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
				       COALESCE(p.right_bv, 0) AS new_right, COALESCE(w.paid, 0) AS paid_this_week
				FROM members m
				LEFT JOIN member_period_bv p ON p.member_id = m.id AND p.period_type = :type AND p.period_start = :start
				LEFT JOIN (SELECT c.member_id, SUM(c.amount) AS paid
				           FROM matching_closings c JOIN closing_runs r ON r.id = c.run_id
				           WHERE r.period_start >= :week AND r.period_start < :start GROUP BY c.member_id) w ON w.member_id = m.id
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
		return PairMatching.cap(period.type() == ClosingType.DAILY, plan, volume.paidThisWeek());
	}

	/** An inactive member earns nothing, and all the BV is carried forward. */
	private static PairMatching.Result match(Volume volume, BigDecimal percent, BigDecimal cap) {
		long left = volume.carryLeft() + volume.newLeft();
		long right = volume.carryRight() + volume.newRight();
		return volume.active() ? PairMatching.match(left, right, percent, cap)
				: new PairMatching.Result(0, left, right, BigDecimal.ZERO, BigDecimal.ZERO);
	}

	/** Everyone gives up the same share. Rounding down keeps the total within the limit. */
	private static List<Line> withinCompanyCap(List<Line> lines, BigDecimal limit) {
		BigDecimal total = bonuses(lines);
		if (total.compareTo(limit) <= 0) {
			return lines;
		}
		return lines.stream().map(line -> {
			var match = line.match();
			BigDecimal bonus = match.bonus().multiply(limit).divide(total, 0, RoundingMode.DOWN);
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

	private static BigDecimal bonuses(List<Line> lines) {
		return sum(lines.stream().map(line -> line.match().bonus()).toList());
	}

	private static BigDecimal sum(List<BigDecimal> amounts) {
		return amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
	}

}
