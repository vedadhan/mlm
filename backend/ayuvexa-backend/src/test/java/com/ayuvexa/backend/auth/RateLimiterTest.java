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
			new SecurityProperties("", Duration.ZERO, Duration.ZERO, 5, Duration.ZERO, 2, null), clock);

	@Test
	void limitsEachAddressSeparatelyUntilTheNextMinute() {
		limiter.check("login", from("1.1.1.1"));
		limiter.check("login", from("1.1.1.1"));
		assertThatThrownBy(() -> limiter.check("login", from("1.1.1.1"))).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getStatus().value()).isEqualTo(429));
		assertThatCode(() -> limiter.check("login", from("2.2.2.2"))).doesNotThrowAnyException();
		now = now.plusSeconds(60);
		assertThatCode(() -> limiter.check("login", from("1.1.1.1"))).doesNotThrowAnyException();
	}

	private static MockHttpServletRequest from(String ip) {
		var request = new MockHttpServletRequest("POST", "/auth/login");
		request.setRemoteAddr(ip);
		return request;
	}

}
