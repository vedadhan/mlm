package com.ayuvexa.backend.common;

import java.time.Instant;
import java.time.LocalDate;

/** The "from" and "to" of a report: whole days in India, both included. A missing end does not limit. */
public record DateRange(LocalDate from, LocalDate to) {

	public static final DateRange ALL = new DateRange(null, null);

	/**
	 * A condition for a query with the parameters {@code from} and {@code to}.
	 * @param column fixed text from the program, never user input
	 */
	public static String sql(String column) {
		return """
				 AND (:from::date IS NULL OR %1$s >= :from::date::timestamp AT TIME ZONE 'Asia/Kolkata')
				 AND (:to::date IS NULL OR %1$s < (:to::date + 1)::timestamp AT TIME ZONE 'Asia/Kolkata')
				""".formatted(column);
	}

	public boolean includes(Instant moment) {
		return (from == null || !moment.isBefore(BusinessTime.startOf(from)))
				&& (to == null || moment.isBefore(BusinessTime.startOf(to.plusDays(1))));
	}

}
