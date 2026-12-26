package com.ayuvexa.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.ayuvexa.backend.Api;
import com.ayuvexa.backend.ApiTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The access rules of section 3.2, tried on stand-in endpoints because the real ones come in later phases. */
@ApiTest
@Import(AccessApiTest.Probe.class)
class AccessApiTest {

	@TestConfiguration
	@RestController
	static class Probe {

		@RequirePermission(Permission.PROFILE_VIEW)
		@GetMapping("/probe/{memberId}/profile")
		String profile(@PathVariable String memberId) {
			return "\"ok\"";
		}

		@RequirePermission(Permission.INCOME_VIEW)
		@GetMapping("/probe/{memberId}/incomes")
		String incomes(@PathVariable String memberId) {
			return "\"ok\"";
		}

		@RequirePermission(Permission.WALLET_WITHDRAW)
		@GetMapping("/probe/{memberId}/withdraw")
		String withdraw(@PathVariable String memberId) {
			return "\"ok\"";
		}

		@RequirePermission(Permission.KYC_REVIEW)
		@GetMapping("/probe/admin/{memberId}")
		String admin(@PathVariable String memberId) {
			return "\"ok\"";
		}

		@GetMapping("/probe/forgotten")
		String forgotten() {
			return "\"secret\"";
		}

		@SignedIn
		@GetMapping("/probe/crash")
		String crash() {
			throw new IllegalStateException("internal detail");
		}

	}

	@LocalServerPort
	int port;

	@Autowired
	JdbcClient jdbc;

	Api api;
	String member;
	String admin;

	@BeforeEach
	void signIn() {
		api = new Api(port);
		member = api.login("AYU100245", "demo@123").text("token");
		admin = api.adminLogin("ADMIN", "12345").text("token");
	}

	@AfterEach
	void restore() {
		jdbc.sql("UPDATE members SET block_payout = FALSE, block_withdrawal = FALSE").update();
		jdbc.sql("UPDATE users SET must_change_password = FALSE").update();
	}

	@Test
	void membersReachOnlyTheirOwnRecords() {
		assertThat(api.get("/probe/AYU100245/profile", member).status()).isEqualTo(200);
		assertThat(api.get("/probe/ayu100245/profile", member).status()).isEqualTo(200);
		var other = api.get("/probe/AYU100246/profile", member);
		assertThat(other.status()).isEqualTo(403);
		assertThat(other.text("message")).isEqualTo("You can only access your own account");
		assertThat(api.get("/probe/AYU100245/profile", null).status()).isEqualTo(401);
	}

	@Test
	void rolesDoNotShareActions() {
		assertThat(api.get("/probe/admin/AYU100245", admin).status()).isEqualTo(200);
		assertThat(api.get("/probe/admin/AYU100245", member).status()).isEqualTo(403);
		assertThat(api.get("/probe/AYU100245/withdraw", admin).status()).isEqualTo(403);
	}

	@Test
	void restrictionsRemoveOnlyTheirOwnActions() {
		jdbc.sql("UPDATE members SET block_payout = TRUE").update();
		assertThat(api.get("/probe/AYU100245/incomes", member).status()).isEqualTo(403);
		assertThat(api.get("/probe/AYU100245/withdraw", member).status()).isEqualTo(200);
		jdbc.sql("UPDATE members SET block_payout = FALSE, block_withdrawal = TRUE").update();
		assertThat(api.get("/probe/AYU100245/incomes", member).status()).isEqualTo(200);
		assertThat(api.get("/probe/AYU100245/withdraw", member).status()).isEqualTo(403);
	}

	@Test
	void aTemporaryPasswordLimitsWhatCanBeDone() {
		jdbc.sql("UPDATE users SET must_change_password = TRUE WHERE username = 'AYU100245'").update();
		assertThat(api.get("/probe/AYU100245/profile", member).status()).isEqualTo(200);
		var reply = api.get("/probe/AYU100245/withdraw", member);
		assertThat(reply.status()).isEqualTo(403);
		assertThat(reply.text("message")).isEqualTo("Change your temporary password to continue");
	}

	@Test
	void anEndpointWithoutAnAccessRuleIsRefused() {
		assertThat(api.get("/probe/forgotten", admin).status()).isEqualTo(403);
		assertThat(api.get("/probe/forgotten", null).status()).isEqualTo(401);
	}

	@Test
	void unexpectedErrorsHideTheirDetails() {
		var reply = api.get("/probe/crash", member);
		assertThat(reply.status()).isEqualTo(500);
		assertThat(reply.raw().body()).doesNotContain("internal detail");
	}

	@Test
	void otherErrorsKeepTheApiShapeAndNeverSignTheUserOut() {
		var missing = api.get("/no-such-path", member);
		assertThat(missing.status()).isEqualTo(404);
		assertThat(missing.text("message")).isEqualTo("Not found");
		assertThat(api.send("DELETE", "/auth/session", null, member).status()).isEqualTo(405);
		// Refused by the security firewall, before any controller
		var refused = api.get("/config;x=1", member);
		assertThat(refused.status()).isEqualTo(400);
		assertThat(refused.text("message")).isEqualTo("The request could not be read");
	}

}
