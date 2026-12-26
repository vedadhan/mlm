package com.ayuvexa.backend.wallet;

import com.ayuvexa.backend.common.error.ApiException;

/** An administrator's decision. @param utr the bank's reference, for withdrawals only */
record ReviewInput(String status, String remark, String utr) {

	boolean approved() {
		return "approved".equals(status);
	}

	/** Checks the values and turns blank text into null. */
	ReviewInput clean() {
		if (!approved() && !"rejected".equals(status)) {
			throw ApiException.invalid("Status must be approved or rejected");
		}
		return new ReviewInput(status, text(remark, 255, "remark"), text(utr, 60, "reference"));
	}

	private static String text(String value, int max, String name) {
		if (value == null || value.isBlank()) {
			return null;
		}
		if (value.trim().length() > max) {
			throw ApiException.invalid("Use at most " + max + " characters for the " + name);
		}
		return value.trim();
	}

}
