package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.compensation.ClosingType.Period;
import com.ayuvexa.backend.compensation.Incomes.NewIncome;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The monthly growth bonus (specification section 5.6). It is judged by the rank a member already held when the
 * month began. A promotion therefore counts from the first full month after it, and running a closing late
 * gives the same result.
 */
@Component
class MonthlyClosing implements Closing {

	private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);

	private final JdbcClient jdbc;
	private final Incomes incomes;

	MonthlyClosing(JdbcClient jdbc, Incomes incomes) {
		this.jdbc = jdbc;
		this.incomes = incomes;
	}

	private record Maintained(long id, String code, String rank, BigDecimal bonus) {
	}

	@Override
	public Result calculate(Period period, PlanSettings.Values plan, BigDecimal sales) {
		List<Maintained> members = jdbc.sql("""
				SELECT m.id, m.code, r.name AS rank, r.maint_bonus AS bonus
				FROM members m
				JOIN (SELECT member_id, max(rank_level) AS level FROM member_ranks WHERE achieved_at < :start
				      GROUP BY member_id) held ON held.member_id = m.id
				JOIN ranks r ON r.level = held.level
				JOIN member_period_bv p ON p.member_id = m.id AND p.period_type = 'MONTH' AND p.period_start = :month
				WHERE m.status = 'ACTIVE' AND r.maint_bonus > 0 AND p.left_bv >= r.maint_bv AND p.right_bv >= r.maint_bv
				ORDER BY m.id""")
			.param("start", Timestamp.from(BusinessTime.startOf(period.start())))
			.param("month", period.start())
			.query(Maintained.class)
			.list();
		BigDecimal gross = members.stream().map(Maintained::bonus).reduce(BigDecimal.ZERO, BigDecimal::add);
		return new Result() {

			@Override
			public Totals totals() {
				return new Totals(members.size(), 0, gross, BigDecimal.ZERO);
			}

			@Override
			public void save(long runId) {
				incomes.create(members.stream()
					.map(member -> NewIncome.of(member.id(), "monthly-growth",
							member.rank() + " maintained in " + MONTH.format(period.start()), member.bonus(),
							"MONTH:" + period.start() + ":" + member.code()))
					.toList());
			}

		};
	}

}
