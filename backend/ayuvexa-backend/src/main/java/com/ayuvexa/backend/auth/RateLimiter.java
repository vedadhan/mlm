package com.ayuvexa.backend.auth;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;

import com.ayuvexa.backend.common.error.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * Limits how often one IP address may call an unauthenticated endpoint. Counts are kept in memory, so each
 * running instance has its own; the per-account lock in the database is what stops password guessing.
 */
@Component
public class RateLimiter {

	private final int perMinute;
	private final Clock clock;
	private final ConcurrentHashMap<String, Integer> counts = new ConcurrentHashMap<>();
	private long minute;

	RateLimiter(SecurityProperties properties, Clock clock) {
		this.perMinute = properties.publicRequestsPerMinute();
		this.clock = clock;
	}

	/** @param action counted separately from other actions */
	public void check(String action, HttpServletRequest request) {
		startNewMinute();
		String key = action + ' ' + request.getRemoteAddr();
		if (counts.merge(key, 1, Integer::sum) > perMinute) {
			throw ApiException.tooManyRequests("Too many attempts. Please try again in a minute.");
		}
	}

	private synchronized void startNewMinute() {
		long now = clock.millis() / 60_000;
		if (now != minute) {
			minute = now;
			counts.clear();
		}
	}

}
