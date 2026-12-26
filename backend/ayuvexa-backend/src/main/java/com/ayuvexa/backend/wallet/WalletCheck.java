package com.ayuvexa.backend.wallet;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Part of the nightly job: every balance must equal the sum of its ledger. */
@Component
public class WalletCheck {

	private final JdbcClient jdbc;

	WalletCheck(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** @return how many wallets were checked */
	public int run() {
		var wrong = jdbc.sql("""
				SELECT m.code || ' ' || w.type FROM wallets w JOIN members m ON m.id = w.member_id
				LEFT JOIN wallet_entries e ON e.wallet_id = w.id GROUP BY w.id, m.code
				HAVING w.balance <> COALESCE(SUM(CASE e.type WHEN 'CREDIT' THEN e.amount ELSE -e.amount END), 0) LIMIT 20""")
			.query(String.class).list();
		if (!wrong.isEmpty()) {
			throw new IllegalStateException("Balances that do not match their ledger: " + wrong);
		}
		return jdbc.sql("SELECT count(*) FROM wallets").query(Integer.class).single();
	}

}
