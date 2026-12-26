package com.ayuvexa.backend.auth;

/** What an administrator has blocked for a member. {@code true} means blocked. */
public record Restrictions(boolean login, boolean payout, boolean withdrawal) {

	public static final Restrictions NONE = new Restrictions(false, false, false);

	boolean revokes(Permission permission) {
		return switch (permission) {
			case INCOME_VIEW -> payout;
			case WALLET_WITHDRAW, WALLET_TRANSFER -> withdrawal;
			default -> false;
		};
	}

}
