package com.ayuvexa.backend.payment;

import java.util.List;

import com.ayuvexa.backend.order.Refunds;
import com.ayuvexa.backend.payment.PaymentGateway.GatewayException;
import com.ayuvexa.backend.payment.PaymentGateway.GatewayRefund;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The database says which payments must go back (REFUND_PENDING); this keeps asking Razorpay until they have. */
@Component
public class RazorpayRefunds implements Refunds {

	private static final Logger log = LoggerFactory.getLogger(RazorpayRefunds.class);

	private final JdbcClient jdbc;
	private final PaymentGateway gateway;

	RazorpayRefunds(JdbcClient jdbc, PaymentGateway gateway) {
		this.jdbc = jdbc;
		this.gateway = gateway;
	}

	private record Due(long id, String orderCode, String razorpayPaymentId, String razorpayRefundId, long amountPaise) {
	}

	@Override
	public void send(String orderCode) {
		due(orderCode).forEach(this::tryRefund);
	}

	/** Part of the payments job. */
	public int retryAll() {
		List<Due> due = due("");
		long failed = due.stream().filter(refund -> !tryRefund(refund)).count();
		if (failed > 0) {
			throw new IllegalStateException(failed + " of " + due.size() + " refunds failed");
		}
		return due.size();
	}

	private List<Due> due(String orderCode) {
		return jdbc.sql("""
				SELECT p.id, o.code AS order_code, p.razorpay_payment_id, p.razorpay_refund_id, p.amount_paise
				FROM payments p JOIN orders o ON o.id = p.order_id
				WHERE p.status = 'REFUND_PENDING' AND (:code = '' OR o.code = :code) ORDER BY p.id LIMIT 200""")
			.param("code", orderCode).query(Due.class).list();
	}

	private boolean tryRefund(Due due) {
		try {
			GatewayRefund refund = due.razorpayRefundId() != null ? gateway.refundStatus(due.razorpayRefundId())
					// The same key every time: Razorpay then pays once, however often this is repeated
					: gateway.refund(due.razorpayPaymentId(), due.amountPaise(), "refund-" + due.orderCode());
			jdbc.sql("UPDATE payments SET razorpay_refund_id = :refund WHERE id = :id AND razorpay_refund_id IS NULL")
				.param("refund", refund.id()).param("id", due.id()).update();
			if (refund.status().equals("processed")) {
				markRefunded(due.razorpayPaymentId(), refund.id());
			}
			if (refund.status().equals("failed")) {
				log.error("Razorpay could not refund order {} ({}). Refund it by hand in the Razorpay dashboard.",
						due.orderCode(), refund.id());
				return false;
			}
			return true;
		}
		catch (GatewayException ex) {
			return wasRefundedElsewhere(due, ex);
		}
	}

	/** Someone may have refunded it in Razorpay's dashboard, which makes a second refund fail. */
	private boolean wasRefundedElsewhere(Due due, GatewayException failure) {
		try {
			if (gateway.payment(due.razorpayPaymentId()).amountRefunded() >= due.amountPaise()) {
				markRefunded(due.razorpayPaymentId(), null);
				return true;
			}
		}
		catch (GatewayException ex) {
			failure.addSuppressed(ex);
		}
		log.error("Refund for order {} failed and will be tried again", due.orderCode(), failure);
		return false;
	}

	void markRefunded(String paymentId, String refundId) {
		jdbc.sql("""
				UPDATE payments SET status = 'REFUNDED', refunded_at = now(), razorpay_refund_id = COALESCE(:refund, razorpay_refund_id)
				WHERE razorpay_payment_id = :payment AND status = 'REFUND_PENDING'""")
			.param("refund", refundId).param("payment", paymentId).update();
	}

}
