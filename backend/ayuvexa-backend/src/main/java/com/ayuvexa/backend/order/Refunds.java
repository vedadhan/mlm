package com.ayuvexa.backend.order;

/** Implemented by the payment package, so that orders do not depend on Razorpay. */
public interface Refunds {

	/**
	 * Sends the refund an order is waiting for, if any. Call it after the transaction, never inside. A failure is
	 * logged and not thrown: the money stays marked for refund and the payments job tries again.
	 */
	void send(String orderCode);

}
