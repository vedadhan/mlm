package com.ayuvexa.backend.auth;

import java.util.Map;

import com.ayuvexa.backend.common.error.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Applies {@link RequirePermission}. An endpoint without an access annotation is refused, so forgetting
 * one cannot expose data.
 */
class AccessInterceptor implements HandlerInterceptor {

	private final RateLimiter limiter;

	AccessInterceptor(RateLimiter limiter) {
		this.limiter = limiter;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		if (!(handler instanceof HandlerMethod method) || method.hasMethodAnnotation(PublicEndpoint.class)) {
			return true;
		}
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !(authentication.getPrincipal() instanceof CurrentUser user)) {
			throw ApiException.unauthorized(BearerTokenFilter.SESSION_EXPIRED);
		}
		limiter.checkUser(user, !request.getMethod().equals("GET"));
		if (method.hasMethodAnnotation(SignedIn.class)) {
			return true;
		}
		RequirePermission required = method.getMethodAnnotation(RequirePermission.class);
		if (required == null) {
			throw ApiException.forbidden("You do not have permission to perform this action");
		}
		for (Permission permission : required.value()) {
			user.require(permission);
		}
		if (request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> path
				&& path.get("memberId") instanceof String memberId) {
			user.requireSelf(memberId);
		}
		return true;
	}

}
