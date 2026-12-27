package com.ayuvexa.backend.auth;

import java.io.IOException;
import java.time.Clock;
import java.util.List;

import com.ayuvexa.backend.common.error.ApiError;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableConfigurationProperties({ SecurityProperties.class, AdminProperties.class })
class SecurityConfig implements WebMvcConfigurer {

	private final RateLimiter limiter;

	SecurityConfig(RateLimiter limiter) {
		this.limiter = limiter;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(new AccessInterceptor(limiter));
	}

	@Bean
	SecurityFilterChain api(HttpSecurity http, TokenService tokens, AuthSessionRepository sessions, Clock clock,
			SecurityProperties properties, JsonMapper json) throws Exception {
		return http
			// The token travels in a header, never in a cookie, so cross-site request forgery does not apply
			.csrf(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.requestCache(AbstractHttpConfigurer::disable)
			.cors(cors -> cors.configurationSource(corsSource(properties)))
			// Answers are data, never pages: nothing in them may run or be framed
			.headers(headers -> headers
				.contentSecurityPolicy(policy -> policy.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
				.referrerPolicy(policy -> policy.policy(ReferrerPolicy.NO_REFERRER)))
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(requests -> requests
				// Otherwise a failure in a filter would be reported as 401 and sign the user out
				.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
				.requestMatchers(HttpMethod.POST, "/auth/login", "/auth/admin/login", "/auth/forgot-password",
						"/join-requests", "/enquiries", "/payments/webhook", "/internal/jobs/{job}").permitAll()
				.requestMatchers(HttpMethod.GET, "/config", "/masters/locations", "/health", "/actuator/health", "/members/{memberId}/lookup",
						"/products", "/products/{productId}", "/products/{productId}/image", "/categories").permitAll()
				.anyRequest().authenticated())
			.addFilterBefore(new BearerTokenFilter(tokens, sessions, clock), UsernamePasswordAuthenticationFilter.class)
			.exceptionHandling(errors -> errors
				.authenticationEntryPoint((request, response, ex) -> {
					String reason = (String) request.getAttribute(BearerTokenFilter.REASON);
					write(json, response, HttpStatus.UNAUTHORIZED,
							reason == null ? BearerTokenFilter.SESSION_EXPIRED : reason);
				})
				.accessDeniedHandler((request, response, ex) -> write(json, response, HttpStatus.FORBIDDEN,
						"You do not have permission to perform this action")))
			.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder(12);
	}

	/** Static, because the limiter this class needs depends on it. */
	@Bean
	static Clock clock() {
		return Clock.systemUTC();
	}

	private static UrlBasedCorsConfigurationSource corsSource(SecurityProperties properties) {
		var source = new UrlBasedCorsConfigurationSource();
		if (properties.corsOrigins() != null && !properties.corsOrigins().isEmpty()) {
			var cors = new CorsConfiguration();
			cors.setAllowedOrigins(properties.corsOrigins());
			cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
			cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
			cors.setExposedHeaders(List.of("X-Total-Count"));
			source.registerCorsConfiguration("/**", cors);
		}
		return source;
	}

	private static void write(JsonMapper json, HttpServletResponse response, HttpStatus status, String message)
			throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.setCharacterEncoding("UTF-8");
		response.getWriter().write(json.writeValueAsString(new ApiError(status.value(), message, null)));
	}

}
