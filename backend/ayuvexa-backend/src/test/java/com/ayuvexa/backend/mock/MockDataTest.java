package com.ayuvexa.backend.mock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import com.ayuvexa.backend.Api;
import com.ayuvexa.backend.Api.Reply;
import com.ayuvexa.backend.ApiTest;
import com.ayuvexa.backend.AyuvexaApplication;
import com.ayuvexa.backend.TestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ApiTest
@TestPropertySource(properties = { "app.mock-data=true", "test.database=mock" })
class MockDataTest {

	private static final String ME = "AYU100245";
	/** Signing in, the payment gateway, timers and the error page are never mocked. */
	private static final Set<String> REAL = Set.of("/auth/", "/health", "/hello", "/internal/", "/payments/webhook", "/error");

	@LocalServerPort
	int port;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	RequestMappingHandlerMapping requestMappingHandlerMapping;

	Api api;
	String token;
	String admin;

	@BeforeEach
	void signIn() {
		api = new Api(port);
		token = api.login(ME, "demo@123").text("token");
		admin = api.adminLogin("ADMIN", "12345").text("token");
	}

	@Test
	void everyEndpointIsMockedOrDeliberatelyReal() {
		var mocked = new MockData(JsonMapper.shared()).routes().keySet();
		Set<String> expected = endpoints().keySet().stream()
			.filter(endpoint -> REAL.stream().noneMatch(real -> endpoint.substring(endpoint.indexOf(' ') + 1).startsWith(real)))
			.collect(Collectors.toSet());
		assertThat(mocked).containsExactlyInAnyOrderElementsOf(expected);
	}

	/** Compares every sample with the record the real endpoint returns, so the two cannot drift apart. */
	@Test
	void samplesHaveTheShapeOfTheRealReplies() {
		var problems = new TreeSet<String>();
		endpoints().forEach((endpoint, method) -> {
			if (!new MockData(JsonMapper.shared()).routes().containsKey(endpoint)) {
				return;
			}
			Reply reply = call(endpoint);
			if (reply.status() >= 300 || reply.raw().headers().firstValue(MockInterceptor.HEADER).isEmpty()) {
				problems.add(endpoint + ": " + reply.status() + " " + reply.raw().body());
			}
			else if (!endpoint.matches("GET .*/(image|file|photo|receipt)")) {
				Shapes.compare(endpoint, reply.body(), Shapes.replyOf(method, endpoint), problems);
			}
		});
		assertThat(problems).isEmpty();
	}

	@Test
	void nothingIsSaved() {
		Map<String, Long> before = rowCounts();
		endpoints().keySet().stream()
			.filter(endpoint -> !endpoint.startsWith("GET") && REAL.stream().noneMatch(endpoint::contains))
			.forEach(this::call);
		assertThat(rowCounts()).isEqualTo(before);
	}

	@Test
	void theAccessRulesStillApply() {
		assertThat(api.get("/admin/members", null).status()).isEqualTo(401);
		assertThat(api.get("/admin/members", token).status()).isEqualTo(403);
		assertThat(api.get("/members/AYU100246/wallet", token).status()).isEqualTo(403);
		assertThat(api.get("/members/" + ME + "/wallet", admin).status()).isEqualTo(403);
		assertThat(api.get("/products", null).status()).isEqualTo(200);
		assertThat(api.get("/health", null).raw().headers().firstValue(MockInterceptor.HEADER)).isEmpty();
	}

	@Test
	void listsAreFilteredAndPaged() {
		assertThat(ids("/admin/incomes?type=direct-referral")).hasSize(1);
		assertThat(all("/admin/orders?status=shipped", "status")).containsOnly("shipped");
		assertThat(all("/admin/orders?memberId=ayu100245", "memberId")).containsOnly(ME);
		assertThat(all("/admin/kyc?status=pending", "kycStatus")).containsOnly("pending");
		assertThat(all("/admin/members?q=mehta", "name")).contains("Arjun Mehta").allMatch(name -> !name.equals("Jyoti Maurya"));
		assertThat(ids("/admin/members?blocked=true")).hasSize(1);
		assertThat(all("/admin/activations?from=2026-12-15&to=2026-12-15", "activatedAt")).isNotEmpty().allMatch(day -> day.startsWith("2026-12-15"));
		assertThat(all("/members/" + ME + "/downline?side=left", "leg")).containsOnly("left");
		assertThat(ids("/members/" + ME + "/transfers?direction=all")).hasSize(3);
		assertThat(ids("/members/" + ME + "/transfers")).hasSize(2);
		assertThat(all("/products?bestSeller=true", "bestSeller")).containsOnly("true");
		assertThat(ids("/admin/payouts/upcoming")).isNotEmpty();
		assertThat(api.get("/admin/activations?from=yesterday", admin).status()).isEqualTo(422);

		Reply page = api.get("/admin/members?page=1&size=10", admin);
		assertThat(page.body()).hasSize(10);
		assertThat(page.raw().headers().firstValue("X-Total-Count")).contains("82");
		assertThat(page.body().get(0)).isEqualTo(api.get("/admin/members", admin).body().get(10));
		assertThat(api.get("/admin/members?size=0", admin).status()).isEqualTo(422);
	}

	@Test
	void oneRecordIsLookedUp() {
		assertThat(api.get("/admin/members/AYU100246", admin).text("name")).isEqualTo("Jyoti Maurya");
		assertThat(api.get("/members/AYU100246/lookup", null).text("name")).isEqualTo("Jyoti Maurya");
		assertThat(api.get("/admin/members/AYU999999", admin).status()).isEqualTo(404);
		JsonNode tree = api.get("/team/tree/AYU100245?depth=1", token).body();
		assertThat(tree.at("/left/id").asString()).isEqualTo("AYU100246");
		assertThat(tree.at("/left/left").isNull()).isTrue();
		assertThat(tree.at("/left/hasMoreLeft").asBoolean()).isTrue();
		assertThat(api.get("/admin/genealogy/AYU100246?depth=0", admin).text("id")).isEqualTo("AYU100246");
		JsonNode levels = api.get("/members/" + ME + "/levels", token).body();
		assertThat(levels.valueStream().mapToInt(level -> level.path("total").asInt()).sum())
			.isEqualTo(ids("/members/" + ME + "/downline").size());
	}

	@Test
	void theReplyToAChangeRepeatsWhatWasSentButIsNotRemembered() {
		String member = "/admin/members/" + ME;
		Reply changed = api.send("PATCH", member, "{\"city\":\"Kanpur\",\"altPhone\":\"\",\"nominee\":{\"name\":\"Asha\"},\"hacked\":1}", admin);
		assertThat(changed.text("city")).isEqualTo("Kanpur");
		assertThat(changed.body().at("/nominee/name").asString()).isEqualTo("Asha");
		assertThat(changed.body().at("/nominee/relation").asString()).isEqualTo("Spouse");
		assertThat(changed.body().has("hacked")).isFalse();
		assertThat(api.get(member, admin).text("city")).isEqualTo("Lucknow");

		Reply reviewed = api.send("PUT", "/admin/kyc/" + ME, "{\"status\":\"rejected\"}", admin);
		assertThat(reviewed.text("kycStatus")).isEqualTo("rejected");
		assertThat(reviewed.text("status")).as("of the member").isEqualTo("active");
		assertThat(api.send("PUT", member + "/restrictions", "{\"login\":false,\"payout\":true}", admin).body().at("/restrictions/payout").asBoolean()).isTrue();
		assertThat(api.post("/admin/products/p101/toggle", null, admin).body().path("isActive").asBoolean()).isFalse();
		assertThat(api.send("PUT", "/admin/products/p102", "{\"mrp\":\"700.50\"}", admin).body().path("mrp").asDouble()).isEqualTo(700.5);
		assertThat(api.post("/admin/masters/states/ST102/toggle", null, admin).body().path("active").asBoolean()).isFalse();
		Reply created = api.post("/members/" + ME + "/tickets", "{\"kind\":\"suggestion\",\"subject\":\"Hi\",\"message\":\"More oils\"}", token);
		assertThat(created.status()).isEqualTo(201);
		assertThat(created.text("message")).isEqualTo("More oils");
	}

	@Test
	void aWalletOrderNeedsNoOnlinePayment() {
		Reply wallet = api.post("/payments/create-order", "{\"paymentMethod\":\"WALLET\"}", token);
		assertThat(wallet.text("status")).isEqualTo("processing");
		assertThat(wallet.body().path("razorpayOrderId").isNull()).isTrue();
		Reply online = api.post("/payments/create-order", "{\"paymentMethod\":\"RAZORPAY\"}", token);
		assertThat(online.text("status")).isEqualTo("pending");
		assertThat(api.post("/payments/verify", online.body().path("mockPayment").toString(), token).text("orderStatus")).isEqualTo("CONFIRMED");
	}

	@Test
	void mockDataCannotBeSwitchedOnInProduction() {
		assertThatThrownBy(() -> new SpringApplicationBuilder(AyuvexaApplication.class).initializers(new TestDatabase())
			.properties("server.port=0", "FILES_DIR=target/test-files", "JOBS_TRIGGER=spring", "app.mock-data=true",
					"JWT_SECRET=a-production-like-secret-of-enough-length", "DATA_ENCRYPTION_KEY=AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=")
			.run().close()).hasStackTraceContaining("only with the \"local\" profile");
	}

	// ---------- helpers ----------

	private Map<String, HandlerMethod> endpoints() {
		var found = new TreeMap<String, HandlerMethod>();
		requestMappingHandlerMapping.getHandlerMethods().forEach((mapping, method) -> mapping.getPatternValues()
			.forEach(path -> mapping.getMethodsCondition().getMethods().forEach(verb -> found.put(verb + " " + path, method))));
		return found;
	}

	private Reply call(String endpoint) {
		String verb = endpoint.substring(0, endpoint.indexOf(' '));
		String pattern = endpoint.substring(verb.length() + 1);
		String path = pattern.replace("{memberId}", ME).replace("{rootId}", ME).replace("{productId}", "p101").replace("{documentId}", "pan")
			.replace("{orderId}", "ORD7102").replace("{requestId}", "FR2204").replace("{batchId}", "41").replace("{level}", "1")
			.replace("{kind}", "banks").replace("{id}", sampleId(pattern));
		return api.send(verb, path, verb.equals("GET") || verb.equals("DELETE") ? null : "{}", pattern.startsWith("/admin") ? admin : token);
	}

	private static String sampleId(String pattern) {
		return List.of("masters:BNK1", "join-requests:JR5001", "withdrawals:WDR3306", "fund-requests:FR2204", "activations:ACT9060",
				"rewards:RWD615", "tickets:TKT1077", "enquiries:ENQ3001", "packages:starter", "categories:home-care").stream()
			.filter(sample -> pattern.contains("/" + sample.substring(0, sample.indexOf(':')))).findFirst().map(sample -> sample.substring(sample.indexOf(':') + 1)).orElse("");
	}

	private List<String> all(String path, String field) {
		return api.get(path, path.startsWith("/admin") ? admin : token).body().valueStream().map(row -> row.path(field).asString()).toList();
	}

	private List<String> ids(String path) {
		return all(path, "id");
	}

	private Map<String, Long> rowCounts() {
		return jdbc.sql("SELECT tablename FROM pg_tables WHERE schemaname = 'public'").query(String.class).list().stream()
			.collect(Collectors.toMap(table -> table, table -> jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single()));
	}

}
