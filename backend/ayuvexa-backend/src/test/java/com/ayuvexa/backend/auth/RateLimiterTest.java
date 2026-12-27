package com.ayuvexa.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import com.ayuvexa.backend.common.error.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class RateLimiterTest {

	private Instant now = Instant.parse("2026-12-26T10:00:00Z");

	private final Clock clock = new Clock() {
		public java.time.ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		public Clock withZone(java.time.ZoneId zone) {
			return this;
		}

		public Instant instant() {
			return now;
		}
	};

	private final RateLimiter limiter = new RateLimiter(
			new SecurityProperties("", Duration.ZERO, Duration.ZERO, 5, Duration.ZERO, 2, "Fastly-Client-IP", null), clock);

	@Test
	void limitsEachAddressSeparatelyUntilTheNextMinute() {
		limiter.check(RateLimiter.Action.LOGIN, from("1.1.1.1"));
		limiter.check(RateLimiter.Action.LOGIN, from("1.1.1.1"));
		assertThatThrownBy(() -> limiter.check(RateLimiter.Action.LOGIN, from("1.1.1.1"))).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getStatus().value()).isEqualTo(429));
		assertThatCode(() -> limiter.check(RateLimiter.Action.LOGIN, from("2.2.2.2"))).doesNotThrowAnyException();
		now = now.plusSeconds(60);
		assertThatCode(() -> limiter.check(RateLimiter.Action.LOGIN, from("1.1.1.1"))).doesNotThrowAnyException();
	}

	@Test
	void visitorsBehindOneProxyHaveTheirOwnLimit() {
		for (int i = 0; i < 2; i++) {
			limiter.check(RateLimiter.Action.LOGIN, via("9.9.9.9", "1.1.1.1"));
		}
		assertThatThrownBy(() -> limiter.check(RateLimiter.Action.LOGIN, via("9.9.9.9", "1.1.1.1"))).isInstanceOf(ApiException.class);
		assertThatCode(() -> limiter.check(RateLimiter.Action.LOGIN, via("9.9.9.9", "2.2.2.2"))).doesNotThrowAnyException();
	}

	@Test
	void inventedVisitorsDoNotGetAroundTheLimit() {
		for (int i = 0; i < 20; i++) {
			limiter.check(RateLimiter.Action.LOGIN, via("9.9.9.9", "3.3.3." + i));
		}
		assertThatThrownBy(() -> limiter.check(RateLimiter.Action.LOGIN, via("9.9.9.9", "4.4.4.4"))).isInstanceOf(ApiException.class);
	}

	@Test
	void anIpv6NetworkIsOneVisitorAndNonsenseIsIgnored() {
		limiter.check(RateLimiter.Action.LOGIN, via("9.9.9.9", "2001:db8:1:2::1"));
		limiter.check(RateLimiter.Action.LOGIN, via("9.9.9.9", "2001:db8:1:2:ffff::9"));
		assertThatThrownBy(() -> limiter.check(RateLimiter.Action.LOGIN, via("9.9.9.9", "2001:db8:1:2::3"))).isInstanceOf(ApiException.class);
		limiter.check(RateLimiter.Action.LOGIN, via("8.8.8.8", "evil.example"));
		limiter.check(RateLimiter.Action.LOGIN, via("8.8.8.8", "a::b::c"));
		assertThatThrownBy(() -> limiter.check(RateLimiter.Action.LOGIN, via("8.8.8.8", "x"))).isInstanceOf(ApiException.class);
	}

	@Test
	void signedInUsersAreLimitedToo() {
		var user = new CurrentUser(7, Role.ROLE_USER, "AYU1", "A", "a@b.co", Restrictions.NONE, false, null, null);
		for (int i = 0; i < 4; i++) {
			limiter.checkUser(user, true);
		}
		assertThatThrownBy(() -> limiter.checkUser(user, true)).isInstanceOf(ApiException.class);
		assertThatCode(() -> limiter.checkUser(user, false)).doesNotThrowAnyException();
	}

	private static MockHttpServletRequest via(String proxy, String visitor) {
		var request = from(proxy);
		request.addHeader("Fastly-Client-IP", visitor);
		return request;
	}

	private static MockHttpServletRequest from(String ip) {
		var request = new MockHttpServletRequest("POST", "/auth/login");
		request.setRemoteAddr(ip);
		return request;
	}

}
