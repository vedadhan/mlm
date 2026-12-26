package com.ayuvexa.backend.member;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/** A member with the state of their login; never the password itself. */
public record AdminMember(@JsonUnwrapped MemberView member, boolean hasLogin, boolean mustChangePassword,
		Instant loginIssuedAt) {
}
