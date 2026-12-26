package com.ayuvexa.backend.payment;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param mock pretends every payment succeeds; must be switched on explicitly and never next to real keys */
@ConfigurationProperties("app.razorpay")
record RazorpayProperties(String keyId, String keySecret, String webhookSecret, String baseUrl, boolean mock) {

	private static final String MOCK_SECRET = "mock-payments-secret";

	RazorpayProperties {
		boolean any = !keyId.isBlank() || !keySecret.isBlank() || !webhookSecret.isBlank();
		boolean all = !keyId.isBlank() && !keySecret.isBlank() && !webhookSecret.isBlank();
		if (any && !all) {
			throw new IllegalStateException(
					"Set RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET and RAZORPAY_WEBHOOK_SECRET together, or none of them");
		}
		if (any && mock) {
			throw new IllegalStateException("RAZORPAY_MOCK must be off when Razorpay keys are set");
		}
		if (mock) {
			keyId = "rzp_test_mock";
			keySecret = MOCK_SECRET;
			webhookSecret = MOCK_SECRET;
		}
	}

	boolean available() {
		return !keySecret.isBlank();
	}

}
