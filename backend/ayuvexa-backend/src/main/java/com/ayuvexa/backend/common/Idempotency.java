package com.ayuvexa.backend.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.function.Supplier;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Makes a request that moves money safe to repeat. The first successful response is kept for 24 hours and
 * returned again for the same {@code Idempotency-Key}. A failed request is not kept, so it can be corrected.
 */
@Component
public class Idempotency {

	public static final String HEADER = "Idempotency-Key";
	private static final int MAX_LENGTH = 80;

	private final JdbcClient jdbc;
	private final JsonMapper json;

	Idempotency(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	private record Stored(String requestHash, String responseBody) {
	}

	/**
	 * The key is claimed in the same transaction as the action. A simultaneous repeat therefore waits, then
	 * either gets the stored response or, if the first one failed, runs itself.
	 * @param key null when the caller did not send one
	 * @param request what was asked for; the same key with a different request is refused
	 */
	@Transactional
	public Object run(CurrentUser user, String key, String action, Object request, Supplier<?> work) {
		if (key == null || key.isBlank()) {
			return work.get();
		}
		if (key.length() > MAX_LENGTH) {
			throw ApiException.invalid("The Idempotency-Key is too long");
		}
		String hash = sha256(action + ' ' + json.writeValueAsString(request));
		jdbc.sql("DELETE FROM idempotency_keys WHERE user_id = :user AND expires_at <= now()")
			.param("user", user.userId()).update();
		int claimed = jdbc.sql("""
				INSERT INTO idempotency_keys (user_id, key, request_hash, expires_at)
				VALUES (:user, :key, :hash, now() + interval '24 hours') ON CONFLICT DO NOTHING""")
			.param("user", user.userId()).param("key", key).param("hash", hash).update();
		if (claimed == 0) {
			Stored stored = jdbc.sql("""
					SELECT request_hash, response_body::text FROM idempotency_keys WHERE user_id = :user AND key = :key""")
				.param("user", user.userId()).param("key", key).query(Stored.class).single();
			if (!stored.requestHash().equals(hash)) {
				throw ApiException.invalid("This Idempotency-Key was already used for a different request");
			}
			return json.readTree(stored.responseBody());
		}
		Object response = work.get();
		jdbc.sql("""
				UPDATE idempotency_keys SET response_status = 200, response_body = :body::jsonb
				WHERE user_id = :user AND key = :key""")
			.param("body", json.writeValueAsString(response))
			.param("user", user.userId())
			.param("key", key)
			.update();
		return response;
	}

	/** Lets the caller try again with the same key, when something failed after {@link #run} had finished. */
	@Transactional
	public void forget(CurrentUser user, String key) {
		if (key != null) {
			jdbc.sql("DELETE FROM idempotency_keys WHERE user_id = :user AND key = :key")
				.param("user", user.userId()).param("key", key).update();
		}
	}

	private static String sha256(String text) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
