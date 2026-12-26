package com.ayuvexa.backend.payment;

import java.util.List;

/** What the application needs from Razorpay. Amounts are in paise. Every call may throw {@link GatewayException}. */
interface PaymentGateway {

	/** @param status created, authorized, captured, refunded or failed */
	record GatewayPayment(String id, String orderId, long amount, String currency, String status, String method,
			long amountRefunded) {

		boolean captured() {
			return status.equals("captured");
		}

	}

	/** @param status pending, processed or failed */
	record GatewayRefund(String id, String status) {
	}

	class GatewayException extends RuntimeException {

		GatewayException(String message, Throwable cause) {
			super(message, cause);
		}

	}

	/** False when no keys are set: only wallet payments work. */
	boolean available();

	boolean mock();

	String keyId();

	/** @return the Razorpay order ID */
	String createOrder(String orderCode, long amount);

	GatewayPayment payment(String paymentId);

	List<GatewayPayment> paymentsOf(String gatewayOrderId);

	GatewayPayment capture(GatewayPayment payment);

	/** Repeating a refund with the same key does not pay twice. */
	GatewayRefund refund(String paymentId, long amount, String key);

	GatewayRefund refundStatus(String refundId);

}
