package com.ayuvexa.backend.common;

import java.util.Locale;

/** Small conversions between database values and the forms the frontend expects. */
public final class Json {

	private Json() {
	}

	/** Enums are upper-case in the database and lower-case in JSON. */
	public static String lower(String value) {
		return value == null ? null : value.toLowerCase(Locale.ROOT);
	}

	public static String blankIfNull(String value) {
		return value == null ? "" : value;
	}

}
