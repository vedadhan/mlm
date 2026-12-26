package com.ayuvexa.backend.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;

import com.ayuvexa.backend.Api.Reply;
import com.ayuvexa.backend.ApiTest;
import com.ayuvexa.backend.catalog.ProductAdmin;
import com.ayuvexa.backend.payment.Payments;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Catalogue, cart and orders, with payments in mock mode. */
@ApiTest
class ShopApiTest extends ShopTestBase {

	@Autowired
	Payments payments;

	@Autowired
	ProductAdmin products;

	// ---------- catalogue ----------

	@Test
	void anyoneCanBrowseVisibleProducts() {
		assertThat(api.get("/products", null).body().size()).isGreaterThanOrEqualTo(18);
		assertThat(api.get("/products?category=oral-care", null).body()).hasSize(2);
		assertThat(api.get("/products?q=TULSI", null).body()).hasSize(1);
		assertThat(api.get("/products?q=%25", null).body()).isEmpty();
		assertThat(api.get("/products?bestSeller=true", null).body().valueStream().allMatch(p -> p.get("bestSeller").asBoolean())).isTrue();
		assertThat(api.get("/categories", null).body()).isNotEmpty();
		Reply tulsi = api.get("/products/p101", null);
		assertThat(tulsi.body().has("isActive")).isTrue();
		assertThat(tulsi.body().has("active")).isFalse();
		assertThat(tulsi.body().has("version")).isFalse();

		String hidden = product(5);
		assertThat(api.post("/admin/products/" + hidden + "/toggle", null, admin).body().get("isActive").asBoolean()).isFalse();
		assertThat(api.get("/products/" + hidden, null).status()).isEqualTo(404);
		assertThat(buy(hidden, 1, "RAZORPAY").status()).isEqualTo(422);
		assertThat(api.get("/admin/products", token).status()).isEqualTo(403);
	}

	@Test
	void theProductFormCannotUndoASale() {
		String id = product(10);
		String loaded = api.get("/admin/products", admin).body().valueStream().filter(p -> p.get("id").asString().equals(id))
			.findFirst().orElseThrow().toString();
		fund("1000");
		buy(id, 2, "WALLET");
		assertThat(api.send("PUT", "/admin/products/" + id, loaded, admin).status()).isEqualTo(409);
		assertThat(stock(id)).isEqualTo(8);

		String form = "{\"name\":\"Renamed\",\"category\":\"health-care\",\"mrp\":\"150\",\"dp\":\"%s\",\"bv\":\"50\",\"stock\":\"%s\"}";
		assertThat(api.send("PUT", "/admin/products/" + id, form.formatted("151", "8"), admin).text("message")).isEqualTo("DP cannot be higher than MRP");
		assertThat(api.send("PUT", "/admin/products/" + id, form.formatted("100", "20"), admin).body().get("stock").asInt()).isEqualTo(20);
		Reply less = api.send("PUT", "/admin/products/" + id, form.formatted("100", "3"), admin);
		assertThat(less.body().get("stock").asInt()).isEqualTo(3);
		assertThat(less.text("size")).as("a field the form leaves out is kept").isEqualTo("100 g");
	}

	@Test
	void theEarliestExpirySellsFirstAndExpiredStockNever() {
		String id = product(0);
		String batch = "{\"batchNo\":\"%s\",\"mfgDate\":\"2026-01-01\",\"expiryDate\":\"%s\",\"receivedQty\":%d,\"costPrice\":40}";
		String path = "/admin/products/" + id + "/batches";
		assertThat(api.post(path, batch.formatted("LATE", "2098-01-01", 5), admin).status()).isEqualTo(201);
		assertThat(api.post(path, batch.formatted("SOON", "2097-01-01", 2), admin).status()).isEqualTo(201);
		assertThat(api.post(path, batch.formatted("SOON", "2097-01-01", 2), admin).status()).isEqualTo(409);
		assertThat(api.post(path, batch.formatted("OLD", "2020-01-01", 2), admin).status()).isEqualTo(422);
		fund("1000");
		String order = buy(id, 3, "WALLET").text("id");
		assertThat(mine("/orders/" + order + "/invoice").body().at("/lines/0/batchNo").asString()).isEqualTo("SOON, LATE");
		assertThat(mine("/orders/" + order + "/invoice").body().at("/lines/0/expiryDate").asString()).isEqualTo("2097-01-01");

		jdbc.sql("UPDATE product_batches SET expiry_date = current_date - 1 WHERE batch_no = 'LATE'").update();
		assertThat(buy(id, 1, "WALLET").text("message")).endsWith("is out of stock");
		assertThat(products.removeExpired()).isEqualTo(1);
		assertThat(stock(id)).isZero();
	}

	@Test
	void aRecalledBatchIsNotShippedEvenIfItWasAlreadyReserved() {
		String id = product(4);
		Reply waiting = buy(id, 1, "RAZORPAY");
		long batch = api.get("/admin/products/" + id + "/batches", admin).body().get(0).get("id").asLong();
		assertThat(api.send("PATCH", "/admin/batches/" + batch, "{\"status\":\"recalled\"}", admin).status()).isEqualTo(422);
		assertThat(api.send("PATCH", "/admin/batches/" + batch, "{\"adjustQty\":-4,\"note\":\"Damaged\"}", admin).status()).isEqualTo(422);
		assertThat(api.send("PATCH", "/admin/batches/" + batch, "{\"status\":\"recalled\",\"note\":\"Quality\"}", admin).status()).isEqualTo(200);
		assertThat(stock(id)).isZero();
		assertThat(verify(waiting).status()).isEqualTo(409);
		assertThat(mine("/orders/" + waiting.text("id")).text("cancelReason")).contains("recalled");
		assertThat(payment(waiting.text("id"), "status")).isEqualTo("REFUNDED");
	}

	@Test
	void picturesAreCheckedAndPublic() {
		String id = product(1);
		byte[] png = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2 };
		assertThat(api.upload("/admin/products/" + id + "/image", "a.pdf", "%PDF-1.4".getBytes(), admin).status()).isEqualTo(422);
		String url = api.upload("/admin/products/" + id + "/image", "a.png", png, admin).text("imageUrl");
		assertThat(url).startsWith("/api/products/" + id + "/image?v=");
		Reply image = api.get(url.substring(4), null);
		assertThat(image.status()).isEqualTo(200);
		assertThat(image.raw().headers().firstValue("Content-Type")).contains("image/png");
		assertThat(image.raw().headers().firstValue("Cache-Control").orElse("")).contains("max-age=31536000");
	}

	@Test
	void alertsAndCategories() {
		String id = product(3);
		assertThat(api.get("/admin/inventory/alerts", admin).body().get("lowStock").toString()).contains("\"" + id + "\"");
		String name = "Baby Care " + next();
		Reply made = api.post("/admin/categories", "{\"name\":\"%s\",\"tone\":\"#112233\"}".formatted(name), admin);
		assertThat(made.text("id")).startsWith("baby-care-");
		assertThat(api.post("/admin/categories", "{\"name\":\"%s\"}".formatted(name), admin).status()).isEqualTo(409);
		assertThat(api.send("PUT", "/admin/categories/" + made.text("id"), "{\"name\":\"X\",\"active\":false}", admin).body().get("active").asBoolean()).isFalse();
	}

	// ---------- cart ----------

	@Test
	void theCartKeepsQuantitiesAndIsOrderedWhenNoItemsAreSent() {
		String a = product(5);
		String b = product(1);
		String cart = "/members/" + me + "/cart";
		api.post(cart + "/items", "{\"productId\":\"%s\",\"qty\":1}".formatted(a), token);
		Reply two = api.post(cart + "/items", "{\"productId\":\"%s\",\"qty\":1}".formatted(a), token);
		assertThat(two.body().get("count").asInt()).isEqualTo(2);
		Reply merged = api.post(cart + "/merge", "{\"items\":[{\"productId\":\"%s\",\"qty\":1},{\"productId\":\"%s\",\"qty\":3},{\"productId\":\"gone\",\"qty\":1}]}".formatted(a, b), token);
		assertThat(merged.body().get("count").asInt()).isEqualTo(5);
		assertThat(merged.body().at("/totals/dp").asInt()).isEqualTo(525);
		assertThat(merged.body().at("/warnings/0/message").asString()).isEqualTo("Only 1 left");
		assertThat(api.send("PATCH", cart + "/items/" + b, "{\"qty\":0}", token).body().get("lines")).hasSize(1);
		assertThat(api.send("PATCH", cart + "/items/" + a, "{\"qty\":100}", token).status()).isEqualTo(422);
		assertThat(api.post(cart + "/items", "{\"productId\":\"nope\",\"qty\":1}", token).status()).isEqualTo(404);

		fund("500");
		Reply ordered = api.post("/payments/create-order", "{\"paymentMethod\":\"WALLET\",\"address\":\"Lucknow\"}", token);
		assertThat(ordered.body().at("/items/0/qty").asInt()).isEqualTo(2);
		assertThat(mine("/cart").body().get("count").asInt()).isZero();
		assertThat(api.post("/payments/create-order", "{\"paymentMethod\":\"WALLET\",\"address\":\"Lucknow\"}", token).text("message")).isEqualTo("Your cart is empty");
	}

	// ---------- wallet orders ----------

	@Test
	void aWalletOrderDoesEverythingAtOnceAndCancellingUndoesIt() {
		String id = product(10);
		fund("1000");
		Reply order = buy(id, 2, "WALLET");
		assertThat(order.status()).isEqualTo(201);
		assertThat(order.text("status")).isEqualTo("processing");
		assertThat(order.text("paymentMode")).isEqualTo("Wallet");
		assertThat(order.body().get("amount").asInt()).isZero();
		assertThat(order.body().get("razorpayOrderId").isNull()).isTrue();
		assertThat(order.text("invoiceNo")).matches("AYU/\\d\\d-\\d\\d/\\d{6}");
		assertThat(balance()).isEqualTo("790.00");
		assertThat(stock(id)).isEqualTo(8);
		assertThat(memberStatus()).isEqualTo("ACTIVE");
		assertThat(selfBv()).isEqualTo(100);
		assertThat(mine("/wallet/ledger").body().get(0).get("description").asString()).isEqualTo("Product purchase " + order.text("id"));

		var invoice = mine("/orders/" + order.text("id") + "/invoice").body();
		assertThat(invoice.get("taxable").asDouble()).isEqualTo(200);
		assertThat(invoice.get("cgst").asDouble()).isEqualTo(5);
		assertThat(invoice.get("igst").asDouble()).isZero();
		assertThat(invoice.at("/payment/wallet").asInt()).isEqualTo(210);

		Reply cancelled = api.post("/members/" + me + "/orders/" + order.text("id") + "/cancel", "{\"reason\":\"Ordered by mistake\"}", token);
		assertThat(cancelled.text("status")).isEqualTo("cancelled");
		assertThat(cancelled.text("cancelReason")).isEqualTo("Ordered by mistake");
		assertThat(balance()).isEqualTo("1000.00");
		assertThat(stock(id)).isEqualTo(10);
		assertThat(memberStatus()).isEqualTo("INACTIVE");
		assertThat(selfBv()).isZero();
		assertThat(api.post("/members/" + me + "/orders/" + order.text("id") + "/cancel", "{}", token).status()).isEqualTo(409);
		assertThat(balance()).isEqualTo("1000.00");
	}

	@Test
	void anotherOrderKeepsTheIdActive() {
		String id = product(10);
		fund("1000");
		String first = buy(id, 1, "WALLET").text("id");
		String second = buy(id, 1, "WALLET").text("id");
		api.post("/members/" + me + "/orders/" + first + "/cancel", null, token);
		assertThat(memberStatus()).isEqualTo("ACTIVE");
		api.post("/members/" + me + "/orders/" + second + "/cancel", null, token);
		assertThat(memberStatus()).isEqualTo("INACTIVE");
	}

	@Test
	void theRequestCannotSetPricesOrBadQuantities() {
		String id = product(200);
		fund("1000");
		String cheap = order(id, 1, "WALLET", ",\"totalDp\":1,\"payable\":1").replace("\"qty\":1", "\"qty\":1,\"dp\":1");
		assertThat(api.post("/payments/create-order", cheap, token).body().get("totalDp").asInt()).isEqualTo(105);
		for (int qty : new int[] { 0, -1, 100 }) {
			assertThat(buy(id, qty, "WALLET").status()).as("quantity " + qty).isEqualTo(422);
		}
		String twice = "{\"items\":[{\"productId\":\"%s\",\"qty\":60},{\"productId\":\"%s\",\"qty\":60}],\"paymentMethod\":\"RAZORPAY\",\"address\":\"x\"}".formatted(id, id);
		assertThat(api.post("/payments/create-order", twice, token).status()).isEqualTo(422);
		assertThat(buy(id, 1, "CASH").status()).isEqualTo(422);
		assertThat(buy(id, 9, "WALLET").text("message")).startsWith("Insufficient wallet balance. Add funds");
		assertThat(balance()).isEqualTo("895.00");
	}

	@Test
	void theLastItemsCannotBeSoldTwice() {
		String id = product(5);
		fund("5000");
		List<Integer> statuses = IntStream.range(0, 12).parallel().mapToObj(i -> buy(id, 1, i % 2 == 0 ? "WALLET" : "RAZORPAY").status()).toList();
		assertThat(statuses).filteredOn(s -> s == 201).hasSize(5);
		assertThat(statuses).filteredOn(s -> s == 422).hasSize(7);
		assertThat(stock(id)).isZero();
	}

	@Test
	void invoiceNumbersHaveNoGaps() {
		String id = product(50);
		fund("5000");
		IntStream.range(0, 10).parallel().forEach(i -> buy(id, i % 3 == 0 ? 60 : 1, "WALLET"));
		List<Integer> numbers = jdbc.sql("SELECT right(invoice_no, 6)::int FROM invoices ORDER BY 1").query(Integer.class).list();
		assertThat(numbers).isEqualTo(IntStream.rangeClosed(1, numbers.size()).boxed().toList());
	}

	@Test
	void deliveryToAnotherStateIsChargedIgst() {
		String id = product(5);
		fund("500");
		String to = ",\"shipping\":{\"name\":\"Asha\",\"mobile\":\"9811012345\",\"line1\":\"5 MG Road\",\"city\":\"Patna\",\"state\":\"%s\",\"pincode\":\"800001\"}";
		assertThat(api.post("/payments/create-order", order(id, 1, "WALLET", to.formatted("Atlantis")), token).text("message")).isEqualTo("Select a state");
		Reply order = api.post("/payments/create-order", order(id, 1, "WALLET", to.formatted("bihar")), token);
		assertThat(order.text("address")).isEqualTo("Asha, 9811012345, 5 MG Road, Patna, Bihar - 800001");
		var invoice = mine("/orders/" + order.text("id") + "/invoice").body();
		assertThat(invoice.get("igst").asInt()).isEqualTo(5);
		assertThat(invoice.get("cgst").asInt()).isZero();
	}

	// ---------- online and split orders ----------

	@Test
	void aSplitOrderIsPaidFromBoth() {
		String id = product(5);
		fund("100");
		Reply order = api.post("/payments/create-order", order(id, 2, "WALLET_PLUS_RAZORPAY", ",\"walletAmount\":60"), token);
		assertThat(order.text("status")).isEqualTo("pending");
		assertThat(order.text("paymentMode")).isEqualTo("Wallet + Razorpay");
		assertThat(order.body().get("amount").asInt()).isEqualTo(15000);
		assertThat(order.body().get("mock").asBoolean()).isTrue();
		assertThat(balance()).isEqualTo("40.00");
		assertThat(stock(id)).isEqualTo(3);
		assertThat(mine("/orders").body()).isEmpty();
		assertThat(mine("/orders?includePending=true").body()).hasSize(1);
		assertThat(mine("/orders/" + order.text("id") + "/invoice").status()).isEqualTo(409);
		assertThat(memberStatus()).isEqualTo("INACTIVE");
		assertThat(api.get("/payments/orders/" + order.text("id"), token).body().get("mockPayment")).isEqualTo(order.body().get("mockPayment"));

		Reply paid = verify(order);
		assertThat(paid.status()).isEqualTo(200);
		assertThat(paid.text("status")).isEqualTo("processing");
		assertThat(paid.text("paymentMode")).isEqualTo("Wallet + UPI");
		assertThat(memberStatus()).isEqualTo("ACTIVE");
		assertThat(verify(order).status()).isEqualTo(200);
		assertThat(selfBv()).isEqualTo(100);

		api.send("PUT", "/admin/orders/" + order.text("id") + "/status", "{\"status\":\"cancelled\"}", admin);
		assertThat(balance()).isEqualTo("100.00");
		assertThat(payment(order.text("id"), "status")).isEqualTo("REFUNDED");
		assertThat(stock(id)).isEqualTo(5);
	}

	@Test
	void splitAmountsAreChecked() {
		String id = product(5);
		assertThat(api.post("/payments/create-order", order(id, 1, "WALLET_PLUS_RAZORPAY", ""), token).status()).isEqualTo(422);
		fund("200");
		for (String bad : List.of("-10", "0", "104.50", "105", "201", "10.001")) {
			assertThat(api.post("/payments/create-order", order(id, 1, "WALLET_PLUS_RAZORPAY", ",\"walletAmount\":" + bad), token).status()).as(bad).isEqualTo(422);
		}
		assertThat(balance()).isEqualTo("200.00");
		assertThat(stock(id)).isEqualTo(5);
		Reply all = api.post("/payments/create-order", order(id, 2, "WALLET_PLUS_RAZORPAY", ""), token);
		assertThat(all.body().get("walletAmount").asInt()).isEqualTo(200);
		assertThat(all.body().get("amount").asInt()).isEqualTo(1000);
	}

	@Test
	void aForgedOrForeignPaymentIsRefused() {
		String id = product(5);
		Reply order = buy(id, 1, "RAZORPAY");
		String proof = order.body().get("mockPayment").toString();
		String signature = order.body().at("/mockPayment/razorpay_signature").asString();
		assertThat(api.post("/payments/verify", proof.replace(signature, "0".repeat(64)), token).status()).isEqualTo(400);
		assertThat(api.post("/payments/verify", proof.replace("\"" + signature + "\"", "null"), token).status()).isEqualTo(400);
		assertThat(api.post("/payments/verify", "{}", token).status()).isEqualTo(400);
		String other = signIn(member(me));
		assertThat(api.post("/payments/verify", proof, other).status()).isEqualTo(404);
		assertThat(api.get("/payments/orders/" + order.text("id"), other).status()).isEqualTo(404);

		// The proof of a cheap order must not pay for another one
		Reply second = buy(id, 3, "RAZORPAY");
		String mixed = second.body().get("mockPayment").toString()
			.replace(second.body().at("/mockPayment/razorpay_payment_id").asString(), order.body().at("/mockPayment/razorpay_payment_id").asString())
			.replace(second.body().at("/mockPayment/razorpay_signature").asString(), signature);
		assertThat(api.post("/payments/verify", mixed, token).status()).isEqualTo(400);
		assertThat(mine("/orders").body()).isEmpty();
	}

	@Test
	void anUnpaidOrderExpiresAndALatePaymentIsRefunded() {
		String id = product(5);
		fund("50");
		Reply order = api.post("/payments/create-order", order(id, 1, "WALLET_PLUS_RAZORPAY", ""), token);
		assertThat(payments.settleOverdue()).isZero();
		timeOut(order.text("id"));
		assertThat(payments.settleOverdue()).isEqualTo(1);
		assertThat(balance()).isEqualTo("50.00");
		assertThat(stock(id)).isEqualTo(5);
		assertThat(payment(order.text("id"), "status")).isEqualTo("EXPIRED");
		assertThat(verify(order).status()).isEqualTo(409);
		assertThat(payment(order.text("id"), "status")).isEqualTo("REFUNDED");
		assertThat(balance()).isEqualTo("50.00");
		assertThat(memberStatus()).isEqualTo("INACTIVE");
	}

	@Test
	void aRepeatedKeyCreatesOneOrder() {
		String id = product(5);
		String body = order(id, 1, "RAZORPAY", "");
		Reply first = api.send("POST", "/payments/create-order", body, token, "Idempotency-Key", "k1");
		Reply again = api.send("POST", "/payments/create-order", body, token, "Idempotency-Key", "k1");
		assertThat(again.body()).isEqualTo(first.body());
		assertThat(stock(id)).isEqualTo(4);
		List<Integer> statuses = IntStream.range(0, 5).parallel()
			.mapToObj(i -> api.send("POST", "/payments/create-order", body, token, "Idempotency-Key", "k2").status()).toList();
		assertThat(statuses).contains(201).allMatch(s -> s == 201 || s == 409);
		assertThat(stock(id)).isEqualTo(3);
	}

	@Test
	void retailOrdersArePricedAtMrpAndPaidOnline() {
		String id = product(5);
		fund("1000");
		String customer = ",\"orderType\":\"RETAIL\",\"customerName\":\"Asha\",\"customerMobile\":\"9811012345\"";
		assertThat(api.post("/payments/create-order", order(id, 1, "WALLET", customer), token).status()).isEqualTo(422);
		assertThat(api.post("/payments/create-order", order(id, 1, "RAZORPAY", ",\"orderType\":\"RETAIL\""), token).status()).isEqualTo(422);
		Reply order = api.post("/payments/create-order", order(id, 1, "RAZORPAY", customer), token);
		assertThat(order.body().get("amount").asInt()).isEqualTo(15000);
		assertThat(order.text("type")).isEqualTo("retail");
		verify(order);
		assertThat(mine("/orders/" + order.text("id") + "/invoice").body().at("/buyer/name").asString()).isEqualTo("Asha");
	}

	// ---------- administration ----------

	@Test
	void administratorsMoveOrdersForwardOnly() {
		String id = product(9);
		fund("1000");
		String a = buy(id, 1, "WALLET").text("id");
		Reply shipped = status(a, "shipped", ",\"courier\":\"India Post\",\"trackingNo\":\"EL1\"");
		assertThat(shipped.text("courier")).isEqualTo("India Post");
		assertThat(api.post("/members/" + me + "/orders/" + a + "/cancel", "{}", token).status()).isEqualTo(409);
		assertThat(status(a, "processing", "").status()).isEqualTo(422);
		assertThat(status(a, "delivered", "").text("status")).isEqualTo("delivered");
		assertThat(status(a, "delivered", "").text("trackingNo")).isEmpty();
		assertThat(status(a, "cancelled", "").status()).isEqualTo(409);

		String b = buy(id, 1, "WALLET").text("id");
		assertThat(status(b, "delivered", "").text("status")).isEqualTo("delivered");
		assertThat(jdbc.sql("SELECT to_status FROM order_status_history h JOIN orders o ON o.id = h.order_id WHERE o.code = :c ORDER BY h.id")
			.param("c", b).query(String.class).list()).containsExactly("PENDING", "CONFIRMED", "SHIPPED", "DELIVERED");
		assertThat(api.get("/admin/orders?status=delivered&memberId=" + me, admin).body()).hasSize(2);
		assertThat(api.get("/admin/orders?status=processing&memberId=" + me, admin).body()).isEmpty();
		assertThat(api.get("/admin/orders/" + b + "/invoice", admin).status()).isEqualTo(200);
		assertThat(status("ORD1", "shipped", "").status()).isEqualTo(404);
	}

	@Test
	void ordersArePrivate() {
		String id = product(9);
		fund("1000");
		String order = buy(id, 1, "WALLET").text("id");
		String other = member(me);
		String otherToken = signIn(other);
		for (String path : List.of("/orders/" + order, "/orders/" + order + "/invoice")) {
			assertThat(api.get("/members/" + other + path, otherToken).status()).as(path).isEqualTo(404);
			assertThat(api.get("/members/" + me + path, otherToken).status()).as(path).isEqualTo(403);
		}
		assertThat(api.post("/members/" + other + "/orders/" + order + "/cancel", "{}", otherToken).status()).isEqualTo(404);
		assertThat(api.get("/admin/orders", token).status()).isEqualTo(403);
		assertThat(api.send("PUT", "/admin/orders/" + order + "/status", "{\"status\":\"shipped\"}", token).status()).isEqualTo(403);
		assertThat(api.post("/payments/create-order", order(id, 1, "WALLET", ""), null).status()).isEqualTo(401);
		assertThat(api.post("/payments/create-order", order(id, 1, "WALLET", ""), admin).status()).isEqualTo(403);
	}

	private Reply verify(Reply order) {
		return api.post("/payments/verify", order.body().get("mockPayment").toString(), token);
	}

	private Reply status(String order, String status, String more) {
		return api.send("PUT", "/admin/orders/" + order + "/status", "{\"status\":\"%s\"%s}".formatted(status, more), admin);
	}

	private long selfBv() {
		return jdbc.sql("SELECT self_bv FROM members WHERE code = :c").param("c", me).query(Long.class).single();
	}

}
