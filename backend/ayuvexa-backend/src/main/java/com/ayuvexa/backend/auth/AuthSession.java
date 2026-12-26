package com.ayuvexa.backend.auth;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

/** One sign-in. Revoking the row ends it on the next request, whatever the token says. */
@Entity
@Table(name = "auth_sessions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class AuthSession implements Persistable<UUID> {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private User user;

	private Instant expiresAt;

	private Instant revokedAt;

	private String ip;

	private String userAgent;

	AuthSession(User user, Instant expiresAt, String ip, String userAgent) {
		this.id = UUID.randomUUID();
		this.user = user;
		this.expiresAt = expiresAt;
		this.ip = ip;
		this.userAgent = userAgent != null && userAgent.length() > 255 ? userAgent.substring(0, 255) : userAgent;
	}

	/** Rows are only ever inserted through the entity; later changes use queries. */
	@Override
	public boolean isNew() {
		return true;
	}

}
