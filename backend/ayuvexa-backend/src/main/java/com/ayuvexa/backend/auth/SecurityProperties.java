package com.ayuvexa.backend.auth;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.security")
record SecurityProperties(String jwtSecret, Duration tokenLifetime, Duration sessionLifetime, int maxFailedLogins,
		Duration lockDuration, int publicRequestsPerMinute, String clientIpHeader, List<String> corsOrigins) {
}
