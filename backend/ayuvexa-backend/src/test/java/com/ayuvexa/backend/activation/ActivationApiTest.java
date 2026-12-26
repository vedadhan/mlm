package com.ayuvexa.backend.activation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import com.ayuvexa.backend.Api.Reply;
import com.ayuvexa.backend.ApiTest;
import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.order.ShopTestBase;
import com.ayuvexa.backend.wallet.WalletLedger;
import com.ayuvexa.backend.wallet.WalletType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

@ApiTest
class ActivationApiTest extends ShopTestBase {

	@Autowired
	WalletLedger wallets;

	@Autowired
	TransactionTemplate transactions;

	@Test
	void aMemberActivatesSomeoneBelow() {
		String below = member(me);
		String deeper = member(below);
		topUp("6000");
		assertThat(mine("/activatable").body().valueStream().map(m -> m.get("id").asString())).containsExactly(me, below, deeper);

		Reply done = activate(" " + deeper.toLowerCase() + " ", "starter");
		assertThat(done.status()).as(done.raw().body()).isEqualTo(201);
		assertThat(done.text("id")).startsWith("ACT");
		assertThat(done.text("mode")).isEqualTo("Top-up wallet");
		assertThat(done.text("paidBy")).isEqualTo(me);
		assertThat(done.text("deliveryStatus")).isEqualTo("pending");
		assertThat(topUpBalance()).isEqualTo("3500.00");
		assertThat(value(deeper, "status")).isEqualTo("ACTIVE");
		assertThat(value(deeper, "self_bv")).isEqualTo("500");
		assertThat(value(deeper, "self_dp")).as("a package is not a repurchase").isEqualTo("0.00");
		assertThat(value(below, "left_bv")).isEqualTo("500");
		assertThat(value(me, "left_bv")).isEqualTo("500");
		assertThat(mine("/activatable").body()).hasSize(2);
		assertThat(mine("/activations").body()).hasSize(1);
		assertThat(mine("/topup-wallet/ledger?type=debit").body().get(0).get("description").asString())
			.isEqualTo("ID activation " + deeper + " — Starter Wellness Kit");
		assertThat(api.get("/admin/transactions?category=Activation&memberId=" + me, admin).body()).hasSize(1);
		assertThat(api.get("/members/" + deeper + "/dashboard", signIn(deeper)).body().at("/package/name").asString())
			.isEqualTo("Starter Wellness Kit");

		Reply again = activate(deeper, "starter");
		assertThat(again.status()).isEqualTo(409);
		assertThat(again.text("message")).isEqualTo(deeper + " is already active");
		assertThat(topUpBalance()).isEqualTo("3500.00");
	}

	@Test
	void theRulesAreChecked() {
		String above = signIn(member("AYU100245"));
		String mineToo = member(me);
		topUp("2499");
		assertThat(activate(me, "starter").text("message")).isEqualTo("Insufficient top-up wallet balance");
		assertThat(activate(me, "nothing").text("message")).isEqualTo("Select a package");
		assertThat(activate(me, null).status()).isEqualTo(422);
		assertThat(activate("AYU999999", "starter").status()).isEqualTo(404);
		assertThat(activate(null, "starter").status()).isEqualTo(404);
		assertThat(activate("AYU100245", "starter").text("message")).startsWith("You can activate your own ID");
		assertThat(api.post("/members/" + me + "/activations", body(me, "starter"), above).status()).isEqualTo(403);
		assertThat(api.get("/members/" + me + "/activatable", above).status()).isEqualTo(403);
		assertThat(api.get("/admin/activations", token).status()).isEqualTo(403);
		assertThat(api.post("/admin/activations", "{\"memberId\":\"%s\",\"packageId\":\"starter\"}".formatted(me), token).status()).isEqualTo(403);
		assertThat(api.get("/admin/packages", token).status()).isEqualTo(403);
		assertThat(topUpBalance()).isEqualTo("2499.00");
		assertThat(value(mineToo, "status")).isEqualTo("INACTIVE");
	}

	@Test
	void simultaneousRequestsActivateAndChargeOnce() {
		topUp("20000");
		List<Integer> statuses = IntStream.range(0, 8).parallel().mapToObj(i -> i % 2 == 0 ? activate(me, "starter").status()
				: record(me, "starter", "Cash").status()).toList();
		assertThat(statuses).filteredOn(s -> s == 201).hasSize(1);
		assertThat(statuses).filteredOn(s -> s == 409).hasSize(7);
		assertThat(value(me, "self_bv")).isEqualTo("500");
		boolean paid = mine("/activations").body().size() == 1;
		assertThat(topUpBalance()).isEqualTo(paid ? "17500.00" : "20000.00");
	}

	@Test
	void aRepeatedKeyReturnsTheFirstAnswer() {
		topUp("5000");
		String path = "/members/" + me + "/activations";
		Reply first = api.send("POST", path, body(me, "starter"), token, "Idempotency-Key", "act-1");
		Reply again = api.send("POST", path, body(me, "starter"), token, "Idempotency-Key", "act-1");
		assertThat(again.status()).isEqualTo(201);
		assertThat(again.text("id")).isEqualTo(first.text("id"));
		assertThat(topUpBalance()).isEqualTo("2500.00");
	}

	@Test
	void administratorsRecordOtherPaymentsAndFollowTheKit() {
		assertThat(record(me, "starter", "Bitcoin").status()).isEqualTo(422);
		Reply done = record(me.toLowerCase(), "starter", "UPI");
		assertThat(done.status()).isEqualTo(201);
		assertThat(done.text("mode")).isEqualTo("UPI");
		assertThat(done.body().get("paidBy").isNull()).isTrue();
		assertThat(mine("/activations").body()).isEmpty();
		assertThat(record(me, "starter", "UPI").status()).isEqualTo(409);

		String path = "/admin/activations/" + done.text("id") + "/delivery";
		assertThat(api.send("PUT", path, "{\"status\":\"lost\"}", admin).status()).isEqualTo(422);
		assertThat(api.send("PUT", path, "{\"status\":\"dispatched\"}", admin).body().get("deliveredAt").isNull()).isTrue();
		Reply delivered = api.send("PUT", path, "{\"status\":\"delivered\"}", admin);
		assertThat(delivered.body().get("deliveredAt").isNull()).isFalse();
		assertThat(api.send("PUT", path, "{\"status\":\"delivered\"}", admin).body()).as("the first date is kept").isEqualTo(delivered.body());
		assertThat(api.send("PUT", "/admin/activations/ACT1/delivery", "{\"status\":\"delivered\"}", admin).status()).isEqualTo(404);
		assertThat(api.get("/admin/activations?deliveryStatus=delivered&packageId=starter&memberId=" + me, admin).body()).hasSize(1);
		assertThat(api.get("/admin/activations?deliveryStatus=pending&memberId=" + me, admin).body()).isEmpty();
		LocalDate today = LocalDate.now(BusinessTime.ZONE);
		assertThat(api.get("/admin/activations?from=" + today + "&to=" + today + "&memberId=" + me, admin).body()).hasSize(1);
		assertThat(api.get("/admin/activations?to=" + today.minusDays(1) + "&memberId=" + me, admin).body()).isEmpty();
		assertThat(delivered.text("mobile")).hasSize(10);
		assertThat(delivered.text("sponsorId")).startsWith("AYU");
		assertThat(delivered.body().get("joinedAt").isNull()).isFalse();
		assertThat(jdbc.sql("SELECT count(*) FROM audit_log WHERE entity_ref = :c").param("c", done.text("id")).query(Integer.class).single()).isEqualTo(3);
	}

	@Test
	void aPackageKeepsTheIdActiveWhenAnOrderIsCancelled() {
		record(me, "starter", "Admin");
		fund("500");
		String order = buy(product(5), 1, "WALLET").text("id");
		api.post("/members/" + me + "/orders/" + order + "/cancel", "{}", token);
		assertThat(memberStatus()).isEqualTo("ACTIVE");
		assertThat(value(me, "self_bv")).isEqualTo("500");
	}

	@Test
	void packagesCanBeManagedWithoutChangingHistory() {
		String input = "{\"name\":\"Trial Kit %d\",\"amount\":\"%s\",\"bv\":\"100\"}";
		int n = next();
		assertThat(api.post("/admin/packages", input.formatted(n, "-5"), admin).status()).isEqualTo(422);
		assertThat(api.post("/admin/packages", "{\"name\":\"X\"}", admin).status()).isEqualTo(422);
		Reply made = api.post("/admin/packages", input.formatted(n, "750"), admin);
		assertThat(made.status()).isEqualTo(201);
		assertThat(made.body().get("active").asBoolean()).isTrue();
		assertThat(api.post("/admin/packages", input.formatted(n, "750"), admin).status()).isEqualTo(409);
		assertThat(api.get("/config", null).body().get("activationPackages").toString()).contains(made.text("id"));

		String activation = record(me, made.text("id"), "Cash").text("id");
		Reply changed = api.send("PUT", "/admin/packages/" + made.text("id"), "{\"amount\":900,\"active\":false}", admin);
		assertThat(changed.body().get("bv").asInt()).as("left out, so kept").isEqualTo(100);
		assertThat(api.get("/config", null).body().get("activationPackages").toString()).doesNotContain(made.text("id"));
		assertThat(record(member(me), made.text("id"), "Cash").text("message")).isEqualTo("Select a package");
		var old = api.get("/admin/activations?memberId=" + me, admin).body().get(0);
		assertThat(old.get("id").asString()).isEqualTo(activation);
		assertThat(old.get("amount").asInt()).isEqualTo(750);
		assertThat(api.send("PUT", "/admin/packages/none", "{\"bv\":1}", admin).status()).isEqualTo(404);
	}

	private Reply activate(String target, String packageId) {
		return api.post("/members/" + me + "/activations", body(target, packageId), token);
	}

	private Reply record(String target, String packageId, String mode) {
		return api.post("/admin/activations", "{\"memberId\":\"%s\",\"packageId\":\"%s\",\"mode\":\"%s\"}".formatted(target, packageId, mode), admin);
	}

	private static String body(String target, String packageId) {
		return "{\"targetId\":%s,\"packageId\":%s}".formatted(target == null ? "null" : "\"" + target + "\"",
				packageId == null ? "null" : "\"" + packageId + "\"");
	}

	private void topUp(String amount) {
		long id = Long.parseLong(value(me, "id"));
		transactions.executeWithoutResult(status -> wallets.credit(id, WalletType.TOPUP, new BigDecimal(amount),
				new WalletLedger.Event("adjustment", "TOP" + next(), "Test funds")));
	}

	private String topUpBalance() {
		return jdbc.sql("SELECT balance::text FROM wallets WHERE type = 'TOPUP' AND member_id = " + value(me, "id")).query(String.class).single();
	}

	private String value(String member, String column) {
		return jdbc.sql("SELECT " + column + "::text FROM members WHERE code = :c").param("c", member).query(String.class).single();
	}

}
