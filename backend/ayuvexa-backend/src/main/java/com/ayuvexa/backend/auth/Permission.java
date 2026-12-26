package com.ayuvexa.backend.auth;

/** Same table as {@code frontend/src/config/permissions.js}; keep the two in step. */
public enum Permission {

	// Member panel
	PROFILE_VIEW("profile:view", Role.ROLE_USER),
	PROFILE_EDIT("profile:edit", Role.ROLE_USER),
	KYC_UPLOAD("kyc:upload", Role.ROLE_USER),
	PASSWORD_CHANGE("password:change", Role.ROLE_USER),
	TEAM_VIEW("team:view", Role.ROLE_USER),
	TEAM_REFER("team:refer", Role.ROLE_USER),
	INCOME_VIEW("income:view", Role.ROLE_USER),
	RANKS_VIEW("ranks:view", Role.ROLE_USER),
	WALLET_VIEW("wallet:view", Role.ROLE_USER),
	WALLET_FUND_REQUEST("wallet:fund-request", Role.ROLE_USER),
	WALLET_TRANSFER("wallet:transfer", Role.ROLE_USER),
	WALLET_WITHDRAW("wallet:withdraw", Role.ROLE_USER),
	ID_ACTIVATE("id:activate", Role.ROLE_USER),
	SHOP_ORDER("shop:order", Role.ROLE_USER),
	SUPPORT_USE("support:use", Role.ROLE_USER),

	// Admin panel
	ADMIN_DASHBOARD("admin:dashboard", Role.ROLE_ADMIN),
	MEMBERS_VIEW("members:view", Role.ROLE_ADMIN),
	MEMBERS_CREATE("members:create", Role.ROLE_ADMIN),
	MEMBERS_EDIT("members:edit", Role.ROLE_ADMIN),
	MEMBERS_CREDENTIALS("members:credentials", Role.ROLE_ADMIN),
	MEMBERS_ACCESS("members:access", Role.ROLE_ADMIN),
	JOIN_REQUESTS_REVIEW("join-requests:review", Role.ROLE_ADMIN),
	KYC_REVIEW("kyc:review", Role.ROLE_ADMIN),
	WITHDRAWALS_REVIEW("withdrawals:review", Role.ROLE_ADMIN),
	FUND_REQUESTS_REVIEW("fund-requests:review", Role.ROLE_ADMIN),
	ORDERS_MANAGE("orders:manage", Role.ROLE_ADMIN),
	PRODUCTS_MANAGE("products:manage", Role.ROLE_ADMIN),
	PAYOUTS_MANAGE("payouts:manage", Role.ROLE_ADMIN),
	RANKS_MANAGE("ranks:manage", Role.ROLE_ADMIN),
	SUPPORT_MANAGE("support:manage", Role.ROLE_ADMIN),
	GENEALOGY_VIEW("genealogy:view", Role.ROLE_ADMIN),
	ACTIVATIONS_MANAGE("activations:manage", Role.ROLE_ADMIN),
	REWARDS_MANAGE("rewards:manage", Role.ROLE_ADMIN),
	MASTERS_MANAGE("masters:manage", Role.ROLE_ADMIN),
	TRANSACTIONS_VIEW("transactions:view", Role.ROLE_ADMIN),
	ENQUIRIES_MANAGE("enquiries:manage", Role.ROLE_ADMIN);

	private final String id;
	private final Role role;

	Permission(String id, Role role) {
		this.id = id;
		this.role = role;
	}

	public String id() {
		return id;
	}

	public Role role() {
		return role;
	}

}
