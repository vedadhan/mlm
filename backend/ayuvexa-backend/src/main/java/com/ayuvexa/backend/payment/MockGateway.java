package com.ayuvexa.backend.payment;

import java.util.List;
import java.util.UUID;

/**
 * Stands in for Razorpay during development. The amount is part of the made-up IDs, so nothing needs to be
 * remembered between requests.
 */
class MockGateway implements PaymentGateway {

	private static final String ORDER = "order_mock_";
	private static final String PAYMENT = "pay_mock_";

	private final String keyId;

	MockGateway(String keyId) {
		this.keyId = keyId;
	}

	static String paymentFor(String gatewayOrderId) {
		return PAYMENT + gatewayOrderId.substring(ORDER.length());
	}

	@Override
	public boolean available() {
		return true;
	}

	@Override
	public boolean mock() {
		return true;
	}

	@Override
	public String keyId() {
		return keyId;
	}

	@Override
	public String createOrder(String orderCode, long amount) {
		return ORDER + amount + "_" + UUID.randomUUID().toString().replace("-", "");
	}

	@Override
	public GatewayPayment payment(String paymentId) {
		String rest = paymentId.substring(PAYMENT.length());
		return new GatewayPayment(paymentId, ORDER + rest, Long.parseLong(rest.substring(0, rest.indexOf('_'))), "INR",
				"captured", "upi", 0);
	}

	/** Nobody can pay behind the application's back here. */
	@Override
	public List<GatewayPayment> paymentsOf(String gatewayOrderId) {
		return List.of();
	}

	@Override
	public GatewayPayment capture(GatewayPayment payment) {
		return payment;
	}

	@Override
	public GatewayRefund refund(String paymentId, long amount, String key) {
		return new GatewayRefund("rfnd_mock_" + paymentId.substring(PAYMENT.length()), "processed");
	}

	@Override
	public GatewayRefund refundStatus(String refundId) {
		return new GatewayRefund(refundId, "processed");
	}

}
