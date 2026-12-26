package com.ayuvexa.backend.job;

import java.util.List;

import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

/** Checks the token Google signs for Cloud Scheduler. Member and administrator tokens never pass. */
@Component
class JobTokens {

	private static final String PREFIX = "Bearer ";

	private final NimbusJwtDecoder decoder;

	JobTokens(JobProperties properties) {
		this.decoder = NimbusJwtDecoder.withJwkSetUri(properties.jwksUri()).build();
		this.decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<Jwt>(new JwtTimestampValidator(),
				new JwtClaimValidator<Object>("iss",
						issuer -> issuer != null && List.of("https://accounts.google.com", "accounts.google.com").contains(issuer.toString())),
				new JwtClaimValidator<List<String>>("aud",
						audience -> audience != null && audience.contains(properties.oidcAudience())),
				new JwtClaimValidator<String>("email", properties.serviceAccount()::equals),
				new JwtClaimValidator<Boolean>("email_verified", Boolean.TRUE::equals)));
	}

	void require(String authorization) {
		if (authorization == null || !authorization.startsWith(PREFIX)) {
			throw ApiException.unauthorized("Not allowed");
		}
		try {
			decoder.decode(authorization.substring(PREFIX.length()));
		}
		catch (JwtException ex) {
			throw ApiException.unauthorized("Not allowed");
		}
	}

}
