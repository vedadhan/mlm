package com.ayuvexa.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ContextConfiguration;

/** Starts without the "local" profile, as Cloud Run would. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = { "JWT_SECRET=a-production-like-secret-of-enough-length", "ADMIN_USERNAME=boss",
				"ADMIN_PASSWORD=long-enough-1", "CORS_ORIGINS=https://www.ayuvexa.com",
				"FILES_DIR=target/test-files", "DATA_ENCRYPTION_KEY=" + ProductionStartTest.KEY, "JOBS_TRIGGER=spring" })
@ContextConfiguration(initializers = TestDatabase.class)
class ProductionStartTest {

	static final String KEY = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=";

	@LocalServerPort
	int port;

	@Autowired
	JdbcClient jdbc;

	@Test
	void createsOnlyTheConfiguredAdministrator() {
		var api = new Api(port);
		assertThat(api.adminLogin("ADMIN", "12345").status()).isEqualTo(401);
		assertThat(api.login("AYU100245", "demo@123").status()).isEqualTo(401);
		var reply = api.adminLogin("Boss", "long-enough-1");
		assertThat(reply.status()).isEqualTo(200);
		assertThat(reply.body().at("/user/id").asString()).isEqualTo("ADMIN");
	}

	@Test
	void hasNoDemoDataAndAnUnconfirmedPlan() {
		assertThat(count("members")).isZero();
		assertThat(count("products")).isZero();
		assertThat(count("company_banks")).isZero();
		assertThat(count("plan_settings WHERE key = 'plan.confirmed' AND value = 'false'")).isEqualTo(1);
	}

	@Test
	void allowsOnlyTheConfiguredOrigin() {
		var api = new Api(port);
		var allowed = api.send("GET", "/config", null, null, "Origin", "https://www.ayuvexa.com");
		assertThat(allowed.raw().headers().firstValue("Access-Control-Allow-Origin")).contains("https://www.ayuvexa.com");
		assertThat(api.send("GET", "/config", null, null, "Origin", "https://evil.example").status()).isEqualTo(403);
	}

	@Test
	void refusesToStartWithoutAStrongSecret() {
		assertThatThrownBy(() -> start("--JWT_SECRET=short", "--DATA_ENCRYPTION_KEY=" + KEY)).rootCause().hasMessageContaining("at least 32 bytes");
		assertThatThrownBy(() -> start("--DATA_ENCRYPTION_KEY=" + KEY)).rootCause().hasMessageContaining("JWT_SECRET");
	}

	@Test
	void refusesToStartWithoutAnEncryptionKey() {
		String secret = "--JWT_SECRET=a-production-like-secret-of-enough-length";
		assertThatThrownBy(() -> start(secret, "--DATA_ENCRYPTION_KEY=c2hvcnQ=")).rootCause()
			.hasMessageContaining("32 random bytes");
		assertThatThrownBy(() -> start(secret)).rootCause().hasMessageContaining("DATA_ENCRYPTION_KEY");
	}

	@Test
	void refusesHalfAPaymentSetupAndAMissingJobTrigger() {
		String[] base = { "--JWT_SECRET=a-production-like-secret-of-enough-length", "--DATA_ENCRYPTION_KEY=" + KEY };
		assertThatThrownBy(() -> start(base[0], base[1], "--JOBS_TRIGGER=spring", "--RAZORPAY_KEY_ID=rzp_live_1"))
			.hasStackTraceContaining("RAZORPAY_WEBHOOK_SECRET together");
		assertThatThrownBy(() -> start(base[0], base[1], "--JOBS_TRIGGER=http")).hasStackTraceContaining("JOBS_OIDC_AUDIENCE");
		assertThatThrownBy(() -> start(base[0], base[1], "--JOBS_TRIGGER=")).hasStackTraceContaining("JOBS_TRIGGER");
	}

	@Test
	void withoutRazorpayKeysNothingIsSoldForFree() {
		jdbc.sql("""
				INSERT INTO members (code, name, email, mobile, position, status, joined_at)
				VALUES ('AYU900001', 'Buyer', 'buyer@example.com', '9000000001', 'LEFT', 'INACTIVE', now())""").update();
		jdbc.sql("""
				INSERT INTO users (username, member_id, display_name, email, password_hash, role, must_change_password, password_issued_at)
				SELECT 'AYU900001', m.id, 'Buyer', m.email, u.password_hash, 'ROLE_USER', FALSE, now()
				FROM members m, users u WHERE m.code = 'AYU900001' AND u.username = 'BOSS'""").update();
		var api = new Api(port);
		String token = api.login("AYU900001", "long-enough-1").text("token");
		var reply = api.post("/payments/create-order", "{\"items\":[],\"paymentMethod\":\"RAZORPAY\",\"address\":\"x\"}", token);
		assertThat(reply.status()).isEqualTo(502);
		assertThat(reply.text("message")).contains("not available yet");
		// A webhook signed with an empty secret must not be believed either
		assertThat(api.send("POST", "/payments/webhook", "{}", null, "X-Razorpay-Signature", "").status()).isEqualTo(400);
		jdbc.sql("DELETE FROM auth_sessions WHERE user_id = (SELECT id FROM users WHERE username = 'AYU900001')").update();
		jdbc.sql("DELETE FROM users WHERE username = 'AYU900001'").update();
		jdbc.sql("DELETE FROM members WHERE code = 'AYU900001'").update();
	}

	@Test
	void refusesDemoLoginsInProduction() {
		assertThatThrownBy(() -> start("--spring.profiles.active=local,prod"))
			.hasStackTraceContaining("must not run in production");
		assertThatThrownBy(() -> start("--spring.profiles.active=local", "--K_SERVICE=mlm"))
			.hasStackTraceContaining("must not run in production");
	}

	private int count(String from) {
		return jdbc.sql("SELECT count(*) FROM " + from).query(Integer.class).single();
	}

	private static void start(String... args) {
		new SpringApplicationBuilder(AyuvexaApplication.class).initializers(new TestDatabase())
			.properties("server.port=0", "FILES_DIR=target/test-files", "JOBS_TRIGGER=spring").run(args).close();
	}

}
