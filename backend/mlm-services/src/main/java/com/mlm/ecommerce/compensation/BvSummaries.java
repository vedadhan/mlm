package com.mlm.ecommerce.compensation;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;

import com.mlm.ecommerce.common.BusinessTime;
import com.mlm.ecommerce.common.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Both legs of a member, with an estimate for the closing period that is still open. */
@Component
public class BvSummaries {

	private final JdbcClient jdbc;
	private final PlanSettings settings;
	private final Clock clock;

	BvSummaries(JdbcClient jdbc, PlanSettings settings, Clock clock) {
		this.jdbc = jdbc;
		this.settings = settings;
		this.clock = clock;
	}

	/** @param estimatedBonus before deductions; null when the member may not see income */
	public record CurrentPeriod(String frequency, LocalDate from, LocalDate to, long newLeftBv, long newRightBv,
			long matchableBv, BigDecimal matchingPercent, BigDecimal estimatedBonus, BigDecimal cap) {
	}

	public record BvSummary(String memberId, long leftBv, long rightBv, int leftCount, int rightCount,
			long carryForwardLeftBv, long carryForwardRightBv, CurrentPeriod currentPeriod) {
	}

	private record Totals(long id, String code, boolean active, long leftBv, long rightBv, int leftCount,
			int rightCount, long carryLeft, long carryRight, long newLeft, long newRight, BigDecimal paidThisWeek) {
	}

	public BvSummary of(String memberCode, boolean showIncome) {
		var plan = settings.load();
		boolean daily = plan.text("matching.frequency").equals("DAILY");
		LocalDate today = BusinessTime.today(clock);
		LocalDate week = BusinessTime.weekStart(today);
		LocalDate from = daily ? today : week;
		Totals t = jdbc.sql("""
				SELECT m.id, m.code, m.status = 'ACTIVE' AS active, m.left_bv, m.right_bv, m.left_count, m.right_count,
				       m.carry_forward_left_bv AS carry_left, m.carry_forward_right_bv AS carry_right,
				       COALESCE(p.left_bv, 0) AS new_left, COALESCE(p.right_bv, 0) AS new_right,
				       (SELECT COALESCE(SUM(c.amount), 0) FROM matching_closings c JOIN closing_runs r ON r.id = c.run_id
				        WHERE c.member_id = m.id AND r.period_start >= :week) AS paid_this_week
				FROM members m
				LEFT JOIN member_period_bv p ON p.member_id = m.id AND p.period_type = :type AND p.period_start = :from
				WHERE m.code = :code
				""")
			.param("week", week)
			.param("type", daily ? "DAY" : "WEEK")
			.param("from", from)
			.param("code", memberCode)
			.query(Totals.class)
			.optional()
			.orElseThrow(() -> ApiException.notFound("Member not found"));

		BigDecimal weekly = plan.limit("matching.weekly_cap");
		BigDecimal cap = weekly;
		if (daily) {
			BigDecimal left = weekly == null ? null : weekly.subtract(t.paidThisWeek()).max(BigDecimal.ZERO);
			BigDecimal perDay = plan.limit("matching.daily_cap");
			cap = perDay == null ? left : left == null ? perDay : perDay.min(left);
		}
		BigDecimal percent = plan.number("matching.percent");
		var match = PairMatching.match(t.carryLeft() + t.newLeft(), t.carryRight() + t.newRight(), percent, cap);
		BigDecimal estimate = !showIncome ? null : t.active() ? match.bonus() : BigDecimal.ZERO;
		return new BvSummary(t.code(), t.leftBv(), t.rightBv(), t.leftCount(), t.rightCount(), t.carryLeft(),
				t.carryRight(), new CurrentPeriod(daily ? "daily" : "weekly", from, daily ? today : week.plusDays(6),
						t.newLeft(), t.newRight(), match.matchedBv(), percent, estimate, cap));
	}

}
