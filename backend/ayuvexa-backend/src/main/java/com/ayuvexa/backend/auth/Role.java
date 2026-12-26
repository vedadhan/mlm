package com.ayuvexa.backend.auth;

public enum Role {

	ROLE_USER("member"), ROLE_ADMIN("admin");

	private final String json;

	Role(String json) {
		this.json = json;
	}

	/** The name the frontend uses. */
	public String json() {
		return json;
	}

}
