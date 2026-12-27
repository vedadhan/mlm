package com.ayuvexa.backend.auth;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import com.ayuvexa.backend.common.error.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * Limits how often one visitor may call a public endpoint, and one user any other endpoint. Counts are kept in
 * memory, so each running instance has its own; the per-account lock in the database is what stops password guessing.
 */
@Component
public class RateLimiter {

	/** Public actions, counted separately. The divisor makes the limit stricter than the configured one. */
	public enum Action {

		LOGIN(1), LOOKUP(1), ADMIN_LOGIN(3), FORGOT_PASSWORD(6), JOIN(6), ENQUIRY(6);

		private final int divisor;

		Action(int divisor) {
			this.divisor = divisor;
		}

	}

	// All visitors who come through one proxy address together
	private static final int PER_PROXY = 10;
	private static final int USER_READS = 10;
	private static final int USER_WRITES = 2;
	private static final Pattern IPV4 = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");
	private static final Pattern IPV6 = Pattern.compile("(?=.*:)[0-9a-fA-F:.]{2,45}");

	private final int perMinute;
	private final String clientIpHeader;
	private final Clock clock;
	private final ConcurrentHashMap<String, Integer> counts = new ConcurrentHashMap<>();
	private long minute;

	RateLimiter(SecurityProperties properties, Clock clock) {
		this.perMinute = properties.publicRequestsPerMinute();
		this.clientIpHeader = properties.clientIpHeader();
		this.clock = clock;
	}

	/**
	 * Firebase Hosting names the visitor in a header, and all visitors share its address. Someone who calls the
	 * backend directly can invent that header, so the address behind it stays limited too, only less strictly.
	 */
	public void check(Action action, HttpServletRequest request) {
		int limit = Math.max(1, perMinute / action.divisor);
		String visitor = visitor(request);
		String address = request.getRemoteAddr();
		if (visitor == null) {
			count(action + " " + address, limit);
			return;
		}
		// The address first: it also bounds how many invented visitors are remembered
		count(action + " proxy " + address, limit * PER_PROXY);
		count(action + " " + visitor, limit);
	}

	void checkUser(CurrentUser user, boolean write) {
		count((write ? "write " : "read ") + user.userId(), perMinute * (write ? USER_WRITES : USER_READS));
	}

	private void count(String key, int limit) {
		startNewMinute();
		if (counts.merge(key, 1, Integer::sum) > limit) {
			throw ApiException.tooManyRequests("Too many attempts. Please try again in a minute.");
		}
	}

	/** Null without a usable header. An IPv6 customer owns a whole /64 network, so that counts as one visitor. */
	private String visitor(HttpServletRequest request) {
		String value = clientIpHeader == null || clientIpHeader.isBlank() ? null : request.getHeader(clientIpHeader);
		if (value == null) {
			return null;
		}
		value = value.trim();
		if (IPV4.matcher(value).matches()) {
			return value;
		}
		if (!IPV6.matcher(value).matches()) {
			return null;
		}
		try {
			InetAddress address = InetAddress.getByName(value);
			return address instanceof Inet6Address ? HexFormat.of().formatHex(address.getAddress(), 0, 8)
					: address.getHostAddress();
		}
		catch (UnknownHostException ex) {
			return null;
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
