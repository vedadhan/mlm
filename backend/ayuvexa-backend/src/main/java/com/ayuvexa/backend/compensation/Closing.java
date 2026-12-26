package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;

import com.ayuvexa.backend.compensation.ClosingType.Period;

/** A way to calculate one kind of closing. Calculating changes nothing; the result can then be saved. */
interface Closing {

	record Totals(int members, long matchedBv, BigDecimal gross, BigDecimal capped) {
	}

	interface Result {

		Totals totals();

		/** Writes the incomes and everything else. Must run in the transaction that calculated it. */
		void save(long runId);

	}

	/** @param sales what was sold in the period, for the company cap */
	Result calculate(Period period, PlanSettings.Values plan, BigDecimal sales);

}
