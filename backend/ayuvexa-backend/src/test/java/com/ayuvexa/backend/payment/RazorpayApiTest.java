package com.ayuvexa.backend.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.stream.IntStream;

import com.ayuvexa.backend.Api.Reply;
import com.ayuvexa.backend.ApiTest;
import com.ayuvexa.backend.order.ShopTestBase;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The real Razorpay client, webhook and job endpoints, against a fake Razorpay. */
@ApiTest
class RazorpayApiTest extends ShopTestBase {

	private static final String KEY_SECRET = "key-secret";
	private static final String WEBHOOK_SECRET = "webhook-secret";
	private static final FakeRazorpay RAZORPAY = new FakeRazorpay();
	private static final RSAKey GOOGLE = key();

	@Autowired
	Payments payments;

	@Autowired
	RazorpayRefunds refunds;

	String product;

	@DynamicPropertySource
	static void useFakeServers(DynamicPropertyRegistry registry) {
		RAZORPAY.serve("/jwks", new JWKSet(GOOGLE.toPublicJWK()).toString());
		registry.add("app.razorpay.mock", () -> false);
		registry.add("app.razorpay.key-id", () -> "rzp_test_1");
		registry.add("app.razorpay.key-secret", () -> KEY_SECRET);
		registry.add("app.razorpay.webhook-secret", () -> WEBHOOK_SECRET);
		registry.add("app.razorpay.base-url", RAZORPAY::url);
		registry.add("app.jobs.jwks-uri", () -> RAZORPAY.url() + "/jwks");
	}

	@BeforeEach
	void setUp() {
		RAZORPAY.down = false;
		RAZORPAY.refundsDown = false;
		RAZORPAY.refundStatus = "processed";
		product = product(10);
	}

	@Test
	void aCardPaymentIsCheckedWithRazorpay() {
		Reply order = buy(product, 1, "RAZORPAY");
		assertThat(order.text("razorpayOrderId")).startsWith("order_");
		assertThat(order.text("keyId")).isEqualTo("rzp_test_1");
		assertThat(order.body().get("mock").asBoolean()).isFalse();
		assertThat(order.body().get("mockPayment").isNull()).isTrue();
		assertThat(RAZORPAY.authorizations).last().isEqualTo("Basic " + Base64.getEncoder().encodeToString("rzp_test_1:key-secret".getBytes()));
		assertThat(order.raw().body()).doesNotContain(KEY_SECRET);

		// Razorpay only reserved the money: it is captured by the application
		var payment = RAZORPAY.pay(order.text("razorpayOrderId"), 10500, "authorized");
		Reply paid = verify(payment);
		assertThat(paid.status()).isEqualTo(200);
		assertThat(paid.text("paymentMode")).isEqualTo("Card");
		assertThat(payment.status).isEqualTo("captured");
	}

	@Test
	void aSignatureAloneIsNotEnough() {
		Reply order = buy(product, 2, "RAZORPAY");
		assertThat(verify(RAZORPAY.pay(order.text("razorpayOrderId"), 100, "captured")).status()).isEqualTo(400);
		assertThat(verify(RAZORPAY.pay(order.text("razorpayOrderId"), 21000, "failed")).status()).isEqualTo(400);
		assertThat(verify(RAZORPAY.pay(order.text("razorpayOrderId"), 21000, "created")).status()).isEqualTo(202);
		assertThat(api.get("/payments/orders/" + order.text("id"), token).text("status")).isEqualTo("pending");
	}

	@Test
	void whenRazorpayIsDownNothingIsHeld() {
		fund("50");
		RAZORPAY.down = true;
		String body = order(product, 1, "WALLET_PLUS_RAZORPAY", "");
		Reply failed = api.send("POST", "/payments/create-order", body, token, "Idempotency-Key", "down-1");
		assertThat(failed.status()).isEqualTo(502);
		assertThat(failed.text("message")).isEqualTo("Payment service is unavailable. Please try again.");
		assertThat(balance()).isEqualTo("50.00");
		assertThat(stock(product)).isEqualTo(10);
		RAZORPAY.down = false;
		assertThat(api.send("POST", "/payments/create-order", body, token, "Idempotency-Key", "down-1").status()).isEqualTo(201);
	}

	@Test
	void theWebhookFinishesWhatVerifyCouldNot() {
		Reply order = buy(product, 1, "RAZORPAY");
		var payment = RAZORPAY.pay(order.text("razorpayOrderId"), 10500, "captured");
		RAZORPAY.down = true;
		assertThat(verify(payment).status()).isEqualTo(202);
		String event = event("payment.captured", payment);
		assertThat(webhook(event, "wrong", "e1").status()).isEqualTo(400);
		assertThat(webhook(event, Signatures.sign(bytes(event), KEY_SECRET), "e1").status()).isEqualTo(400);
		assertThat(webhook(event, null, "e1").status()).isEqualTo(400);
		assertThat(send(event).status()).isEqualTo(200);
		assertThat(api.get("/payments/orders/" + order.text("id"), token).text("status")).isEqualTo("processing");
		assertThat(send(event("order.paid", payment)).status()).isEqualTo(200);
		assertThat(verify(payment).status()).isEqualTo(200);
		assertThat(payment(order.text("id"), "confirmed_by")).isEqualTo("WEBHOOK");
	}

	@Test
	void verifyAndWebhooksArrivingTogetherConfirmOnce() {
		Reply order = buy(product, 1, "RAZORPAY");
		var payment = RAZORPAY.pay(order.text("razorpayOrderId"), 10500, "captured");
		String event = event("payment.captured", payment);
		String signature = Signatures.sign(bytes(event), WEBHOOK_SECRET);
		List<Integer> statuses = IntStream.range(0, 12).parallel()
			.mapToObj(i -> i % 2 == 0 ? verify(payment).status() : webhook(event, signature, "same" + i % 4).status()).toList();
		assertThat(statuses).containsOnly(200);
		assertThat(count("bv_entries WHERE source_ref = '" + order.text("id") + "'")).isEqualTo(1);
		assertThat(count("invoices v JOIN orders o ON o.id = v.order_id WHERE o.code = '" + order.text("id") + "'")).isEqualTo(1);
		assertThat(stock(product)).isEqualTo(9);
	}

	@Test
	void otherWebhookEventsAreHandledOrIgnored() {
		Reply order = buy(product, 1, "RAZORPAY");
		var failed = RAZORPAY.pay(order.text("razorpayOrderId"), 10500, "failed");
		send(event("payment.failed", failed).replace("\"entity\":\"payment\"", "\"error_description\":\"Card declined\""));
		assertThat(payment(order.text("id"), "last_failure")).isEqualTo("Card declined");
		assertThat(send("{\"event\":\"invoice.paid\",\"payload\":{}}").status()).isEqualTo(200);
		assertThat(send(event("payment.captured", new FakeRazorpay.Payment("pay_x", "order_unknown", 1, "captured"))).status()).isEqualTo(200);
		assertThat(send(event("payment.captured", new FakeRazorpay.Payment("pay_y", order.text("razorpayOrderId"), 1, "captured"))).status()).isEqualTo(200);
		assertThat(api.get("/payments/orders/" + order.text("id"), token).text("status")).isEqualTo("pending");
	}

	@Test
	void theJobFindsPaymentsNobodyReported() {
		String paid = buy(product, 1, "RAZORPAY").text("id");
		String unpaid = buy(product, 1, "RAZORPAY").text("id");
		RAZORPAY.pay(payment(paid, "razorpay_order_id"), 10500, "authorized");
		RAZORPAY.pay(payment(unpaid, "razorpay_order_id"), 10500, "failed");
		timeOut(paid);
		timeOut(unpaid);
		RAZORPAY.down = true;
		assertThatThrownBy(payments::settleOverdue).hasMessageContaining("could not be settled");
		assertThat(status(paid)).as("never cancelled without asking Razorpay").isEqualTo("PENDING");
		RAZORPAY.down = false;
		payments.settleOverdue();
		assertThat(status(paid)).isEqualTo("CONFIRMED");
		assertThat(status(unpaid)).isEqualTo("CANCELLED");
	}

	@Test
	void aRefundIsRepeatedUntilItWorksButPaidOnce() {
		String order = buy(product, 1, "RAZORPAY").text("id");
		var payment = RAZORPAY.pay(payment(order, "razorpay_order_id"), 10500, "captured");
		verify(payment);
		RAZORPAY.refundsDown = true;
		assertThat(api.post("/members/" + me + "/orders/" + order + "/cancel", "{}", token).status()).isEqualTo(200);
		assertThat(payment(order, "status")).isEqualTo("REFUND_PENDING");
		assertThatThrownBy(refunds::retryAll).hasMessageContaining("refunds failed");
		RAZORPAY.refundsDown = false;
		RAZORPAY.refundStatus = "pending";
		refunds.retryAll();
		refunds.retryAll();
		assertThat(payment(order, "status")).isEqualTo("REFUND_PENDING");
		assertThat(payment(order, "razorpay_refund_id")).startsWith("rfnd_");
		send("{\"event\":\"refund.processed\",\"payload\":{\"refund\":{\"entity\":{\"id\":\"%s\",\"payment_id\":\"%s\"}}}}"
			.formatted(payment(order, "razorpay_refund_id"), payment.id));
		assertThat(payment(order, "status")).isEqualTo("REFUNDED");
		assertThat(payment.refunded).isEqualTo(10500);
		// The first webhook can still arrive after all this
		assertThat(send(event("payment.captured", payment)).status()).isEqualTo(200);
		assertThat(status(order)).isEqualTo("CANCELLED");
		assertThat(payment.refunded).isEqualTo(10500);
	}

	@Test
	void aRefundMadeInTheDashboardIsRecognised() {
		String order = buy(product, 1, "RAZORPAY").text("id");
		var payment = RAZORPAY.pay(payment(order, "razorpay_order_id"), 10500, "captured");
		verify(payment);
		payment.refunded = 10500;
		api.post("/members/" + me + "/orders/" + order + "/cancel", "{}", token);
		assertThat(payment(order, "status")).isEqualTo("REFUNDED");
		assertThat(payment.refunded).isEqualTo(10500);
	}

	// ---------- scheduled jobs ----------

	@Test
	void onlyGooglesTokenStartsAJob() throws Exception {
		Reply done = job("payments", token(GOOGLE, "https://mlm.test", "jobs@mlm.test", 300));
		assertThat(done.status()).as(done.raw().body()).isEqualTo(200);
		assertThat(done.text("status")).isEqualTo("done");
		Reply nightly = job("nightly", token(GOOGLE, "https://mlm.test", "jobs@mlm.test", 300));
		assertThat(nightly.body().get("tasks").valueStream().map(task -> task.get("name").asString())).containsExactly(
				"expired-batches", "matching-closing", "monthly-closing", "wallet-check");
		assertThat(nightly.text("status")).isEqualTo("done");
		assertThat(job("other", token(GOOGLE, "https://mlm.test", "jobs@mlm.test", 300)).status()).isEqualTo(404);

		assertThat(job("payments", null).status()).isEqualTo(401);
		assertThat(job("payments", admin).status()).isEqualTo(401);
		assertThat(job("payments", token(GOOGLE, "https://other.test", "jobs@mlm.test", 300)).status()).isEqualTo(401);
		assertThat(job("payments", token(GOOGLE, "https://mlm.test", "someone@else.test", 300)).status()).isEqualTo(401);
		assertThat(job("payments", token(GOOGLE, "https://mlm.test", "jobs@mlm.test", -300)).status()).isEqualTo(401);
		assertThat(job("payments", token(key(), "https://mlm.test", "jobs@mlm.test", 300)).status()).isEqualTo(401);
	}

	@Test
	void aFailedTaskIsReportedAndTheOthersStillRun() throws Exception {
		String order = buy(product, 1, "RAZORPAY").text("id");
		timeOut(order);
		RAZORPAY.down = true;
		Reply failed = job("payments", token(GOOGLE, "https://mlm.test", "jobs@mlm.test", 300));
		assertThat(failed.status()).isEqualTo(500);
		assertThat(failed.body().at("/tasks/0/status").asString()).isEqualTo("failed");
		assertThat(failed.body().at("/tasks/1/status").asString()).isEqualTo("done");
		RAZORPAY.down = false;
		assertThat(job("payments", token(GOOGLE, "https://mlm.test", "jobs@mlm.test", 300)).status()).isEqualTo(200);
		assertThat(status(order)).isEqualTo("CANCELLED");
	}

	// ---------- helpers ----------

	private Reply verify(FakeRazorpay.Payment payment) {
		return api.post("/payments/verify", "{\"razorpay_order_id\":\"%s\",\"razorpay_payment_id\":\"%s\",\"razorpay_signature\":\"%s\"}"
			.formatted(payment.orderId, payment.id, Signatures.signPayment(payment.orderId, payment.id, KEY_SECRET)), token);
	}

	private static String event(String type, FakeRazorpay.Payment payment) {
		return "{\"event\":\"%s\",\"payload\":{\"payment\":{\"entity\":%s}}}".formatted(type, payment.json());
	}

	private Reply send(String event) {
		return webhook(event, Signatures.sign(bytes(event), WEBHOOK_SECRET), "evt_" + next());
	}

	private Reply webhook(String event, String signature, String id) {
		return signature == null ? api.send("POST", "/payments/webhook", event, null, "X-Razorpay-Event-Id", id)
				: api.send("POST", "/payments/webhook", event, null, "X-Razorpay-Event-Id", id, "X-Razorpay-Signature", signature);
	}

	private Reply job(String name, String token) {
		return api.post("/internal/jobs/" + name, null, token);
	}

	private String status(String order) {
		return jdbc.sql("SELECT status FROM orders WHERE code = :c").param("c", order).query(String.class).single();
	}

	private int count(String from) {
		return jdbc.sql("SELECT count(*) FROM " + from).query(Integer.class).single();
	}

	private static byte[] bytes(String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	private static RSAKey key() {
		try {
			return new RSAKeyGenerator(2048).keyID("google-1").generate();
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static String token(RSAKey key, String audience, String email, int seconds) throws Exception {
		var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("google-1").build(),
				new JWTClaimsSet.Builder().issuer("https://accounts.google.com").audience(audience).claim("email", email)
					.claim("email_verified", true).expirationTime(Date.from(Instant.now().plusSeconds(seconds))).build());
		jwt.sign(new RSASSASigner(key));
		return jwt.serialize();
	}

}
