package com.ayuvexa.backend.support;

import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;

/** Checks for text that people type into the support forms. */
final class SupportText {

	private static final int SUBJECT = 160;
	private static final int BODY = 4_000;

	private SupportText() {
	}

	static String subject(String value) {
		return limited(value, SUBJECT, "subject");
	}

	static String body(String value, String what) {
		return limited(value, BODY, what);
	}

	/** Trimmed; blank when nothing was entered. */
	private static String limited(String value, int max, String what) {
		String text = Json.blankIfNull(value).trim();
		if (text.length() > max) {
			throw ApiException.invalid("Use at most " + max + " characters for the " + what);
		}
		return text;
	}

}
