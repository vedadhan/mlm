package com.ayuvexa.backend.payment;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.Idempotency;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.order.OrderLifecycle;
import com.ayuvexa.backend.order.OrderLifecycle.Outcome;
import com.ayuvexa.backend.order.OrderLifecycle.PaidOnline;
import com.ayuvexa.backend.order.OrderPlacement;
import com.ayuvexa.backend.order.OrderReader;
import com.ayuvexa.backend.order.OrderRequest;
import com.ayuvexa.backend.order.OrderView;
import com.ayuvexa.backend.order.Refunds;
import com.ayuvexa.backend.payment.PaymentGateway.GatewayException;
import com.ayuvexa.backend.payment.PaymentGateway.GatewayPayment;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/**
 * Creating and confirming payments. Nothing here is transactional on purpose: no database lock or connection is
 * held while waiting for Razorpay. The steps that change an order are transactions of their own.
 */
@Service
public class Payments {

	private static final Logger log = LoggerFactory.getLogger(Payments.class);
	private static final String NOT_VERIFIED = "Payment could not be verified";

	private final JdbcClient jdbc;
	private final PaymentGateway gateway;
	private final RazorpayProperties properties;
	private final OrderPlacement placement;
	private final OrderLifecycle lifecycle;
	private final OrderReader orders;
	private final Refunds refunds;
	private final Idempotency idempotency;

	Payments(JdbcClient jdbc, PaymentGateway gateway, RazorpayProperties properties, OrderPlacement placement,
			OrderLifecycle lifecycle, OrderReader orders, Refunds refunds, Idempotency idempotency) {
		this.jdbc = jdbc;
		this.gateway = gateway;
		this.properties = properties;
		this.placement = placement;
		this.lifecycle = lifecycle;
		this.orders = orders;
		this.refunds = refunds;
		this.idempotency = idempotency;
	}

	/** What Razorpay's checkout hands to its success handler. */
	record Verification(@JsonProperty("razorpay_order_id") String orderId,
			@JsonProperty("razorpay_payment_id") String paymentId,
			@JsonProperty("razorpay_signature") String signature) {
	}

	/** @param amount in paise, only the part to pay online */
	record Checkout(@JsonUnwrapped OrderView order, String razorpayOrderId, long amount, String currency, String keyId,
			Instant expiresAt, boolean mock, Verification mockPayment) {
	}

	/** @param captured false when Razorpay has not confirmed the money yet */
	record Verified(OrderView order, boolean captured) {
	}

	private record Payment(long orderId, String orderCode, String orderStatus, String razorpayOrderId,
			String razorpayPaymentId, long amountPaise, String status, Instant dueAt) {
	}

	private record OrderRef(String code) {
	}

	// ---------- step 1 ----------

	Checkout createOrder(CurrentUser user, OrderRequest request, String key) {
		if (!"WALLET".equals(request.paymentMethod()) && !gateway.available()) {
			throw new ApiException(HttpStatus.BAD_GATEWAY, "Online payment is not available yet. Please pay from your wallet.");
		}
		Object result = idempotency.run(user, key, "order", request, () -> new OrderRef(placement.place(user.code(), request)));
		if (!(result instanceof OrderRef placed)) {
			String code = ((JsonNode) result).path("code").asString();
			Checkout checkout = checkout(user.code(), code);
			if (checkout.order().orderStatus().equals("PENDING") && checkout.razorpayOrderId() == null) {
				throw ApiException.conflict("This order is still being created. Please wait a moment.");
			}
			return checkout;
		}
		payment("o.code = :key", placed.code()).ifPresent(payment -> openGatewayOrder(user, payment, key));
		return checkout(user.code(), placed.code());
	}

	private void openGatewayOrder(CurrentUser user, Payment payment, String key) {
		try {
			String id = gateway.createOrder(payment.orderCode(), payment.amountPaise());
			jdbc.sql("UPDATE payments SET razorpay_order_id = :id, is_mock = :mock WHERE order_id = :order")
				.param("id", id).param("mock", gateway.mock()).param("order", payment.orderId()).update();
		}
		catch (GatewayException ex) {
			log.error("Could not create a Razorpay order for {}", payment.orderCode(), ex);
			lifecycle.cancelUnpaid(payment.orderId(), "Payment service was unavailable");
			idempotency.forget(user, key);
			throw new ApiException(HttpStatus.BAD_GATEWAY, "Payment service is unavailable. Please try again.");
		}
	}

	Checkout checkout(String memberCode, String orderCode) {
		OrderView order = orders.own(memberCode, orderCode);
		Payment payment = payment("o.code = :key", orderCode).orElse(null);
		if (payment == null) {
			return new Checkout(order, null, 0, "INR", null, null, false, null);
		}
		boolean open = order.orderStatus().equals("PENDING") && payment.razorpayOrderId() != null;
		return new Checkout(order, payment.razorpayOrderId(), payment.amountPaise(), "INR", gateway.keyId(),
				payment.dueAt(), gateway.mock(), open && gateway.mock() ? mockPayment(payment.razorpayOrderId()) : null);
	}

	private Verification mockPayment(String gatewayOrderId) {
		String paymentId = MockGateway.paymentFor(gatewayOrderId);
		return new Verification(gatewayOrderId, paymentId,
				Signatures.signPayment(gatewayOrderId, paymentId, properties.keySecret()));
	}

	// ---------- step 2 ----------

	/** A correct signature proves who sent the payment ID, not that the money arrived; Razorpay is asked for that. */
	Verified verify(CurrentUser user, Verification input) {
		if (input.orderId() == null || input.paymentId() == null || !gateway.available()) {
			throw notVerified();
		}
		Payment payment = payment("p.razorpay_order_id = :key", input.orderId())
			.filter(found -> isOwn(user, found))
			.orElseThrow(() -> ApiException.notFound("Payment not found"));
		if (!Signatures.matches(Signatures.signPayment(input.orderId(), input.paymentId(), properties.keySecret()),
				input.signature())) {
			log.warn("Wrong payment signature for order {}", payment.orderCode());
			throw notVerified();
		}
		if (payment.status().equals("CAPTURED") && input.paymentId().equals(payment.razorpayPaymentId())) {
			return new Verified(orders.get(payment.orderCode()), true);
		}
		GatewayPayment paid;
		try {
			paid = captured(gateway.payment(input.paymentId()));
		}
		catch (GatewayException ex) {
			log.warn("Could not check payment {}; waiting for the webhook", input.paymentId(), ex);
			return new Verified(orders.get(payment.orderCode()), false);
		}
		if (!matches(payment, paid)) {
			throw notVerified();
		}
		if (List.of("created", "authorized").contains(paid.status())) {
			return new Verified(orders.get(payment.orderCode()), false);
		}
		if (!paid.captured()) {
			throw notVerified();
		}
		if (confirm(payment, paid, input.signature(), "VERIFY") == Outcome.REFUNDED) {
			throw ApiException.conflict("This order had already been cancelled. Your payment is being refunded.");
		}
		return new Verified(orders.get(payment.orderCode()), true);
	}

	/** With automatic capture switched off in Razorpay, a payment is only reserved until it is captured here. */
	private GatewayPayment captured(GatewayPayment payment) {
		if (!payment.status().equals("authorized")) {
			return payment;
		}
		try {
			return gateway.capture(payment);
		}
		catch (GatewayException ex) {
			// It may have been captured in the meantime, which Razorpay reports as an error
			return gateway.payment(payment.id());
		}
	}

	private Outcome confirm(Payment payment, GatewayPayment paid, String signature, String by) {
		String method = paid.method().toUpperCase(Locale.ROOT);
		Outcome outcome = lifecycle.confirm(payment.orderId(), new PaidOnline(paid.id(), signature,
				List.of("CARD", "UPI", "NETBANKING").contains(method) ? method : null, by));
		if (outcome == Outcome.REFUNDED) {
			refunds.send(payment.orderCode());
		}
		return outcome;
	}

	private static boolean matches(Payment expected, GatewayPayment paid) {
		boolean same = Objects.equals(expected.razorpayOrderId(), paid.orderId()) && expected.amountPaise() == paid.amount()
				&& paid.currency().equals("INR");
		if (!same) {
			log.error("Payment {} does not match order {}: expected {} paise for {}, got {} {} for {}", paid.id(),
					expected.orderCode(), expected.amountPaise(), expected.razorpayOrderId(), paid.amount(), paid.currency(),
					paid.orderId());
		}
		return same;
	}

	// ---------- used by the webhook and the payments job ----------

	/** Razorpay's own message says this payment was captured. */
	void onCaptured(GatewayPayment paid) {
		payment("p.razorpay_order_id = :key", paid.orderId()).ifPresentOrElse(payment -> {
			if (matches(payment, paid)) {
				confirm(payment, paid, null, "WEBHOOK");
			}
		}, () -> log.warn("Ignored payment {} for an unknown order {}", paid.id(), paid.orderId()));
	}

	/** Settles orders whose time to pay has run out. One that fails is tried again in the next run. */
	public int settleOverdue() {
		List<Payment> overdue = payments("o.status = 'PENDING' AND o.payment_due_at <= now() ORDER BY o.id LIMIT 200", 0);
		int failed = 0;
		for (Payment payment : overdue) {
			try {
				Optional<GatewayPayment> paid = payment.razorpayOrderId() == null ? Optional.empty()
						: gateway.paymentsOf(payment.razorpayOrderId()).stream()
							.filter(found -> found.captured() || found.status().equals("authorized"))
							.map(this::captured).filter(GatewayPayment::captured).filter(found -> matches(payment, found))
							.findFirst();
				if (paid.isPresent()) {
					confirm(payment, paid.get(), null, "POLL");
				}
				else {
					lifecycle.cancelUnpaid(payment.orderId(), "Payment was not completed in time");
				}
			}
			catch (RuntimeException ex) {
				failed++;
				log.error("Could not settle overdue order {}", payment.orderCode(), ex);
			}
		}
		if (failed > 0) {
			throw new IllegalStateException(failed + " of " + overdue.size() + " overdue orders could not be settled");
		}
		return overdue.size();
	}

	// ---------- helpers ----------

	private boolean isOwn(CurrentUser user, Payment payment) {
		return orders.get(payment.orderCode()).memberId().equals(user.code());
	}

	private static ApiException notVerified() {
		return new ApiException(HttpStatus.BAD_REQUEST, NOT_VERIFIED);
	}

	private Optional<Payment> payment(String condition, Object key) {
		return payments(condition, key).stream().findFirst();
	}

	/** @param condition a constant from this class, never user input */
	private List<Payment> payments(String condition, Object key) {
		var query = jdbc.sql("""
				SELECT o.id AS order_id, o.code AS order_code, o.status AS order_status, p.razorpay_order_id,
				       p.razorpay_payment_id, p.amount_paise, p.status, o.payment_due_at
				FROM payments p JOIN orders o ON o.id = p.order_id WHERE """ + " " + condition);
		return (condition.contains(":key") ? query.param("key", key) : query)
			.query((row, n) -> new Payment(row.getLong("order_id"), row.getString("order_code"),
					row.getString("order_status"), row.getString("razorpay_order_id"), row.getString("razorpay_payment_id"),
					row.getLong("amount_paise"), row.getString("status"), row.getTimestamp("payment_due_at").toInstant()))
			.list();
	}

}
