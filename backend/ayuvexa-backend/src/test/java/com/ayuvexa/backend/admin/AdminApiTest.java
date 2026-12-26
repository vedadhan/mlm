package com.ayuvexa.backend.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import com.ayuvexa.backend.Api.Reply;
import com.ayuvexa.backend.ApiTest;
import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.order.ShopTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

/** Totals cover the whole company and settings affect everyone, so this class has a database of its own. */
@TestPropertySource(properties = "test.database=admin")
@ApiTest
class AdminApiTest extends ShopTestBase {

	// ---------- dashboard ----------

	@Test
	void theDashboardAddsUpTheCompany() {
		JsonNode before = dashboard();
		LocalDate today = LocalDate.now(BusinessTime.ZONE);
		String year = String.valueOf(today.getYear());
		String product = product(20);
		fund("2000");
		String kept = buy(product, 2, "WALLET").text("id"); // 210 DP, 100 BV
		String cancelled = buy(product, 1, "WALLET").text("id");
		assertThat(api.post("/members/" + me + "/orders/" + cancelled + "/cancel", "{}", token).status()).isEqualTo(200);
		buy(product, 1, "RAZORPAY"); // never paid
		String below = member(me);
		assertThat(api.post("/admin/activations", "{\"memberId\":\"%s\",\"packageId\":\"starter\"}".formatted(below), admin).status()).isEqualTo(201);
		withdrawal("PENDING", 700, "now()");
		withdrawal("APPROVED", 1000, "now()");
		withdrawal("APPROVED", 600, "now() - interval '2 days'");
		withdrawal("REJECTED", 500, "now()");
		assertThat(api.post("/admin/incomes/bonanza", "{\"memberIds\":[\"%s\"],\"gross\":1000,\"description\":\"x\"}".formatted(me), admin).status()).isEqualTo(201);

		JsonNode after = dashboard();
		assertGrowth(before, after, "/cards/income/total", 2710);
		assertGrowth(before, after, "/cards/income/today", 2710);
		assertGrowth(before, after, "/cards/spend/total", 1520); // net of 5% charges
		assertGrowth(before, after, "/cards/spend/today", 950);
		assertGrowth(before, after, "/cards/withdrawalToday", 950);
		assertGrowth(before, after, "/cards/registrationsToday", 1);
		assertGrowth(before, after, "/cards/paidToday", 2);
		assertGrowth(before, after, "/cards/activeMembers", 2);
		assertGrowth(before, after, "/cards/inactiveMembers", -1);
		assertGrowth(before, after, "/cards/requestedWithdrawal", 2300);
		assertGrowth(before, after, "/cards/paidWithdrawal", 1600);
		assertGrowth(before, after, "/cards/unpaidWithdrawal", 700);
		assertGrowth(before, after, "/cards/unrequestedWithdrawal", 1790);
		assertGrowth(before, after, "/cards/deductions/today", 72); // 20 + 50, and 1 + 1 on the direct referral
		assertGrowth(before, after, "/turnover/month/5/value", 2710);
		assertGrowth(before, after, "/turnover/week/7/value", 2710);
		assertGrowth(before, after, "/orders/current", 1);
		assertGrowth(before, after, "/yearly/" + year + "/orders", 1);
		assertGrowth(before, after, "/yearly/" + year + "/sales", 210);
		assertGrowth(before, after, "/yearly/" + year + "/bv", 100);
		assertGrowth(before, after, "/yearly/" + year + "/activationAmount", 2500);
		assertGrowth(before, after, "/yearly/" + year + "/incomes", 953);
		assertGrowth(before, after, "/pending/orders", 1);
		assertGrowth(before, after, "/pending/deliveries", 1);
		assertGrowth(before, after, "/pending/withdrawals", 1);

		assertThat(after.at("/turnover/month")).hasSize(6);
		assertThat(after.at("/turnover/week")).hasSize(8);
		assertThat(after.at("/orders/series")).hasSize(6);
		assertThat(after.get("yearly").propertyNames()).containsExactlyInAnyOrder(year, String.valueOf(today.getYear() - 1), String.valueOf(today.getYear() - 2));
		assertThat(after.at("/recentMembers/0/id").asString()).isEqualTo(below);
		assertThat(after.get("recentMembers").size()).isBetween(1, 6);
		assertThat(kept).isNotBlank();
		jdbc.sql("DELETE FROM withdrawals WHERE code LIKE 'WDA%'").update();

		jdbc.sql("UPDATE members SET block_login = TRUE WHERE code = :c").param("c", below).update();
		assertGrowth(after, dashboard(), "/cards/blockedMembers", 1);
		assertThat(api.get("/admin/dashboard", token).status()).isEqualTo(403);
	}

	@Test
	void smallStatesAreFoldedIntoOther() {
		for (String state : List.of("Goa", "Goa", "Assam", "Assam", "Bihar", "Bihar", "Kerala", "Punjab")) {
			jdbc.sql("UPDATE members SET state = :state WHERE code = :c").param("state", state).param("c", member(me)).update();
		}
		JsonNode regions = dashboard().get("regions");
		assertThat(regions).hasSize(5);
		assertThat(regions.get(4).get("label").asString()).isEqualTo("Other");
		assertThat(regions.valueStream().mapToInt(row -> row.get("value").asInt()).sum())
			.isEqualTo(jdbc.sql("SELECT count(*) FROM members").query(Integer.class).single());
	}

	// ---------- support ----------

	@Test
	void ticketsAreAnsweredOnce() {
		Reply created = api.post("/members/" + me + "/tickets",
				"{\"kind\":\"complaint\",\"subject\":\" Late \",\"message\":\"Where is my order?\"}", token);
		assertThat(created.status()).as(created.raw().body()).isEqualTo(201);
		assertThat(created.text("subject")).isEqualTo("Late");
		assertThat(created.text("status")).isEqualTo("open");
		assertThat(created.body().get("reply").isNull()).isTrue();
		String id = created.text("id");
		assertThat(api.get("/admin/tickets?kind=complaint&status=open", admin).body().valueStream().map(row -> row.get("id").asString())).contains(id);
		assertThat(api.get("/admin/tickets?kind=suggestion", admin).body().valueStream().map(row -> row.get("id").asString())).doesNotContain(id);

		assertThat(api.post("/admin/tickets/" + id + "/reply", "{\"reply\":\" \"}", admin).status()).isEqualTo(422);
		assertThat(api.post("/admin/tickets/" + id + "/reply", "{\"reply\":\"Sent today\"}", token).status()).isEqualTo(403);
		Reply resolved = api.post("/admin/tickets/" + id + "/reply", "{\"reply\":\"Sent today\"}", admin);
		assertThat(resolved.text("status")).isEqualTo("resolved");
		assertThat(resolved.text("mobile")).hasSize(10);
		assertThat(resolved.text("email")).contains("@");
		assertThat(mine("/tickets").body().get(0).get("reply").asString()).isEqualTo("Sent today");
		assertThat(mine("/tickets").body().get(0).has("mobile")).isFalse();
		assertThat(api.post("/admin/tickets/TKT1/reply", "{\"reply\":\"x\"}", admin).status()).isEqualTo(404);

		for (String wrong : List.of("{\"kind\":\"praise\",\"subject\":\"a\",\"message\":\"b\"}", "{\"kind\":\"complaint\",\"subject\":\"\",\"message\":\"b\"}",
				"{\"kind\":\"complaint\",\"subject\":\"a\"}", "{\"kind\":\"complaint\",\"subject\":\"a\",\"message\":\"" + "x".repeat(4001) + "\"}")) {
			assertThat(api.post("/members/" + me + "/tickets", wrong, token).status()).isEqualTo(422);
		}
		String other = signIn(member(me));
		assertThat(api.get("/members/" + me + "/tickets", other).status()).isEqualTo(403);
	}

	@Test
	void anyoneCanSendAnEnquiry() {
		String form = "{\"name\":\"Divya\",\"email\":\"%s\",\"mobile\":\"%s\",\"subject\":\"\",\"message\":\"%s\"}";
		Reply sent = api.post("/enquiries", form.formatted("DIVYA@example.com", "9827392949", "Joining details please"), null);
		assertThat(sent.status()).isEqualTo(200);
		assertThat(sent.text("message")).startsWith("Thank you!");
		assertThat(api.post("/enquiries", form.formatted("divya", "9827392949", "x"), null).status()).isEqualTo(422);
		assertThat(api.post("/enquiries", form.formatted("d@example.com", "12345", "x"), null).status()).isEqualTo(422);
		assertThat(api.post("/enquiries", form.formatted("d@example.com", "9827392949", ""), null).status()).isEqualTo(422);
		assertThat(api.post("/enquiries", "{}", null).status()).isEqualTo(422);
		assertThat(api.get("/enquiries", null).status()).isEqualTo(401);

		JsonNode row = api.get("/admin/enquiries", admin).body().get(0);
		assertThat(row.get("email").asString()).isEqualTo("divya@example.com");
		assertThat(row.get("subject").asString()).isEqualTo("General enquiry");
		Reply done = api.post("/admin/enquiries/" + row.get("id").asString() + "/reply", "{\"reply\":\"\"}", admin);
		assertThat(done.text("status")).isEqualTo("resolved");
		assertThat(done.body().get("reply").isNull()).isTrue();
		assertThat(api.post("/admin/enquiries/ENQ1/reply", "{}", admin).status()).isEqualTo(404);
		assertThat(api.get("/admin/enquiries", token).status()).isEqualTo(403);
	}

	// ---------- masters ----------

	@Test
	void placesAreUniqueWithinTheirParent() {
		Reply nepal = master("countries", "{\"name\":\" Nepal \",\"code\":\"+977\"}");
		assertThat(nepal.status()).as(nepal.raw().body()).isEqualTo(201);
		assertThat(nepal.text("name")).isEqualTo("Nepal");
		assertThat(nepal.text("code")).isEqualTo("+977");
		String country = nepal.text("id");
		assertThat(master("countries", "{\"name\":\"NEPAL\"}").text("message")).isEqualTo("NEPAL already exists");
		assertThat(master("countries", "{\"name\":\"Bhutan\",\"code\":\"975\"}").status()).isEqualTo(422);
		assertThat(master("states", "{\"name\":\"Bagmati\"}").text("message")).isEqualTo("Select a country");
		String state = master("states", "{\"name\":\"Bagmati\",\"countryId\":\"%s\"}".formatted(country)).text("id");
		String city = "{\"name\":\"Lucknow\",\"stateId\":\"%s\"}";
		assertThat(master("cities", city.formatted("ST130")).text("message")).isEqualTo("Lucknow already exists");
		Reply sameName = master("cities", city.formatted(state));
		assertThat(sameName.status()).as("another state").isEqualTo(201);
		String path = "/admin/masters/cities/" + sameName.text("id");
		assertThat(api.send("PUT", path, "{\"name\":\"Kathmandu\",\"stateId\":\"%s\"}".formatted(state), admin).text("name")).isEqualTo("Kathmandu");
		assertThat(api.send("PUT", path, "{\"name\":\"kathmandu\",\"stateId\":\"%s\"}".formatted(state), admin).status()).as("itself").isEqualTo(200);
		assertThat(api.post(path + "/toggle", null, admin).body().get("active").asBoolean()).isFalse();
		assertThat(api.post(path + "/toggle", null, admin).body().get("active").asBoolean()).isTrue();
		assertThat(api.send("PUT", "/admin/masters/cities/CT1", city.formatted(state), admin).status()).isEqualTo(404);
		assertThat(master("planets", "{\"name\":\"Mars\"}").status()).isEqualTo(404);
		assertThat(master("cities", "{\"stateId\":\"ST130\"}").text("message")).isEqualTo("Name is required");
		JsonNode all = api.get("/admin/masters", admin).body();
		assertThat(all.propertyNames()).containsExactlyInAnyOrder("countries", "states", "cities", "banks");
		assertThat(all.get("countries")).hasSize(2);
		assertThat(api.get("/admin/masters", token).status()).isEqualTo(403);
	}

	@Test
	void visitorsSeeActivePlacesOnly() {
		JsonNode places = api.get("/masters/locations", null).body();
		assertThat(places.propertyNames()).containsExactlyInAnyOrder("countries", "states", "cities");
		assertThat(names(places, "cities")).contains("Lucknow", "Patna");
		api.post("/admin/masters/states/ST130/toggle", null, admin);
		places = api.get("/masters/locations", null).body();
		assertThat(names(places, "states")).doesNotContain("Uttar Pradesh").contains("Bihar");
		assertThat(names(places, "cities")).as("nor its cities").doesNotContain("Lucknow").contains("Patna");
		api.post("/admin/masters/states/ST130/toggle", null, admin);
	}

	@Test
	void membersPayIntoActiveAccountsOnly() {
		String form = "{\"bankName\":\"Axis Bank\",\"accountName\":\"Ayuvexa\",\"accountNumber\":\"%s\",\"ifsc\":\"%s\"}";
		assertThat(master("banks", form.formatted("1234", "UTIB0000123")).text("message")).isEqualTo("Enter a valid account number");
		assertThat(master("banks", form.formatted("912345678901", "UTIB123")).text("message")).isEqualTo("Enter a valid IFSC code");
		assertThat(master("banks", "{}").text("message")).isEqualTo("Bank name is required");
		Reply bank = master("banks", form.formatted("912345678901", "utib0000123"));
		assertThat(bank.text("ifsc")).isEqualTo("UTIB0000123");
		String id = bank.text("id");
		assertThat(shown()).contains(id);
		api.post("/admin/masters/banks/" + id + "/toggle", null, admin);
		assertThat(shown()).doesNotContain(id);
		Reply edited = api.send("PUT", "/admin/masters/banks/" + id, form.formatted("912345675555", "UTIB0000123"), admin);
		assertThat(edited.body().get("active").asBoolean()).as("editing does not switch it on").isFalse();

		JsonNode log = api.get("/admin/audit-log?entity=banks&user=admin", admin).body();
		assertThat(log.get(0).get("action").asString()).isEqualTo("master.update");
		assertThat(log.get(0).at("/before/accountNumber").asString()).isEqualTo("****8901");
		assertThat(log.get(0).at("/after/accountNumber").asString()).isEqualTo("****5555");
		assertThat(log.toString()).doesNotContain("912345678901").doesNotContain("912345675555");
	}

	// ---------- settings ----------

	@Test
	void settingsAreCheckedAndRecorded() {
		JsonNode all = api.get("/admin/settings", admin).body();
		assertThat(all).hasSize(35);
		assertThat(all.get("plan.confirmed").isBoolean()).isTrue();
		assertThat(all.get("matching.percent").isNumber()).isTrue();
		assertThat(all.get("matching.daily_cap").isNull()).isTrue();

		Reply changed = settings("{\"matching.percent\":10,\"matching.weekly_cap\":null,\"direct.percent\":2.5,\"withdrawal.min\":100.0,\"withdrawal.kyc_policy\":\"ANY\"}");
		assertThat(changed.status()).as(changed.raw().body()).isEqualTo(200);
		assertThat(changed.body()).hasSize(35);
		assertThat(changed.body().get("matching.percent").asInt()).isEqualTo(10);
		JsonNode config = api.get("/config", null).body();
		assertThat(config.get("matchingIncomePerBv").asDouble()).isEqualTo(0.1);
		assertThat(config.get("directReferralPercent").asDouble()).isEqualTo(2.5);
		assertThat(config.get("matchingWeeklyCap").isNull()).isTrue();
		JsonNode log = api.get("/admin/audit-log?entity=settings", admin).body().get(0);
		assertThat(log.get("user").asString()).isEqualTo("ADMIN");
		assertThat(log.get("after").propertyNames()).as("only what changed")
			.containsExactlyInAnyOrder("matching.percent", "matching.weekly_cap", "direct.percent", "withdrawal.kyc_policy");
		assertThat(log.at("/before/matching.weekly_cap").asInt()).isEqualTo(5000);

		for (String wrong : List.of("{}", "{\"matching.speed\":1}", "{\"matching.percent\":101}", "{\"matching.percent\":-1}",
				"{\"matching.percent\":\"10\"}", "{\"matching.percent\":null}", "{\"matching.percent\":1.005}", "{\"income.tds_rate\":2}",
				"{\"matching.frequency\":\"weekly\"}", "{\"plan.confirmed\":\"yes\"}", "{\"order.payment_timeout_minutes\":7.5}",
				"{\"direct.percent\":4,\"matching.percent\":1e9}")) {
			assertThat(settings(wrong).status()).as(wrong).isEqualTo(422);
		}
		assertThat(settings("{\"matching.percent\":101}").text("message")).startsWith("matching.percent: must be a number from 0 to 100");
		assertThat(api.get("/admin/settings", admin).body().get("direct.percent").asDouble()).as("all or none").isEqualTo(2.5);
		assertThat(api.send("PUT", "/admin/settings", "{\"matching.percent\":100}", token).status()).isEqualTo(403);
		settings("{\"matching.percent\":100,\"matching.weekly_cap\":5000,\"direct.percent\":5,\"withdrawal.kyc_policy\":\"ALL\"}");
	}

	@Test
	void confirmingThePlanIsDatedOnlyWhenItChanges() {
		jdbc.sql("UPDATE setting_history SET starts_on = starts_on - 30 WHERE key = 'plan.confirmed'").update();
		settings("{\"plan.confirmed\":true}");
		assertThat(jdbc.sql("SELECT count(*) FROM setting_history WHERE key = 'plan.confirmed'").query(Integer.class).single())
			.as("sending it again must not move the start").isEqualTo(1);
		settings("{\"plan.confirmed\":false}");
		settings("{\"plan.confirmed\":true}");
		assertThat(jdbc.sql("SELECT max(starts_on) FROM setting_history WHERE key = 'plan.confirmed'").query(LocalDate.class).single())
			.isEqualTo(LocalDate.now(BusinessTime.ZONE));
		settings("{\"matching.frequency\":\"DAILY\"}");
		assertThat(jdbc.sql("SELECT value FROM setting_history WHERE key = 'matching.frequency' ORDER BY starts_on DESC LIMIT 1")
			.query(String.class).single()).isEqualTo("DAILY");
		settings("{\"matching.frequency\":\"WEEKLY\"}");
	}

	// ---------- audit log ----------

	@Test
	void theAuditLogCanBeFilteredAndPaged() {
		IntStream.range(0, 3).forEach(i -> api.post("/admin/masters/cities/CT101/toggle", null, admin));
		api.post("/admin/masters/cities/CT101/toggle", null, admin);
		LocalDate today = LocalDate.now(BusinessTime.ZONE);
		String path = "/admin/audit-log?entity=cities";
		assertThat(api.get(path + "&from=" + today + "&to=" + today, admin).body().size()).isGreaterThanOrEqualTo(4);
		assertThat(api.get(path + "&to=" + today.minusDays(1), admin).body()).isEmpty();
		assertThat(api.get(path + "&user=nobody", admin).body()).isEmpty();
		assertThat(api.get(path + "&size=2", admin).body()).hasSize(2);
		JsonNode newest = api.get(path, admin).body();
		assertThat(newest.get(0).get("id").asLong()).isGreaterThan(newest.get(1).get("id").asLong());
		assertThat(newest.get(0).get("entityId").asString()).isEqualTo("CT101");
		assertThat(newest.get(0).at("/before/active").asBoolean()).isFalse();
		assertThat(api.get("/admin/audit-log", token).status()).isEqualTo(403);
	}

	// ---------- helpers ----------

	private JsonNode dashboard() {
		Reply reply = api.get("/admin/dashboard", admin);
		assertThat(reply.status()).as(reply.raw().body()).isEqualTo(200);
		return reply.body();
	}

	private static void assertGrowth(JsonNode before, JsonNode after, String path, int expected) {
		assertThat(after.at(path).asDecimal().subtract(before.at(path).asDecimal())).as(path).isEqualByComparingTo(String.valueOf(expected));
	}

	private void withdrawal(String status, int amount, String when) {
		jdbc.sql("""
				INSERT INTO withdrawals (code, member_id, amount, charges, net, bank_snapshot, status, requested_at, processed_at)
				SELECT 'WDA' || :n, id, :amount, :amount * 0.05, :amount * 0.95, '{}', :status, now(),
				       CASE WHEN :status <> 'PENDING' THEN """ + " " + when + " END FROM members WHERE code = :c")
			.param("n", next()).param("amount", amount).param("status", status).param("c", me).update();
	}

	private Reply master(String kind, String body) {
		return api.post("/admin/masters/" + kind, body, admin);
	}

	private Reply settings(String body) {
		return api.send("PUT", "/admin/settings", body, admin);
	}

	private static List<String> names(JsonNode places, String kind) {
		return places.get(kind).valueStream().map(row -> row.get("name").asString()).toList();
	}

	private List<String> shown() {
		return api.get("/company-banks", token).body().valueStream().map(row -> row.get("id").asString()).toList();
	}

}
