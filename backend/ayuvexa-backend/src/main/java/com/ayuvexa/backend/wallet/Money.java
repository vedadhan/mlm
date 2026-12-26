package com.ayuvexa.backend.wallet;

import java.math.BigDecimal;

import com.ayuvexa.backend.common.error.ApiException;

/** Checks an amount that someone typed. Money never moves on a zero, negative or fractional-paisa amount. */
public final class Money {

	private static final BigDecimal MAX = new BigDecimal("1000000000");

	private Money() {
	}

	public static BigDecimal positive(BigDecimal amount) {
		if (amount == null || amount.signum() <= 0) {
			throw ApiException.invalid("Enter an amount greater than zero");
		}
		// The scale is checked first: "1e999999999" is short to send but enormous to expand
		if (amount.scale() < -9 || amount.compareTo(MAX) > 0) {
			throw ApiException.invalid("This amount is too large");
		}
		BigDecimal plain = amount.stripTrailingZeros();
		if (plain.scale() > 2) {
			throw ApiException.invalid("Use at most two decimal places");
		}
		return plain.setScale(2);
	}

	/** For messages: ₹500, or ₹500.50. */
	public static String rupees(BigDecimal amount) {
		BigDecimal plain = amount.stripTrailingZeros();
		return "₹" + plain.setScale(plain.scale() <= 0 ? 0 : 2).toPlainString();
	}

}
