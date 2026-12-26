package com.ayuvexa.backend.auth;

import java.io.IOException;
import java.time.Clock;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Signs the request in when it carries a valid token for a live session. A bad token is not an error here:
 * the frontend also sends its old token to public endpoints such as sign-in, and those must keep working.
 */
class BearerTokenFilter extends OncePerRequestFilter {

	static final String REASON = BearerTokenFilter.class.getName() + ".reason";
	static final String SESSION_EXPIRED = "Your session has expired. Please sign in again.";
	private static final String PREFIX = "Bearer ";

	private final TokenService tokens;
	private final AuthSessionRepository sessions;
	private final Clock clock;

	BearerTokenFilter(TokenService tokens, AuthSessionRepository sessions, Clock clock) {
		this.tokens = tokens;
		this.sessions = sessions;
		this.clock = clock;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header != null && header.regionMatches(true, 0, PREFIX, 0, PREFIX.length())) {
			tokens.sessionId(header.substring(PREFIX.length()).trim())
				.flatMap(id -> sessions.findLive(id, clock.instant()))
				.map(CurrentUser::of)
				.ifPresent(user -> authenticate(request, user));
		}
		chain.doFilter(request, response);
	}

	private static void authenticate(HttpServletRequest request, CurrentUser user) {
		if (user.restrictions().login()) {
			request.setAttribute(REASON, AuthService.LOGIN_BLOCKED);
			return;
		}
		var context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null,
				List.of(new SimpleGrantedAuthority(user.role().name()))));
		SecurityContextHolder.setContext(context);
	}

}
