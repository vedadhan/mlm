package com.ayuvexa.backend;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Sends SQL where the application expects ordinary text. It must stay text: no error, no extra rows, no change. */
@ApiTest
class InjectionTest {

	private static final List<String> ATTACKS = List.of("' OR '1'='1", "' OR 1=1 --", "x'; DROP TABLE enquiries; --",
			"' UNION SELECT username, password_hash FROM users --", "'||(SELECT pg_sleep(5))||'", "\\' OR 1=1 --", "1) OR (1=1");

	@LocalServerPort
	int port;

	@Autowired
	JdbcClient jdbc;

	Api api;

	@BeforeEach
	void setUp() {
		api = new Api(port);
	}

	@Test
	void signInCannotBeBypassed() {
		for (String attack : ATTACKS) {
			String safe = attack.replace("\\", "\\\\");
			assertThat(api.login(safe, "x").status()).as(attack).isEqualTo(401);
			assertThat(api.login("AYU100245", safe).status()).as(attack).isIn(401, 429);
			assertThat(api.adminLogin("ADMIN" + safe, "x").status()).as(attack).isEqualTo(401);
		}
		jdbc.sql("UPDATE users SET failed_attempts = 0, locked_until = NULL").update();
	}

	@Test
	void publicSearchesFindNothing() {
		for (String attack : ATTACKS) {
			String text = encode(attack);
			for (String path : List.of("/products?q=", "/products?category=")) {
				var reply = api.get(path + text, null);
				assertThat(reply.status()).as(path + attack).isEqualTo(200);
				assertThat(reply.body().size()).as(path + attack).isZero();
			}
			// 400: refused before it reaches the application
			assertThat(api.get("/products/" + text, null).status()).as(attack).isIn(400, 404);
			assertThat(api.get("/members/" + text + "/lookup", null).status()).as(attack).isIn(400, 404);
		}
	}

	@Test
	void signedInRequestsFailCleanly() {
		String member = api.login("AYU100245", "demo@123").text("token");
		String admin = api.adminLogin("ADMIN", "12345").text("token");
		for (String attack : ATTACKS) {
			String text = encode(attack);
			for (String path : List.of("/team/tree/", "/members/AYU100245/orders/", "/members/AYU100245/orders?status=",
					"/members/AYU100245/direct?status=", "/members/AYU100245/downline?side=",
					"/members/AYU100245/incomes?type=", "/members/AYU100245/transfers?direction=")) {
				assertThat(api.get(path + text, member).status()).as(path + attack).isLessThan(500);
			}
			for (String path : List.of("/admin/members/", "/admin/members?q=", "/admin/members?status=", "/admin/orders?status=",
					"/admin/genealogy/", "/admin/withdrawals?status=", "/admin/tickets?kind=", "/admin/activations?delivery=")) {
				assertThat(api.get(path + text, admin).status()).as(path + attack).isLessThan(500);
			}
		}
	}

	@Test
	void anAttackInAFormIsStoredAsText() {
		String attack = "x'; DROP TABLE enquiries; --";
		String form = "{\"name\":\"%s\",\"email\":\"inject@example.com\",\"mobile\":\"9811111111\",\"message\":\"%s\"}"
			.formatted(attack, attack);
		assertThat(api.post("/enquiries", form, null).status()).isEqualTo(200);
		assertThat(jdbc.sql("SELECT name FROM enquiries WHERE email = 'inject@example.com'").query(String.class).single())
			.isEqualTo(attack);
		api.post("/enquiries", form, null);
		api.post("/enquiries", form, null);
		// The daily limit per sender
		assertThat(api.post("/enquiries", form, null).status()).isEqualTo(429);
		jdbc.sql("DELETE FROM enquiries WHERE email = 'inject@example.com'").update();
	}

	private static String encode(String text) {
		return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
	}

}
