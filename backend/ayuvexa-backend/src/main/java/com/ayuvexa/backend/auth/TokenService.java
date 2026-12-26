package com.ayuvexa.backend.auth;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

/** Issues and checks the access token. What the user may do is always read from the database, not the token. */
@Service
class TokenService {

	private final JwtEncoder encoder;
	private final JwtDecoder decoder;
	private final SecurityProperties properties;
	private final Clock clock;

	TokenService(SecurityProperties properties, Clock clock) {
		byte[] secret = properties.jwtSecret().getBytes(StandardCharsets.UTF_8);
		if (secret.length < 32) {
			throw new IllegalStateException("JWT_SECRET must be at least 32 bytes long");
		}
		SecretKey key = new SecretKeySpec(secret, "HmacSHA256");
		this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
		this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
		this.properties = properties;
		this.clock = clock;
	}

	/** Valid for the token lifetime, but never beyond the end of the session. */
	String issue(CurrentUser user) {
		Instant now = clock.instant();
		Instant expires = now.plus(properties.tokenLifetime());
		if (expires.isAfter(user.sessionExpiresAt())) {
			expires = user.sessionExpiresAt();
		}
		var claims = JwtClaimsSet.builder()
			.subject(user.code())
			.claim("role", user.role().name())
			.claim("sid", user.sessionId().toString())
			.issuedAt(now)
			.expiresAt(expires)
			.build();
		return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
			.getTokenValue();
	}

	/** Empty when the token is malformed, forged or expired. */
	Optional<UUID> sessionId(String token) {
		try {
			return Optional.ofNullable(decoder.decode(token).getClaimAsString("sid")).map(UUID::fromString);
		}
		catch (JwtException | IllegalArgumentException ex) {
			return Optional.empty();
		}
	}

}
