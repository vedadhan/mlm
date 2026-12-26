package com.ayuvexa.backend.payment;

import java.nio.charset.StandardCharsets;

import com.ayuvexa.backend.common.error.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Messages from Razorpay. An event counts as processed only after its work is done; if the work fails, Razorpay
 * gets an error and sends the event again. Two copies arriving together are harmless, because confirming an
 * order twice changes nothing.
 */
@Service
class Webhook {

	private static final Logger log = LoggerFactory.getLogger(Webhook.class);

	private final JdbcClient jdbc;
	private final RazorpayProperties properties;
	private final Payments payments;
	private final RazorpayRefunds refunds;
	private final JsonMapper json;

	Webhook(JdbcClient jdbc, RazorpayProperties properties, Payments payments, RazorpayRefunds refunds, JsonMapper json) {
		this.jdbc = jdbc;
		this.properties = properties;
		this.payments = payments;
		this.refunds = refunds;
		this.json = json;
	}

	/** @param body the exact bytes received; the signature covers these and nothing else */
	void receive(byte[] body, String signature, String eventId) {
		if (!properties.available()
				|| !Signatures.matches(Signatures.sign(body, properties.webhookSecret()), signature)) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid signature");
		}
		String text = new String(body, StandardCharsets.UTF_8);
		JsonNode event = json.readTree(text);
		String type = event.path("event").asString("");
		String id = eventId == null || eventId.isBlank() ? Signatures.sign(body, "event") : eventId;
		jdbc.sql("""
				INSERT INTO payment_events (event_id, event_type, payload, received_at)
				VALUES (:id, :type, :payload::jsonb, now()) ON CONFLICT DO NOTHING""")
			.param("id", id).param("type", type).param("payload", text).update();
		boolean done = jdbc.sql("SELECT processed_at IS NOT NULL FROM payment_events WHERE event_id = :id")
			.param("id", id).query(Boolean.class).single();
		if (done) {
			return;
		}
		handle(type, event.path("payload"));
		jdbc.sql("UPDATE payment_events SET processed_at = now() WHERE event_id = :id").param("id", id).update();
	}

	private void handle(String type, JsonNode payload) {
		JsonNode payment = payload.path("payment").path("entity");
		JsonNode refund = payload.path("refund").path("entity");
		switch (type) {
			case "payment.captured", "order.paid" -> payments.onCaptured(RazorpayGateway.map(payment));
			// The customer can try again in the same window, so the order keeps waiting
			case "payment.failed" -> {
				String reason = payment.path("error_description").asString("");
				jdbc.sql("UPDATE payments SET last_failure = :reason WHERE razorpay_order_id = :order AND status = 'CREATED'")
					.param("reason", reason.length() > 255 ? reason.substring(0, 255) : reason)
					.param("order", payment.path("order_id").asString("")).update();
			}
			case "refund.processed" -> refunds.markRefunded(refund.path("payment_id").asString(""), refund.path("id").asString(null));
			case "refund.failed" -> log.error("Razorpay could not refund payment {}. Refund it by hand in the Razorpay dashboard.",
					refund.path("payment_id").asString(""));
			default -> log.debug("Ignored Razorpay event {}", type);
		}
	}

}
