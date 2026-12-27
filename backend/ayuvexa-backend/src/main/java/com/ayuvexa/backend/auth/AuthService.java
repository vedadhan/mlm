package com.ayuvexa.backend.auth;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.support.PasswordResetTickets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sign-in deliberately has no surrounding transaction: BCrypt is slow, and holding a database connection
 * while it runs would let a burst of sign-ins empty the connection pool.
 */
@Service
class AuthService {

	static final String LOGIN_BLOCKED = "Your login has been blocked by the administrator. Please contact support.";
	private static final String LOCKED = "Too many failed attempts. Please try again in %d minutes.";
	private static final int MIN_PASSWORD_LENGTH = 8;
	private static final int MAX_PASSWORD_BYTES = 72; // BCrypt ignores anything longer

	// The first ones an attacker tries. Shorter ones are refused by their length.
	private static final Set<String> COMMON_PASSWORDS = Set.of("12345678", "123456789", "1234567890", "87654321",
			"password", "password1", "password12", "password123", "password@123", "passw0rd", "p@ssw0rd", "pass1234",
			"pass@123", "pass@1234", "qwertyui", "qwertyuiop", "qwerty123", "qwerty@123", "1q2w3e4r", "abcd1234",
			"abcd@1234", "abc12345", "admin123", "admin@123", "admin1234", "admin@1234", "welcome1", "welcome123",
			"welcome@123", "iloveyou", "india123", "india@123", "test1234", "test@123", "demo@123", "ayuvexa1",
			"ayuvexa123", "ayuvexa@123");

	private static final Logger log = LoggerFactory.getLogger(AuthService.class);

	private final UserRepository users;
	private final AuthSessionRepository sessions;
	private final TokenService tokens;
	private final PasswordEncoder passwords;
	private final PasswordResetTickets resetTickets;
	private final SecurityProperties properties;
	private final Clock clock;
	private final TransactionTemplate transactions;
	private final String unknownUserHash;

	AuthService(UserRepository users, AuthSessionRepository sessions, TokenService tokens, PasswordEncoder passwords,
			PasswordResetTickets resetTickets, SecurityProperties properties, Clock clock,
			TransactionTemplate transactions) {
		this.users = users;
		this.sessions = sessions;
		this.tokens = tokens;
		this.passwords = passwords;
		this.resetTickets = resetTickets;
		this.properties = properties;
		this.clock = clock;
		this.transactions = transactions;
		this.unknownUserHash = passwords.encode("no such user");
	}

	SessionResponse login(String userId, String password, String ip, String userAgent) {
		User user = authenticate(findMember(userId), password, "Invalid Member ID or password");
		if (user.getMember().restrictions().login()) {
			throw ApiException.forbidden(LOGIN_BLOCKED);
		}
		return open(user, ip, userAgent);
	}

	SessionResponse adminLogin(String username, String password, String ip, String userAgent) {
		var user = users.findByUsernameAndRole(username.trim().toUpperCase(Locale.ROOT), Role.ROLE_ADMIN);
		return open(authenticate(user, password, "Invalid admin credentials"), ip, userAgent);
	}

	/** Called at start-up and on every window focus, so an active user keeps getting a fresh token. */
	SessionResponse refresh(CurrentUser user) {
		return SessionResponse.of(user, tokens.issue(user));
	}

	void logout(CurrentUser user) {
		sessions.revoke(user.sessionId(), clock.instant());
	}

	/** Wrong attempts count towards the lock, so a stolen session cannot be used to guess the password. */
	void changePassword(CurrentUser current, String currentPassword, String newPassword) {
		check(users.findById(current.userId()).orElseThrow(), currentPassword,
				ApiException.invalid("Current password is incorrect"));
		checkNewPassword(newPassword);
		if (newPassword.equals(currentPassword)) {
			throw ApiException.invalid("Choose a password that differs from the current one");
		}
		if (newPassword.toUpperCase(Locale.ROOT).contains(current.code().toUpperCase(Locale.ROOT))) {
			throw ApiException.invalid("The password must not contain your ID");
		}
		String hash = passwords.encode(newPassword);
		transactions.executeWithoutResult(status -> {
			users.findById(current.userId()).orElseThrow().changePassword(hash, false, clock.instant());
			sessions.revokeOthers(current.userId(), current.sessionId(), clock.instant());
		});
	}

	/** Passwords are issued by the administrator, so this only opens a ticket. */
	void requestPasswordReset(String userId) {
		findMember(userId).ifPresent(user -> resetTickets.open(user.getMember().getId()));
	}

	static void checkNewPassword(String password) {
		if (password.length() < MIN_PASSWORD_LENGTH) {
			throw ApiException.invalid("Use at least " + MIN_PASSWORD_LENGTH + " characters");
		}
		if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
			throw ApiException.invalid("Use at most " + MAX_PASSWORD_BYTES + " characters");
		}
		if (COMMON_PASSWORDS.contains(password.toLowerCase(Locale.ROOT)) || password.chars().distinct().count() < 4) {
			throw ApiException.invalid("This password is too easy to guess");
		}
	}

	private Optional<User> findMember(String userId) {
		String value = userId.trim();
		return users.findMemberLogin(value.toUpperCase(Locale.ROOT), value.toLowerCase(Locale.ROOT));
	}

	private User authenticate(Optional<User> found, String password, String failure) {
		if (found.isEmpty()) {
			// Take as long as a real check, so response time does not reveal which IDs exist
			passwords.matches(password, unknownUserHash);
			throw ApiException.unauthorized(failure);
		}
		check(found.get(), password, ApiException.unauthorized(failure));
		return found.get();
	}

	/** Must run outside a transaction: the failure is counted although an exception follows. */
	private void check(User user, String password, ApiException failure) {
		Instant now = clock.instant();
		if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
			throw locked();
		}
		if (!passwords.matches(password, user.getPasswordHash())) {
			users.recordFailure(user.getId(), now, properties.maxFailedLogins(), now.plus(properties.lockDuration()));
			log.warn("Wrong password for user {} ({})", user.getId(), user.getRole());
			throw failure;
		}
		// Refuse a correct guess that raced with the failures that locked the account
		if (users.clearFailures(user.getId(), now) == 0) {
			throw locked();
		}
	}

	private ApiException locked() {
		return ApiException.tooManyRequests(LOCKED.formatted(properties.lockDuration().toMinutes()));
	}

	private SessionResponse open(User user, String ip, String userAgent) {
		Instant now = clock.instant();
		sessions.deleteExpired(user.getId(), now);
		var session = sessions.save(new AuthSession(user, now.plus(properties.sessionLifetime()), ip, userAgent));
		return refresh(CurrentUser.of(session));
	}

}
