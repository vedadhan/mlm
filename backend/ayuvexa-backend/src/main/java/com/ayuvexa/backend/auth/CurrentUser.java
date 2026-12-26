package com.ayuvexa.backend.auth;

import java.time.Instant;
import java.util.UUID;

import com.ayuvexa.backend.common.error.ApiException;

/**
 * The signed-in user, read from the database on every request.
 * @param code the member code, or the administrator's username
 */
public record CurrentUser(long userId, Role role, String code, String name, String email, Restrictions restrictions,
		boolean mustChangePassword, UUID sessionId, Instant sessionExpiresAt) {

	public void require(Permission permission) {
		if (permission.role() != role || restrictions.revokes(permission)) {
			throw ApiException.forbidden("You do not have permission to perform this action");
		}
		if (mustChangePassword && permission != Permission.PASSWORD_CHANGE && permission != Permission.PROFILE_VIEW) {
			throw ApiException.forbidden("Change your temporary password to continue");
		}
	}

	/** Members may only touch their own records; administrators act on anyone. */
	public void requireSelf(String memberCode) {
		if (role == Role.ROLE_USER && !code.equalsIgnoreCase(memberCode)) {
			throw ApiException.forbidden("You can only access your own account");
		}
	}

	static CurrentUser of(AuthSession session) {
		User user = session.getUser();
		var member = user.getMember();
		return new CurrentUser(user.getId(), user.getRole(), user.getUsername(),
				member == null ? user.getDisplayName() : member.getName(),
				member == null ? user.getEmail() : member.getEmail(),
				member == null ? Restrictions.NONE : member.restrictions(), user.isMustChangePassword(),
				session.getId(), session.getExpiresAt());
	}

}
