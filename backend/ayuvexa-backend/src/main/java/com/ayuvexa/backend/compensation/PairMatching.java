package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** The pair-matching formula of specification section 5.4. */
public final class PairMatching {

	private PairMatching() {
	}

	/**
	 * @param capped the part of the bonus lost to the cap; its BV is used up, not carried forward
	 */
	public record Result(long matchedBv, long carryLeft, long carryRight, BigDecimal bonus, BigDecimal capped) {
	}

	/**
	 * @param left carried forward plus new BV; can be negative after a cancelled order
	 * @param cap the most that may be paid, or null for no limit
	 */
	public static Result match(long left, long right, BigDecimal percent, BigDecimal cap) {
		long matched = Math.max(0, Math.min(left, right));
		BigDecimal earned = BigDecimal.valueOf(matched).multiply(percent).movePointLeft(2)
			.setScale(0, RoundingMode.HALF_UP);
		BigDecimal bonus = cap == null ? earned : earned.min(cap.max(BigDecimal.ZERO));
		return new Result(matched, left - matched, right - matched, bonus, earned.subtract(bonus));
	}

	/**
	 * What a member may still earn in a period, or null for no limit.
	 * @param packageCap the weekly cap of the member's package, or zero to use the general one
	 * @param paidThisWeek in daily mode the weekly cap limits the running total of the week
	 */
	static BigDecimal cap(boolean daily, PlanSettings.Values plan, BigDecimal packageCap, BigDecimal paidThisWeek) {
		BigDecimal weekly = packageCap.signum() > 0 ? packageCap : plan.limit("matching.weekly_cap");
		if (!daily) {
			return weekly;
		}
		BigDecimal left = weekly == null ? null : weekly.subtract(paidThisWeek).max(BigDecimal.ZERO);
		BigDecimal perDay = plan.limit("matching.daily_cap");
		return perDay == null ? left : left == null ? perDay : perDay.min(left);
	}

}
