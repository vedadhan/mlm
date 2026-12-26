package com.ayuvexa.backend.auth;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Administrators have no {@code restrictions} or {@code mustChangePassword}. */
@JsonInclude(JsonInclude.Include.NON_NULL)
record SessionResponse(String role, String token, UserInfo user, Restrictions restrictions,
		Boolean mustChangePassword) {

	record UserInfo(String id, String name, String email) {
	}

	static SessionResponse of(CurrentUser user, String token) {
		boolean member = user.role() == Role.ROLE_USER;
		// The frontend expects this fixed ID for every administrator
		String id = member ? user.code() : "ADMIN";
		return new SessionResponse(user.role().json(), token, new UserInfo(id, user.name(), user.email()),
				member ? user.restrictions() : null, member ? user.mustChangePassword() : null);
	}

}
