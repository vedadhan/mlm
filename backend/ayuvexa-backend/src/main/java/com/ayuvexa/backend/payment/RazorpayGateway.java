package com.ayuvexa.backend.payment;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

/** Razorpay's REST API: https://razorpay.com/docs/api */
class RazorpayGateway implements PaymentGateway {

	private final RazorpayProperties properties;
	private final RestClient http;

	RazorpayGateway(RazorpayProperties properties) {
		this.properties = properties;
		var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
		requests.setReadTimeout(Duration.ofSeconds(15));
		this.http = RestClient.builder()
			.baseUrl(properties.baseUrl())
			.requestFactory(requests)
			.defaultHeaders(headers -> headers.setBasicAuth(properties.keyId(), properties.keySecret()))
			.build();
	}

	@Override
	public boolean available() {
		return properties.available();
	}

	@Override
	public boolean mock() {
		return false;
	}

	@Override
	public String keyId() {
		return properties.keyId();
	}

	@Override
	public String createOrder(String orderCode, long amount) {
		// Razorpay refuses a receipt it has seen before, and test databases start again from the same order codes
		String receipt = orderCode + "-" + UUID.randomUUID().toString().substring(0, 8);
		String id = post("/v1/orders", null,
				Map.of("amount", amount, "currency", "INR", "receipt", receipt, "notes", Map.of("order", orderCode)))
			.path("id").asString("");
		if (id.isEmpty()) {
			throw new GatewayException("Razorpay returned no order ID", null);
		}
		return id;
	}

	@Override
	public GatewayPayment payment(String paymentId) {
		return map(get("/v1/payments/{id}", paymentId));
	}

	@Override
	public List<GatewayPayment> paymentsOf(String gatewayOrderId) {
		return get("/v1/orders/{id}/payments", gatewayOrderId).path("items").valueStream().map(RazorpayGateway::map).toList();
	}

	@Override
	public GatewayPayment capture(GatewayPayment payment) {
		return map(post("/v1/payments/{id}/capture", null, Map.of("amount", payment.amount(), "currency", payment.currency()),
				payment.id()));
	}

	@Override
	public GatewayRefund refund(String paymentId, long amount, String key) {
		return mapRefund(post("/v1/payments/{id}/refund", key, Map.of("amount", amount), paymentId));
	}

	@Override
	public GatewayRefund refundStatus(String refundId) {
		return mapRefund(get("/v1/refunds/{id}", refundId));
	}

	static GatewayPayment map(JsonNode payment) {
		return new GatewayPayment(payment.path("id").asString(""), payment.path("order_id").asString(""),
				payment.path("amount").asLong(0), payment.path("currency").asString(""), payment.path("status").asString(""),
				payment.path("method").asString(""), payment.path("amount_refunded").asLong(0));
	}

	private static GatewayRefund mapRefund(JsonNode refund) {
		return new GatewayRefund(refund.path("id").asString(""), refund.path("status").asString(""));
	}

	private JsonNode get(String path, String id) {
		return call(() -> http.get().uri(path, id).retrieve().body(JsonNode.class));
	}

	private JsonNode post(String path, String refundKey, Object body, Object... id) {
		return call(() -> http.post().uri(path, id).contentType(MediaType.APPLICATION_JSON).headers(headers -> {
			if (refundKey != null) {
				headers.set("X-Refund-Idempotency", refundKey);
			}
		}).body(body).retrieve().body(JsonNode.class));
	}

	private static JsonNode call(Supplier<JsonNode> request) {
		try {
			JsonNode answer = request.get();
			if (answer == null) {
				throw new GatewayException("Razorpay sent an empty answer", null);
			}
			return answer;
		}
		catch (RestClientException ex) {
			throw new GatewayException("Razorpay request failed: " + ex.getMessage(), ex);
		}
	}

}
