package com.ayuvexa.backend.payment;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Razorpay signs with HMAC-SHA256, written in hexadecimal. */
final class Signatures {

	private Signatures() {
	}

	static String sign(byte[] message, String secret) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			return HexFormat.of().formatHex(mac.doFinal(message));
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException(ex);
		}
	}

	static String signPayment(String gatewayOrderId, String paymentId, String keySecret) {
		return sign((gatewayOrderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8), keySecret);
	}

	/** Takes the same time wherever the first difference is, so the signature cannot be guessed step by step. */
	static boolean matches(String expected, String actual) {
		return actual != null && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
				actual.getBytes(StandardCharsets.UTF_8));
	}

}
