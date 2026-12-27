package com.ayuvexa.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.IntStream;

import com.ayuvexa.backend.Api;
import com.ayuvexa.backend.ApiTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;

@ApiTest
class AuthApiTest {

	private static final String MEMBER = "AYU100245";
	private static final String PASSWORD = "demo@123";

	@LocalServerPort
	int port;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	PasswordEncoder passwords;

	Api api;
	String originalHash;

	@BeforeEach
	void setUp() {
		api = new Api(port);
		originalHash = jdbc.sql("SELECT password_hash FROM users WHERE username = :u").param("u", MEMBER)
			.query(String.class).single();
	}

	@AfterEach
	void restore() {
		jdbc.sql("""
				UPDATE users SET password_hash = :hash, must_change_password = FALSE, failed_attempts = 0, locked_until = NULL
				WHERE username = :u""").param("hash", originalHash).param("u", MEMBER).update();
		jdbc.sql("UPDATE members SET block_login = FALSE, block_payout = FALSE, block_withdrawal = FALSE").update();
		jdbc.sql("DELETE FROM support_tickets").update();
		jdbc.sql("DELETE FROM auth_sessions").update();
	}

	@Test
	void memberSessionHasTheShapeTheFrontendReads() {
		var reply = api.login("  ayu100245 ", PASSWORD);
		assertThat(reply.status()).isEqualTo(200);
		assertThat(reply.body().propertyNames())
			.containsExactlyInAnyOrder("role", "token", "user", "restrictions", "mustChangePassword");
		assertThat(reply.text("role")).isEqualTo("member");
		assertThat(reply.body().get("user").toString()).isEqualTo(
				"{\"id\":\"AYU100245\",\"name\":\"Arjun Mehta\",\"email\":\"arjun.mehta@example.com\"}");
		assertThat(reply.body().get("restrictions").toString())
			.isEqualTo("{\"login\":false,\"payout\":false,\"withdrawal\":false}");
	}

	@Test
	void memberCanUseTheirEmail() {
		assertThat(api.login("Arjun.Mehta@Example.com", PASSWORD).status()).isEqualTo(200);
	}

	@Test
	void adminSessionHasNoMemberFields() {
		var reply = api.adminLogin("admin", "12345");
		assertThat(reply.status()).isEqualTo(200);
		assertThat(reply.body().propertyNames()).containsExactlyInAnyOrder("role", "token", "user");
		assertThat(reply.text("role")).isEqualTo("admin");
	}

	@Test
	void theTwoSignInPagesDoNotAcceptEachOthersLogins() {
		assertThat(api.login("ADMIN", "12345").status()).isEqualTo(401);
		assertThat(api.adminLogin(MEMBER, PASSWORD).status()).isEqualTo(401);
	}

	@Test
	void wrongPasswordAndUnknownIdLookTheSame() {
		var wrong = api.login(MEMBER, "nope");
		var unknown = api.login("AYU999999", "nope");
		assertThat(wrong.status()).isEqualTo(401);
		assertThat(wrong.text("message")).isEqualTo("Invalid Member ID or password");
		assertThat(unknown.raw().body()).isEqualTo(wrong.raw().body());
	}

	@Test
	void missingFieldsAreReportedPerField() {
		var reply = api.post("/auth/login", "{\"userId\":\"\"}", null);
		assertThat(reply.status()).isEqualTo(422);
		assertThat(reply.text("message")).isEqualTo("Enter your Member ID or email. Enter your password");
		assertThat(reply.body().at("/errors/password").asString()).isEqualTo("Enter your password");
	}

	@Test
	void malformedJsonIsABadRequest() {
		var reply = api.post("/auth/login", "{oops", null);
		assertThat(reply.status()).isEqualTo(400);
		assertThat(reply.text("message")).isEqualTo("The request could not be read");
	}

	@Test
	void sessionReturnsAWorkingFreshToken() {
		String token = token();
		var reply = api.get("/auth/session", token);
		assertThat(reply.status()).isEqualTo(200);
		assertThat(api.get("/auth/session", reply.text("token")).status()).isEqualTo(200);
	}

	@Test
	void sessionNeedsAGenuineToken() {
		assertThat(api.get("/auth/session", null).status()).isEqualTo(401);
		assertThat(api.get("/auth/session", "garbage").text("message"))
			.isEqualTo("Your session has expired. Please sign in again.");
		String token = token();
		String[] parts = token.split("\\.");
		String forgedAdmin = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
				new String(java.util.Base64.getUrlDecoder().decode(parts[1])).replace("ROLE_USER", "ROLE_ADMIN").getBytes());
		assertThat(api.get("/auth/session", parts[0] + "." + forgedAdmin + "." + parts[2]).status()).isEqualTo(401);
		String unsigned = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\"}".getBytes());
		assertThat(api.get("/auth/session", unsigned + "." + parts[1] + ".").status()).isEqualTo(401);
	}

	@Test
	void anOldTokenDoesNotBreakSignIn() {
		String token = token();
		api.post("/auth/logout", null, token);
		var reply = api.post("/auth/login", "{\"userId\":\"AYU100245\",\"password\":\"demo@123\"}", token);
		assertThat(reply.status()).isEqualTo(200);
	}

	@Test
	void logoutEndsTheSession() {
		String token = token();
		assertThat(api.post("/auth/logout", null, token).status()).isEqualTo(204);
		assertThat(api.get("/auth/session", token).status()).isEqualTo(401);
	}

	@Test
	void sessionEndsAtTheAbsoluteLimit() {
		String token = token();
		jdbc.sql("UPDATE auth_sessions SET expires_at = now() - interval '1 second'").update();
		assertThat(api.get("/auth/session", token).status()).isEqualTo(401);
	}

	@Test
	void blockingALoginTakesEffectOnTheNextRequest() {
		String token = token();
		jdbc.sql("UPDATE members SET block_login = TRUE WHERE code = :c").param("c", MEMBER).update();
		var open = api.get("/auth/session", token);
		assertThat(open.status()).isEqualTo(401);
		assertThat(open.text("message")).startsWith("Your login has been blocked");
		assertThat(api.login(MEMBER, PASSWORD).status()).isEqualTo(403);
		// Someone who does not know the password learns nothing about the block
		assertThat(api.login(MEMBER, "nope").status()).isEqualTo(401);
	}

	@Test
	void fiveFailuresLockTheAccount() {
		for (int i = 0; i < 5; i++) {
			assertThat(api.login(MEMBER, "nope").status()).isEqualTo(401);
		}
		var reply = api.login(MEMBER, PASSWORD);
		assertThat(reply.status()).isEqualTo(429);
		assertThat(reply.text("message")).contains("15 minutes");

		jdbc.sql("UPDATE users SET locked_until = now() - interval '1 second' WHERE username = :u").param("u", MEMBER).update();
		assertThat(api.login(MEMBER, "nope").status()).isEqualTo(401);
		assertThat(failures()).isEqualTo(1);
		assertThat(api.login(MEMBER, PASSWORD).status()).isEqualTo(200);
		assertThat(failures()).isZero();
	}

	@Test
	void simultaneousGuessesAreAllCounted() {
		IntStream.range(0, 12).parallel().forEach(i -> api.login(MEMBER, "nope" + i));
		assertThat(failures()).isGreaterThanOrEqualTo(5);
		assertThat(api.login(MEMBER, PASSWORD).status()).isEqualTo(429);
	}

	@Test
	void changingThePasswordEndsOtherSessionsOnly() {
		String here = token();
		String elsewhere = token();
		assertThat(change(here, "wrong", "new-password").status()).isEqualTo(422);
		assertThat(change(here, PASSWORD, "short").text("message")).isEqualTo("Use at least 8 characters");
		assertThat(change(here, PASSWORD, "x".repeat(73)).status()).isEqualTo(422);

		var reply = change(here, PASSWORD, "new-password");
		assertThat(reply.status()).isEqualTo(200);
		assertThat(reply.text("message")).isEqualTo("Password updated successfully");
		assertThat(api.get("/auth/session", here).status()).isEqualTo(200);
		assertThat(api.get("/auth/session", elsewhere).status()).isEqualTo(401);
		assertThat(api.login(MEMBER, PASSWORD).status()).isEqualTo(401);
		assertThat(api.login(MEMBER, "new-password").status()).isEqualTo(200);
	}

	@Test
	void guessingTheCurrentPasswordLocksTheAccount() {
		String token = token();
		for (int i = 0; i < 5; i++) {
			assertThat(change(token, "wrong" + i, "new-password").status()).isEqualTo(422);
		}
		assertThat(change(token, PASSWORD, "new-password").status()).isEqualTo(429);
		assertThat(api.login(MEMBER, PASSWORD).status()).isEqualTo(429);
	}

	@Test
	void weakAndUnchangedPasswordsAreRefused() {
		String token = token();
		for (String weak : new String[] { "12345678", "Password@123", "aaaaaaaa", "ayu100245-x", PASSWORD }) {
			assertThat(change(token, PASSWORD, weak).status()).as(weak).isEqualTo(422);
		}
		assertThat(api.login(MEMBER, PASSWORD).status()).isEqualTo(200);
	}

	@Test
	void hugeRequestsAreRefusedWithOrWithoutALength() throws Exception {
		String huge = "{\"userId\":\"" + "x".repeat(1_100_000) + "\",\"password\":\"x\"}";
		assertThat(api.post("/auth/login", huge, null).status()).isEqualTo(413);
		var chunked = java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://localhost:" + port + "/api/auth/login"))
			.header("Content-Type", "application/json")
			.POST(java.net.http.HttpRequest.BodyPublishers.ofInputStream(() -> new java.io.ByteArrayInputStream(huge.getBytes())))
			.build();
		assertThat(java.net.http.HttpClient.newHttpClient().send(chunked, java.net.http.HttpResponse.BodyHandlers.ofString())
			.statusCode()).isEqualTo(400);
	}

	@Test
	void answersCarrySecurityHeaders() {
		var headers = api.get("/config", null).raw().headers();
		assertThat(headers.firstValue("Content-Security-Policy")).contains("default-src 'none'; frame-ancestors 'none'");
		assertThat(headers.firstValue("X-Content-Type-Options")).contains("nosniff");
	}

	@Test
	void aMemberCannotNameAnotherMemberWhenChangingAPassword() {
		var reply = api.post("/auth/change-password",
				"{\"memberId\":\"AYU100246\",\"currentPassword\":\"demo@123\",\"newPassword\":\"new-password\"}", token());
		assertThat(reply.status()).isEqualTo(403);
	}

	@Test
	void aTemporaryPasswordCanBeReplaced() {
		jdbc.sql("UPDATE users SET must_change_password = TRUE WHERE username = :u").param("u", MEMBER).update();
		var login = api.login(MEMBER, PASSWORD);
		assertThat(login.body().get("mustChangePassword").asBoolean()).isTrue();
		assertThat(change(login.text("token"), PASSWORD, "new-password").status()).isEqualTo(200);
		assertThat(api.get("/auth/session", login.text("token")).body().get("mustChangePassword").asBoolean()).isFalse();
	}

	@Test
	void forgotPasswordOpensOneTicketAndRevealsNothing() {
		var known = api.post("/auth/forgot-password", "{\"userId\":\"AYU100245\"}", null);
		api.post("/auth/forgot-password", "{\"userId\":\"arjun.mehta@example.com\"}", null);
		var unknown = api.post("/auth/forgot-password", "{\"userId\":\"AYU999999\"}", null);
		assertThat(known.status()).isEqualTo(200);
		assertThat(unknown.raw().body()).isEqualTo(known.raw().body());
		assertThat(jdbc.sql("SELECT count(*) FROM support_tickets").query(Integer.class).single()).isEqualTo(1);
	}

	private String token() {
		return api.login(MEMBER, PASSWORD).text("token");
	}

	private Api.Reply change(String token, String current, String next) {
		return api.post("/auth/change-password",
				"{\"memberId\":\"AYU100245\",\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, next), token);
	}

	private int failures() {
		return jdbc.sql("SELECT failed_attempts FROM users WHERE username = :u").param("u", MEMBER).query(Integer.class).single();
	}

}
