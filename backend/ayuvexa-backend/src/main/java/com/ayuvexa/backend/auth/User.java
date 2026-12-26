package com.ayuvexa.backend.auth;

import java.time.Instant;

import com.ayuvexa.backend.member.Member;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;

/** A login. Members sign in with their member code; administrators have no member record. */
@Entity
@Table(name = "users")
@DynamicUpdate // the failed-login columns are changed by queries and must not be overwritten with old values
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String username;

	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id")
	private Member member;

	private String displayName;

	private String email;

	private String passwordHash;

	@Enumerated(EnumType.STRING)
	private Role role;

	private boolean mustChangePassword;

	private Instant passwordIssuedAt;

	private int failedAttempts;

	private Instant lockedUntil;

	static User admin(String username, String email, String passwordHash, Instant now) {
		User user = new User();
		user.username = username;
		user.displayName = "Administrator";
		user.email = email;
		user.role = Role.ROLE_ADMIN;
		user.changePassword(passwordHash, false, now);
		return user;
	}

	static User member(Member member, String username, String name, String email) {
		User user = new User();
		user.username = username;
		user.member = member;
		user.displayName = name;
		user.email = email;
		user.role = Role.ROLE_USER;
		return user;
	}

	void changePassword(String passwordHash, boolean mustChange, Instant now) {
		this.passwordHash = passwordHash;
		this.mustChangePassword = mustChange;
		this.passwordIssuedAt = now;
	}

}
