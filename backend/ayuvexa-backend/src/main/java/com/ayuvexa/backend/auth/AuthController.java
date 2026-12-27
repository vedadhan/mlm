package com.ayuvexa.backend.auth;

import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
class AuthController {

	private final AuthService auth;
	private final RateLimiter limiter;

	AuthController(AuthService auth, RateLimiter limiter) {
		this.auth = auth;
		this.limiter = limiter;
	}

	record LoginRequest(@NotBlank(message = "Enter your Member ID or email") String userId,
			@NotBlank(message = "Enter your password") String password) {
	}

	record AdminLoginRequest(@NotBlank(message = "Enter your username") String username,
			@NotBlank(message = "Enter your password") String password) {
	}

	record ChangePasswordRequest(String memberId,
			@NotNull(message = "Enter your current password") String currentPassword,
			@NotNull(message = "Enter a new password") String newPassword) {
	}

	record ForgotPasswordRequest(@NotBlank(message = "Please enter your Member ID or email") String userId) {
	}

	@PublicEndpoint
	@PostMapping("/login")
	SessionResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest request) {
		limiter.check(RateLimiter.Action.LOGIN, request);
		return auth.login(body.userId(), body.password(), request.getRemoteAddr(),
				request.getHeader(HttpHeaders.USER_AGENT));
	}

	@PublicEndpoint
	@PostMapping("/admin/login")
	SessionResponse adminLogin(@Valid @RequestBody AdminLoginRequest body, HttpServletRequest request) {
		limiter.check(RateLimiter.Action.ADMIN_LOGIN, request);
		return auth.adminLogin(body.username(), body.password(), request.getRemoteAddr(),
				request.getHeader(HttpHeaders.USER_AGENT));
	}

	@SignedIn
	@GetMapping("/session")
	SessionResponse session(@AuthenticationPrincipal CurrentUser user) {
		return auth.refresh(user);
	}

	@SignedIn
	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void logout(@AuthenticationPrincipal CurrentUser user) {
		auth.logout(user);
	}

	@SignedIn
	@PostMapping("/change-password")
	Map<String, String> changePassword(@Valid @RequestBody ChangePasswordRequest body,
			@AuthenticationPrincipal CurrentUser user) {
		if (body.memberId() != null) {
			user.requireSelf(body.memberId());
		}
		auth.changePassword(user, body.currentPassword(), body.newPassword());
		return Map.of("message", "Password updated successfully");
	}

	@PublicEndpoint
	@PostMapping("/forgot-password")
	Map<String, String> forgotPassword(@Valid @RequestBody ForgotPasswordRequest body, HttpServletRequest request) {
		limiter.check(RateLimiter.Action.FORGOT_PASSWORD, request);
		auth.requestPasswordReset(body.userId());
		return Map.of("message", "If the account exists, your request has been sent to the administrator, "
				+ "who will share a new password on your registered mobile or email.");
	}

}
