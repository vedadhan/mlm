package com.ayuvexa.backend.compensation;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.compensation.ClosingType.Period;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Decides which period is closed next. Periods are closed strictly in order, because each carry-forward
 * depends on the one before, and never from before the plan was confirmed.
 */
@Component
class ClosingSchedule {

	private final JdbcClient jdbc;
	private final Clock clock;

	ClosingSchedule(JdbcClient jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	/** Empty while the plan is not confirmed. */
	Optional<LocalDate> confirmedOn() {
		return jdbc.sql("""
				SELECT starts_on FROM (SELECT starts_on, value FROM setting_history WHERE key = 'plan.confirmed'
				                       ORDER BY starts_on DESC LIMIT 1) latest WHERE value = 'true'""")
			.query(LocalDate.class).optional();
	}

	/** A changed frequency applies from the Monday after the change. */
	ClosingType frequencyOn(LocalDate date) {
		return ClosingType.valueOf(jdbc.sql("""
				SELECT value FROM setting_history WHERE key = 'matching.frequency' AND starts_on <= :date
				ORDER BY starts_on DESC LIMIT 1""").param("date", date).query(String.class).single());
	}

	/** The oldest ended period that still has to be closed. */
	Optional<Period> nextMatching() {
		return confirmedOn().map(confirmed -> {
			LocalDate first = frequencyOn(confirmed) == ClosingType.WEEKLY ? BusinessTime.weekStart(confirmed) : confirmed;
			LocalDate start = later(first, lastClosed("'DAILY', 'WEEKLY'"));
			return new Period(frequencyOn(start), start);
		}).filter(period -> period.hasEnded(BusinessTime.today(clock)));
	}

	/** Months wait until no matching closing is due. */
	Optional<Period> nextMonthly() {
		return confirmedOn()
			.map(confirmed -> new Period(ClosingType.MONTHLY, later(BusinessTime.monthStart(confirmed), lastClosed("'MONTHLY'"))))
			.filter(period -> period.hasEnded(BusinessTime.today(clock)));
	}

	boolean isClosed(Period period) {
		return jdbc.sql("""
				SELECT EXISTS (SELECT 1 FROM closing_runs WHERE status = 'DONE' AND (run_type <> 'MONTHLY') = :matching
				               AND period_start <= :end AND period_end >= :start)""")
			.param("matching", period.type().isMatching())
			.param("start", period.start())
			.param("end", period.end())
			.query(Boolean.class)
			.single();
	}

	/** The day after the last closed period, or null. */
	private LocalDate lastClosed(String types) {
		return jdbc.sql("SELECT max(period_end) + 1 FROM closing_runs WHERE status = 'DONE' AND run_type IN (" + types + ")")
			.query((row, n) -> Optional.ofNullable(row.getObject(1, LocalDate.class))).single().orElse(null);
	}

	private static LocalDate later(LocalDate first, LocalDate other) {
		return other != null && other.isAfter(first) ? other : first;
	}

}
