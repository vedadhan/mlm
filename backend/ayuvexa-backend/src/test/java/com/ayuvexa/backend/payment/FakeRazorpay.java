package com.ayuvexa.backend.payment;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Behaves like Razorpay's API, as far as this application uses it, and can be told to fail. */
class FakeRazorpay {

	static class Payment {

		final String id;
		final String orderId;
		final long amount;
		volatile String status;
		volatile long refunded;

		Payment(String id, String orderId, long amount, String status) {
			this.id = id;
			this.orderId = orderId;
			this.amount = amount;
			this.status = status;
		}

		String json() {
			return """
					{"id":"%s","entity":"payment","order_id":"%s","amount":%d,"currency":"INR","status":"%s","method":"card","amount_refunded":%d}"""
				.formatted(id, orderId, amount, status, refunded);
		}

	}

	final Map<String, Payment> payments = new ConcurrentHashMap<>();
	final Map<String, String> refundsByKey = new ConcurrentHashMap<>();
	final List<String> authorizations = new CopyOnWriteArrayList<>();
	volatile boolean down;
	volatile boolean refundsDown;
	volatile String refundStatus = "processed";
	private final AtomicInteger sequence = new AtomicInteger();
	private final Map<String, String> extra = new ConcurrentHashMap<>();
	private final HttpServer server;

	FakeRazorpay() {
		try {
			server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
		server.setExecutor(Executors.newCachedThreadPool(work -> {
			Thread thread = new Thread(work);
			thread.setDaemon(true);
			return thread;
		}));
		server.createContext("/", this::handle);
		server.start();
	}

	String url() {
		return "http://localhost:" + server.getAddress().getPort();
	}

	void serve(String path, String json) {
		extra.put(path, json);
	}

	Payment pay(String orderId, long amount, String status) {
		Payment payment = new Payment("pay_" + sequence.incrementAndGet(), orderId, amount, status);
		payments.put(payment.id, payment);
		return payment;
	}

	private void handle(HttpExchange exchange) throws IOException {
		String[] path = exchange.getRequestURI().getPath().split("/");
		JsonNode body = JsonMapper.shared().readTree(exchange.getRequestBody().readAllBytes());
		String fixed = extra.get(exchange.getRequestURI().getPath());
		if (fixed != null) {
			respond(exchange, 200, fixed);
			return;
		}
		authorizations.add(String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")));
		if (down) {
			respond(exchange, 503, "{}");
			return;
		}
		String action = path.length > 4 ? path[4] : "";
		if (path[2].equals("orders") && action.equals("payments")) {
			respond(exchange, 200, "{\"items\":[" + String.join(",",
					payments.values().stream().filter(p -> p.orderId.equals(path[3])).map(Payment::json).toList()) + "]}");
		}
		else if (path[2].equals("orders")) {
			respond(exchange, 200, "{\"id\":\"order_%d\",\"amount\":%d}".formatted(sequence.incrementAndGet(), body.get("amount").asLong()));
		}
		else if (path[2].equals("refunds")) {
			respond(exchange, 200, "{\"id\":\"%s\",\"status\":\"%s\"}".formatted(path[3], refundStatus));
		}
		else {
			payment(exchange, payments.get(path[3]), action, body);
		}
	}

	private synchronized void payment(HttpExchange exchange, Payment payment, String action, JsonNode body) throws IOException {
		if (action.equals("capture")) {
			if (!payment.status.equals("authorized")) {
				respond(exchange, 400, "{\"error\":{\"code\":\"BAD_REQUEST_ERROR\"}}");
				return;
			}
			payment.status = "captured";
		}
		if (action.equals("refund")) {
			String key = exchange.getRequestHeaders().getFirst("X-Refund-Idempotency");
			String known = refundsByKey.get(key);
			if (refundsDown || (known == null && payment.refunded + body.get("amount").asLong() > payment.amount)) {
				respond(exchange, refundsDown ? 503 : 400, "{}");
				return;
			}
			if (known == null) {
				known = "rfnd_" + sequence.incrementAndGet();
				refundsByKey.put(key, known);
				payment.refunded += body.get("amount").asLong();
			}
			respond(exchange, 200, "{\"id\":\"%s\",\"status\":\"%s\"}".formatted(known, refundStatus));
			return;
		}
		respond(exchange, 200, payment.json());
	}

	private static void respond(HttpExchange exchange, int status, String json) throws IOException {
		byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		try (var out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}

}
