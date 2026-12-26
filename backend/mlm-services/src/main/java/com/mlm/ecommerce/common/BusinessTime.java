package com.mlm.ecommerce.common;

import java.time.Clock;
import java.time.DayOfWeek;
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

	public static LocalDate monthStart(LocalDate date) {
		return date.withDayOfMonth(1);
	}

}
