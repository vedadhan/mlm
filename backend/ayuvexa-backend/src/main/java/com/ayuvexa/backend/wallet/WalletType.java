package com.ayuvexa.backend.wallet;

public enum WalletType {

	/** Earnings: withdrawals, product orders and conversions are paid from it. */
	INCOME("wallet_txn_code_seq", "TXN"),

	/** Paid-in funds: ID activations and transfers are paid from it. */
	TOPUP("wallet_topup_code_seq", "TOP"),

	/** Part of the team bonuses: pays part of an own order. It cannot be withdrawn or transferred. */
	SHOPPING("wallet_shopping_code_seq", "SHP");

	private final String sequence;
	private final String prefix;

	WalletType(String sequence, String prefix) {
		this.sequence = sequence;
		this.prefix = prefix;
	}

	String sequence() {
		return sequence;
	}

	String prefix() {
		return prefix;
	}

}
