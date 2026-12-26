package com.ayuvexa.backend.common;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

/** Days, weeks and months of the business run on Indian time, whatever the server's time zone. */
public final class BusinessTime {

	public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

	private BusinessTime() {
	}

	public static LocalDate today(Clock clock) {
		return LocalDate.ofInstant(clock.instant(), ZONE);
	}

	/** Weeks run from Monday to Sunday. */
	public static LocalDate weekStart(LocalDate date) {
		return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
	}

	/** Midnight in India at the start of the day. */
	public static Instant startOf(LocalDate date) {
		return date.atStartOfDay(ZONE).toInstant();
	}

	/** India's financial year starts on 1 April: 26-27 for December 2026. */
	public static String financialYear(LocalDate date) {
		int start = date.getMonthValue() >= 4 ? date.getYear() : date.getYear() - 1;
		return "%02d-%02d".formatted(start % 100, (start + 1) % 100);
	}

	public static LocalDate monthStart(LocalDate date) {
		return date.withDayOfMonth(1);
	}

}
