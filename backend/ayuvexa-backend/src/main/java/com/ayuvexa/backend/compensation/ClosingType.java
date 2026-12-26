package com.ayuvexa.backend.compensation;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Locale;

import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;

/** Matching is closed daily or weekly, the monthly growth bonus monthly. */
enum ClosingType {

	DAILY, WEEKLY, MONTHLY;

	/** The name in {@code member_period_bv.period_type}. */
	String bvPeriod() {
		return switch (this) {
			case DAILY -> "DAY";
			case WEEKLY -> "WEEK";
			case MONTHLY -> "MONTH";
		};
	}

	boolean isMatching() {
		return this != MONTHLY;
	}

	static ClosingType parse(String text) {
		try {
			return valueOf(Json.blankIfNull(text).toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException ex) {
			throw ApiException.invalid("Type must be daily, weekly or monthly");
		}
	}

	record Period(ClosingType type, LocalDate start) {

		Period {
			if (type == WEEKLY && start.getDayOfWeek() != DayOfWeek.MONDAY) {
				throw ApiException.invalid("A weekly period starts on a Monday");
			}
			if (type == MONTHLY && start.getDayOfMonth() != 1) {
				throw ApiException.invalid("A monthly period starts on the first of the month");
			}
		}

		LocalDate end() {
			return next().minusDays(1);
		}

		/** The first day after this period. */
		LocalDate next() {
			return switch (type) {
				case DAILY -> start.plusDays(1);
				case WEEKLY -> start.plusWeeks(1);
				case MONTHLY -> start.plusMonths(1);
			};
		}

		boolean hasEnded(LocalDate today) {
			return !next().isAfter(today);
		}

		@Override
		public String toString() {
			return Json.lower(type.name()) + " closing of " + start;
		}

	}

}
