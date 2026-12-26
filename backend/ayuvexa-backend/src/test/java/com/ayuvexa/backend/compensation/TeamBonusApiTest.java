package com.ayuvexa.backend.compensation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.ayuvexa.backend.Api.Reply;
import com.ayuvexa.backend.ApiTest;
import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.order.ShopTestBase;
import com.ayuvexa.backend.wallet.WalletLedger;
import com.ayuvexa.backend.wallet.WalletType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/** The shopping wallet, the bonuses of specification section 5.14 and the payout limit, with the default rates. */
@TestPropertySource(properties = "test.database=teambonus")
@ApiTest
class TeamBonusApiTest extends ShopTestBase {

	@Autowired
	WalletLedger wallets;

	@Autowired
	TransactionTemplate transactions;

	@Autowired
	Closings closings;

	private LocalDate lastWeek;

	@BeforeEach
	void cleanPlan() {
		lastWeek = BusinessTime.weekStart(LocalDate.now(BusinessTime.ZONE)).minusWeeks(1);
		for (String table : List.of("matching_closings", "closing_runs", "member_period_bv", "incomes", "payout_runs")) {
			jdbc.sql("DELETE FROM " + table).update();
		}
		// Members of earlier tests must not share in the pools of the next one
		jdbc.sql("UPDATE members SET status = 'INACTIVE', carry_forward_left_bv = 0, carry_forward_right_bv = 0 WHERE code <> 'AYU100245'").update();
		jdbc.sql("DELETE FROM setting_history WHERE key = 'plan.confirmed'").update();
		jdbc.sql("INSERT INTO setting_history (key, starts_on, value) VALUES ('plan.confirmed', :day, 'true')").param("day", lastWeek).update();
		Map.of("payout.limit_pct", "", "level.enabled", "false", "pool.enabled", "false", "royalty.enabled", "false",
				"royalty.star_directs", "10", "royalty.crown_directs", "20", "matching.weekly_cap", "5000", "pool.cap_multiple", "25")
			.forEach(this::set);
		jdbc.sql("UPDATE activation_packages SET weekly_cap = 0, direct_bonus = 0").update();
		jdbc.sql("DELETE FROM package_items").update();
		activate(me);
	}

	// ---------- shopping wallet ----------

	@Test
	void theShoppingWalletPaysPartOfAnOrder() {
		String product = product(20);
		fund("1000");
		give(me, WalletType.SHOPPING, "300");
		assertThat(api.post("/payments/create-order", order(product, 4, "WALLET", ",\"shoppingAmount\":210.01"), token).text("message"))
			.isEqualTo("You can pay at most ₹210 of this order from your shopping wallet");
		assertThat(api.post("/payments/create-order", order(product, 4, "WALLET", ",\"shoppingAmount\":-1"), token).status()).isEqualTo(422);
		assertThat(api.post("/payments/create-order", order(product, 4, "RAZORPAY",
				",\"shoppingAmount\":10,\"orderType\":\"RETAIL\",\"customerName\":\"Asha\",\"customerMobile\":\"9876543210\""), token).text("message"))
			.startsWith("The shopping wallet can only be used for your own orders");

		Reply paid = api.post("/payments/create-order", order(product, 4, "WALLET", ",\"shoppingAmount\":210"), token);
		assertThat(paid.status()).as(paid.raw().body()).isEqualTo(201);
		assertThat(paid.text("paymentMode")).isEqualTo("Shopping + Wallet");
		assertThat(paid.body().get("shoppingAmount").asInt()).isEqualTo(210);
		assertThat(paid.body().get("walletAmount").asInt()).isEqualTo(210);
		assertThat(balance()).isEqualTo("790.00");
		assertThat(mine("/shopping-wallet").body().get("balance").asInt()).isEqualTo(90);
		assertThat(mine("/shopping-wallet/ledger?type=debit").body()).hasSize(1);
		assertThat(mine("/orders/" + paid.text("id") + "/invoice").body().at("/payment/shopping").asInt()).isEqualTo(210);

		assertThat(api.post("/payments/create-order", order(product, 4, "WALLET", ",\"shoppingAmount\":91"), token).text("message"))
			.isEqualTo("Insufficient wallet balance");
		assertThat(balance()).as("nothing is taken for a failed order").isEqualTo("790.00");

		Reply online = api.post("/payments/create-order", order(product, 4, "RAZORPAY", ",\"shoppingAmount\":90"), token);
		assertThat(online.body().get("amount").asInt()).isEqualTo(33_000);
		assertThat(api.post("/members/" + me + "/orders/" + online.text("id") + "/cancel", "{}", token).status()).isEqualTo(200);
		assertThat(api.post("/members/" + me + "/orders/" + paid.text("id") + "/cancel", "{}", token).status()).isEqualTo(200);
		assertThat(mine("/shopping-wallet").body().get("balance").asInt()).as("both came back").isEqualTo(300);
		assertThat(balance()).isEqualTo("1000.00");
		List<String> ids = api.get("/admin/transactions?memberId=" + me, admin).body().valueStream().map(row -> row.get("id").asString()).toList();
		assertThat(ids).doesNotHaveDuplicates();
	}

	@Test
	void aTenthOfTheTeamBonusesGoesToTheShoppingWallet() {
		income("leadership-bonus", 500);
		income("bonanza", 500);
		assertThat(api.post("/admin/payouts/release", null, admin).body().get("released").asInt()).isEqualTo(2);
		// Each is 465 after 2% TDS and 5% admin charge; 46 of the first goes shopping
		assertThat(balance()).isEqualTo("884.00");
		assertThat(mine("/shopping-wallet").body().get("balance").asInt()).isEqualTo(46);
	}

	// ---------- repurchases ----------

	@Test
	void aRepurchasePaysTheSponsorsAbove() {
		String below = member(me);
		String buyer = member(below);
		activate(below);
		deliver(orderBy(buyer, 0));
		assertThat(incomes()).as("the first order activates the ID and is no repurchase").containsExactlyInAnyOrder(below + " direct-referral 10");

		clearIncomes();
		deliver(orderBy(buyer, 210)); // 420 DP, 200 BV
		assertThat(incomes()).containsExactlyInAnyOrder(below + " direct-referral 10", below + " buyback-bonus 100",
				me + " buyback-bonus 12", "AYU100245 buyback-bonus 12", below + " repurchase-level 10",
				me + " repurchase-level 10", "AYU100245 repurchase-level 10");

		clearIncomes();
		jdbc.sql("UPDATE members SET status = 'INACTIVE' WHERE code = :c").param("c", below).update();
		deliver(orderBy(buyer, 0));
		assertThat(incomes()).as("an inactive sponsor is skipped, not replaced")
			.containsExactlyInAnyOrder(me + " buyback-bonus 12", "AYU100245 buyback-bonus 12");

		clearIncomes();
		set("plan.confirmed", "false");
		deliver(orderBy(buyer, 0));
		set("plan.confirmed", "true");
		jdbc.sql("DELETE FROM setting_history WHERE key = 'plan.confirmed'").update();
		assertThat(incomes()).isEmpty();
	}

	@Test
	void oneSaleNeverPaysMoreThanTheLimit() {
		set("payout.limit_pct", "10");
		String below = member(me);
		String buyer = member(below);
		activate(below);
		activate(buyer);
		deliver(orderBy(buyer, 210));
		// 164 is earned but only 42 may be paid
		assertThat(gross("%")).isBetween(35, 42);
		assertThat(incomes()).contains(below + " buyback-bonus 25");
	}

	// ---------- closing ----------

	@Test
	void theSponsorEarnsOnTheMatchingOfDirects() {
		String below = member(me);
		activate(below);
		volume(below, 1000, 1500);
		volume(me, 300, 300);
		JsonNode preview = api.post("/admin/closings/preview", period(), admin).body();
		assertThat(close().get("gross")).isEqualTo(preview.get("gross"));
		assertThat(incomes()).containsExactlyInAnyOrder(below + " matching-bonus 1000", me + " matching-bonus 300",
				me + " leadership-bonus 100", "AYU100245 leadership-bonus 30");
		assertThat(preview.get("gross").asInt()).isEqualTo(1430);
	}

	@Test
	void aPackageCanHaveItsOwnWeeklyCap() {
		String below = member(me);
		packageFor(below, "family");
		jdbc.sql("UPDATE activation_packages SET weekly_cap = 700 WHERE code = 'family'").update();
		clearIncomes();
		volume(below, 9000, 9000);
		volume(me, 9000, 9000);
		close();
		assertThat(incomes()).contains(below + " matching-bonus 700", me + " matching-bonus 5000", me + " leadership-bonus 70");
	}

	@Test
	void theClosingStaysWithinTheLimitAndMakesUpForTheRest() {
		String below = member(me);
		String buyer = member(below);
		packageFor(buyer, "starter"); // sales of 2,500
		clearIncomes();
		jdbc.sql("UPDATE activations SET activated_at = :at::date + time '12:00' WHERE member_id = (SELECT id FROM members WHERE code = :c)")
			.param("at", lastWeek).param("c", buyer).update();
		activate(below);
		set("payout.limit_pct", "40");
		volume(below, 2000, 2000);
		JsonNode done = close();
		assertThat(done.get("periodSales").asInt()).isEqualTo(2500);
		assertThat(done.get("gross").asInt()).isBetween(995, 1000);
		assertThat(done.get("gross").asInt() + done.get("cappedAmount").asInt()).isEqualTo(2200);
		assertThat(gross("%")).isEqualTo(done.get("gross").asInt());

		for (String table : List.of("matching_closings", "closing_runs", "incomes")) {
			jdbc.sql("DELETE FROM " + table).update();
		}
		income("growth-bonus", 1300);
		jdbc.sql("UPDATE incomes SET income_date = :at::date + time '12:00'").param("at", lastWeek).update();
		assertThat(close().get("gross").asInt()).as("already 300 above the limit").isZero();
		assertThat(jdbc.sql("SELECT payout_overrun::int FROM closing_runs").query(Integer.class).single()).isEqualTo(300);
		var week = new ClosingType.Period(ClosingType.WEEKLY, lastWeek.plusWeeks(1));
		assertThat(jdbc.sql("SELECT count(*) FROM closing_runs WHERE period_start < :s").param("s", week.start()).query(Integer.class).single()).isEqualTo(1);
		assertThat(new PayoutLimit(jdbc).of(week, settings(), new BigDecimal("1000")).remaining()).isEqualByComparingTo("100");
	}

	// ---------- the bonuses that are off at first ----------

	@Test
	void levelsArePaidOnActivation() {
		String below = member(me);
		String joining = member(below);
		activate(below);
		packageFor(joining, "starter"); // 100 PV, 500 BV
		assertThat(incomes()).as("off by default").containsExactly(below + " direct-referral 25");

		clearIncomes();
		set("level.enabled", "true");
		set("payout.limit_pct", "60");
		jdbc.sql("UPDATE activation_packages SET direct_bonus = 1000 WHERE code = 'starter'").update();
		packageFor(member(below), "starter");
		assertThat(incomes()).containsExactlyInAnyOrder(below + " direct-referral 1000", me + " level-bonus 100",
				"AYU100245 level-bonus 50");
	}

	@Test
	void theClubSharesItsNewActivations() {
		set("payout.limit_pct", "100");
		set("pool.enabled", "true");
		set("royalty.enabled", "true");
		set("royalty.star_directs", "1");
		set("royalty.crown_directs", "2");
		String star = member(me);
		packageFor(me, "starter");
		packageFor(star, "starter");
		String third = member(star);
		packageFor(third, "starter");
		jdbc.sql("UPDATE activations SET activated_at = :at::date - 3").param("at", lastWeek).update();
		String fresh = member(me);
		packageFor(fresh, "starter"); // 100 PV, last week
		packageFor(member(me), "family"); // a club without earlier members
		clearIncomes();
		jdbc.sql("UPDATE activations SET activated_at = :at::date + 1 WHERE activated_at > :at::date + 7").param("at", lastWeek).update();
		jdbc.sql("DELETE FROM member_period_bv").update();
		close();
		// 150 shared by three; 25 shared by the two Stars. Whoever joined last week does not share yet
		assertThat(incomes()).containsExactlyInAnyOrder(me + " pool-bonus 50", star + " pool-bonus 50", third + " pool-bonus 50",
				me + " royalty-bonus 12", star + " royalty-bonus 12");

		jdbc.sql("DELETE FROM closing_runs").update();
		jdbc.sql("UPDATE incomes SET source_key = 'earlier:' || id, gross = 80 WHERE type = 'pool-bonus' AND member_id = (SELECT id FROM members WHERE code = :c)")
			.param("c", third).update();
		jdbc.sql("UPDATE incomes SET source_key = 'earlier:' || id WHERE source_key NOT LIKE 'earlier:%'").update();
		set("pool.cap_multiple", "1"); // 100 each in a lifetime
		close();
		assertThat(jdbc.sql("SELECT SUM(gross)::int FROM incomes WHERE type = 'pool-bonus' GROUP BY member_id").query(Integer.class).list())
			.containsExactly(100, 100, 100);
	}

	@Test
	void theCostlyBonusesNeedALimitFirst() {
		String message = "Set payout.limit_pct before switching on the level, pool or royalty bonus";
		for (String key : List.of("level", "pool", "royalty")) {
			assertThat(change("{\"" + key + ".enabled\":true}").text("message")).isEqualTo(message);
		}
		assertThat(types()).doesNotContain("pool-bonus").contains("leadership-bonus");
		Reply done = change("{\"pool.enabled\":true,\"payout.limit_pct\":40,\"level.percents\":[60,40]}");
		assertThat(done.status()).as(done.raw().body()).isEqualTo(200);
		assertThat(done.body().get("level.percents")).hasSize(2);
		assertThat(types()).contains("pool-bonus");
		assertThat(change("{\"payout.limit_pct\":null}").text("message")).isEqualTo(message);
		assertThat(change("{\"royalty.crown_directs\":5}").status()).isEqualTo(422);
		for (String wrong : List.of("[]", "[-1]", "[\"a\"]", "5")) {
			assertThat(change("{\"level.percents\":" + wrong + "}").status()).as(wrong).isEqualTo(422);
		}
		assertThat(change("{\"pool.enabled\":false,\"payout.limit_pct\":null,\"level.percents\":[100,50,25,50,25,25,25,25,50]}").status()).isEqualTo(200);
	}

	// ---------- packages ----------

	@Test
	void aKitTakesItsContentFromTheStock() {
		String product = product(5);
		String path = "/admin/packages/starter";
		assertThat(put(path, "{\"items\":[{\"productId\":\"%s\",\"qty\":0}]}".formatted(product)).status()).isEqualTo(422);
		assertThat(put(path, "{\"items\":[{\"productId\":\"p999\",\"qty\":1}]}").text("message")).isEqualTo("Product p999 does not exist");
		assertThat(put(path, "{\"items\":[{\"productId\":\"%1$s\",\"qty\":1},{\"productId\":\"%1$s\",\"qty\":1}]}".formatted(product)).status()).isEqualTo(422);
		assertThat(put(path, "{\"directBonus\":2501,\"amount\":2500}").status()).isEqualTo(422);
		Reply saved = put(path, "{\"weeklyCap\":6000,\"items\":[{\"productId\":\"%s\",\"qty\":3}]}".formatted(product));
		assertThat(saved.status()).as(saved.raw().body()).isEqualTo(200);
		assertThat(saved.body().at("/items/0/qty").asInt()).isEqualTo(3);
		assertThat(put(path, "{\"active\":true}").body().get("items")).as("left out, so kept").hasSize(1);
		JsonNode offered = api.get("/config", null).body().at("/activationPackages/0");
		assertThat(offered.at("/contents/0").asString()).startsWith("3 × Test product");
		assertThat(offered.get("weeklyCap").asInt()).isEqualTo(6000);

		String first = member(me);
		packageFor(first, "starter");
		assertThat(stock(product)).isEqualTo(2);
		assertThat(api.get("/admin/activations?memberId=" + first, admin).body().at("/0/items/0/qty").asInt()).isEqualTo(3);
		String second = member(me);
		give(me, WalletType.TOPUP, "2500");
		Reply none = api.post("/members/" + me + "/activations", "{\"targetId\":\"%s\",\"packageId\":\"starter\"}".formatted(second), token);
		assertThat(none.text("message")).endsWith("is out of stock");
		assertThat(mine("/topup-wallet").body().get("balance").asInt()).as("not charged").isEqualTo(2500);
		assertThat(stock(product)).isEqualTo(2);
		assertThat(put(path, "{\"weeklyCap\":0,\"items\":[]}").body().get("items")).isEmpty();
		assertThat(api.post("/members/" + me + "/activations", "{\"targetId\":\"%s\",\"packageId\":\"starter\"}".formatted(second), token).status()).isEqualTo(201);
	}

	// ---------- helpers ----------

	private void set(String key, String value) {
		jdbc.sql("UPDATE plan_settings SET value = :value WHERE key = :key").param("value", value).param("key", key).update();
	}

	private PlanSettings.Values settings() {
		return new PlanSettings(jdbc).load();
	}

	private Reply change(String body) {
		return put("/admin/settings", body);
	}

	private Reply put(String path, String body) {
		return api.send("PUT", path, body, admin);
	}

	private List<String> types() {
		return api.get("/config", null).body().get("incentiveTypes").valueStream().map(type -> type.get("id").asString()).toList();
	}

	private void activate(String code) {
		jdbc.sql("UPDATE members SET status = 'ACTIVE', activated_at = now() WHERE code = :c").param("c", code).update();
	}

	private void packageFor(String code, String id) {
		jdbc.sql("UPDATE members SET status = 'INACTIVE' WHERE code = :c").param("c", code).update();
		Reply reply = api.post("/admin/activations", "{\"memberId\":\"%s\",\"packageId\":\"%s\"}".formatted(code, id), admin);
		assertThat(reply.status()).as(reply.raw().body()).isEqualTo(201);
	}

	private void give(String code, WalletType wallet, String amount) {
		long id = jdbc.sql("SELECT id FROM members WHERE code = :c").param("c", code).query(Long.class).single();
		transactions.executeWithoutResult(status -> wallets.credit(id, wallet, new BigDecimal(amount),
				new WalletLedger.Event("adjustment", "BONUS" + next(), "Test funds")));
	}

	/** 4 products: 420 DP and 200 BV. */
	private String orderBy(String buyer, int fromShopping) {
		give(buyer, WalletType.INCOME, "420");
		if (fromShopping > 0) {
			give(buyer, WalletType.SHOPPING, String.valueOf(fromShopping));
		}
		Reply reply = api.post("/payments/create-order", order(product(4), 4, "WALLET", ",\"shoppingAmount\":" + fromShopping), signIn(buyer));
		assertThat(reply.status()).as(reply.raw().body()).isEqualTo(201);
		return reply.text("id");
	}

	private void deliver(String order) {
		assertThat(put("/admin/orders/" + order + "/status", "{\"status\":\"delivered\"}").status()).isEqualTo(200);
	}

	private void income(String type, int gross) {
		jdbc.sql("""
				INSERT INTO incomes (code, member_id, type, description, income_date, gross, tds, admin_charge, net, source_key)
				SELECT 'INC' || nextval('income_code_seq'), id, :type, 'Test', now(), :gross, :gross * 0.02, :gross * 0.05,
				       :gross * 0.93, 'test:' || nextval('income_code_seq') FROM members WHERE code = :c""")
			.param("type", type).param("gross", gross).param("c", me).update();
	}

	/** Team volume of last week. */
	private void volume(String code, long left, long right) {
		jdbc.sql("""
				INSERT INTO member_period_bv (member_id, period_type, period_start, left_bv, right_bv)
				SELECT id, 'WEEK', :week, :left, :right FROM members WHERE code = :c""")
			.param("week", lastWeek).param("left", left).param("right", right).param("c", code).update();
	}

	private String period() {
		return "{\"type\":\"weekly\",\"periodStart\":\"" + lastWeek + "\"}";
	}

	private JsonNode close() {
		Reply reply = api.post("/admin/closings/run", period(), admin);
		assertThat(reply.status()).as(reply.raw().body()).isEqualTo(200);
		return reply.body();
	}

	private void clearIncomes() {
		jdbc.sql("DELETE FROM incomes").update();
	}

	private int gross(String type) {
		return jdbc.sql("SELECT COALESCE(SUM(gross), 0)::int FROM incomes WHERE type LIKE :type").param("type", type).query(Integer.class).single();
	}

	/** Member, type and gross of every income. */
	private List<String> incomes() {
		return jdbc.sql("SELECT m.code || ' ' || i.type || ' ' || i.gross::int FROM incomes i JOIN members m ON m.id = i.member_id")
			.query(String.class).list().stream().collect(Collectors.toList());
	}

}
