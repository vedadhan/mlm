package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;

import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.compensation.ClosingType.Period;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The most the company pays out per ₹100 of sales ({@code payout.limit_pct}). Income from a single sale is
 * limited when it is created. Everything else that was paid in a period is subtracted here from what the
 * matching closing may still pay, and what is too much is made up for in the next period.
 */
@Component
class PayoutLimit {

	private final JdbcClient jdbc;

	PayoutLimit(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * @param remaining what this closing may pay, or null for no limit
	 * @param overrun already paid above the limit
	 */
	record Budget(BigDecimal remaining, BigDecimal overrun) {

		static final Budget UNLIMITED = new Budget(null, BigDecimal.ZERO);

	}

	/** The retail profit is the customer's money and does not count. */
	Budget of(Period period, PlanSettings.Values plan, BigDecimal sales) {
		BigDecimal allowed = allowed(plan, sales);
		if (allowed == null) {
			return Budget.UNLIMITED;
		}
		BigDecimal paid = jdbc.sql("""
				SELECT COALESCE((SELECT SUM(gross) FROM incomes WHERE income_date >= :from AND income_date < :to AND status <> 'CANCELLED'
				                 AND type NOT IN ('retail-profit', 'matching-bonus', 'leadership-bonus', 'pool-bonus', 'royalty-bonus')), 0)
				     + COALESCE((SELECT payout_overrun FROM closing_runs WHERE run_type <> 'MONTHLY' AND status = 'DONE'
				                 AND period_start < :start ORDER BY period_start DESC LIMIT 1), 0)""")
			.param("from", Timestamp.from(BusinessTime.startOf(period.start())))
			.param("to", Timestamp.from(BusinessTime.startOf(period.next())))
			.param("start", period.start())
			.query(BigDecimal.class)
			.single();
		BigDecimal left = allowed.subtract(paid);
		return new Budget(left.max(BigDecimal.ZERO), left.negate().max(BigDecimal.ZERO));
	}

	/** @return null for no limit */
	static BigDecimal allowed(PlanSettings.Values plan, BigDecimal sales) {
		BigDecimal percent = plan.limit("payout.limit_pct");
		return percent == null ? null : sales.max(BigDecimal.ZERO).multiply(percent).movePointLeft(2);
	}

	/** The part of an amount that is left when everyone gives up the same share. Rounded down to whole rupees. */
	static BigDecimal reduce(BigDecimal amount, BigDecimal limit, BigDecimal total) {
		return amount.multiply(limit).divide(total, 0, RoundingMode.DOWN);
	}

}
