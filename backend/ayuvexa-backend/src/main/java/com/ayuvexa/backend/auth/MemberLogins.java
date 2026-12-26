package com.ayuvexa.backend.auth;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.ayuvexa.backend.member.Member;
import jakarta.persistence.EntityManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Logins that administrators issue to members. A password is readable only in the response that creates it. */
@Component
public class MemberLogins {

	// Characters that are easily confused (0/O, 1/l/I) are left out, so a password can be read aloud
	private static final List<String> CLASSES = List.of("abcdefghijkmnpqrstuvwxyz", "ABCDEFGHJKLMNPQRSTUVWXYZ",
			"23456789", "@#$%&*");
	private static final int GENERATED_LENGTH = 10;

	private final UserRepository users;
	private final AuthSessionRepository sessions;
	private final PasswordEncoder passwords;
	private final EntityManager entities;
	private final Clock clock;
	private final SecureRandom random = new SecureRandom();

	MemberLogins(UserRepository users, AuthSessionRepository sessions, PasswordEncoder passwords,
			EntityManager entities, Clock clock) {
		this.users = users;
		this.sessions = sessions;
		this.passwords = passwords;
		this.entities = entities;
		this.clock = clock;
	}

	/** @param password blank to have one generated */
	public record LoginInput(String password, Boolean mustChangePassword) {
	}

	/** A checked and hashed password, ready to be saved. */
	public record Prepared(String password, String hash, boolean mustChange) {

		@Override
		public String toString() {
			return "Prepared[hidden]";
		}

	}

	/** Shown once, for the administrator to hand over. */
	public record Credentials(String memberId, String password, boolean mustChangePassword) {
	}

	/** Hashing is slow, so do it before taking any lock. */
	public Prepared prepare(LoginInput input) {
		String password = input == null || input.password() == null || input.password().isBlank() ? generate()
				: input.password();
		AuthService.checkNewPassword(password);
		boolean mustChange = input == null || !Boolean.FALSE.equals(input.mustChangePassword());
		return new Prepared(password, passwords.encode(password), mustChange);
	}

	/** Creates the login or replaces its password, lifts a lock and ends all sessions. */
	@Transactional(propagation = Propagation.MANDATORY)
	public Credentials save(long memberId, String code, String name, String email, Prepared login) {
		User user = users.findByMemberId(memberId)
			.orElseGet(() -> User.member(entities.getReference(Member.class, memberId), code, name, email));
		user.changePassword(login.hash(), login.mustChange(), clock.instant());
		users.saveAndFlush(user);
		users.unlock(user.getId());
		endSessions(memberId);
		return new Credentials(code, login.password(), login.mustChange());
	}

	public void endSessions(long memberId) {
		sessions.revokeAllOfMember(memberId, clock.instant());
	}

	private String generate() {
		List<Character> chars = new ArrayList<>();
		CLASSES.forEach(set -> chars.add(pick(set)));
		String all = String.join("", CLASSES);
		while (chars.size() < GENERATED_LENGTH) {
			chars.add(pick(all));
		}
		Collections.shuffle(chars, random);
		var password = new StringBuilder();
		chars.forEach(password::append);
		return password.toString();
	}

	private char pick(String set) {
		return set.charAt(random.nextInt(set.length()));
	}

}
