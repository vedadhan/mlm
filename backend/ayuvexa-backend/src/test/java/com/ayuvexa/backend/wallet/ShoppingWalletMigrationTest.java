package com.ayuvexa.backend.wallet;

import static org.assertj.core.api.Assertions.assertThat;

import com.ayuvexa.backend.TestDatabase;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** V14 on a database that is already in use. */
class ShoppingWalletMigrationTest {

	@Test
	void existingMembersOrdersAndSettingsAreKept() {
		var database = new DriverManagerDataSource(TestDatabase.newDatabase(), "postgres", "postgres");
		var jdbc = JdbcClient.create(database);
		Flyway.configure().dataSource(database).locations("classpath:db/migration").target("13").load().migrate();
		jdbc.sql("""
				INSERT INTO members (code, position, name, email, mobile, joined_at)
				SELECT 'M' || n, 'LEFT', 'Test', n || '@x.in', '900000000' || n, now() FROM generate_series(1, 2) AS n""").update();
		jdbc.sql("INSERT INTO wallets (member_id, type, balance) SELECT id, t, 70 FROM members, (VALUES ('INCOME'), ('TOPUP')) AS v(t)").update();
		jdbc.sql("""
				INSERT INTO orders (code, member_id, member_name, placed_at, total_mrp, total_dp, total_bv, payable, wallet_amount,
				                    gateway_amount, payment_method, payment_mode, status, ship_address)
				SELECT 'ORD1', id, name, now(), 150, 100, 50, 100, 40, 60, 'WALLET_PLUS_RAZORPAY', 'Wallet + UPI', 'DELIVERED', 'x'
				FROM members WHERE code = 'M1'""").update();
		jdbc.sql("UPDATE plan_settings SET value = '750' WHERE key = 'withdrawal.min'").update();
		jdbc.sql("UPDATE activation_packages SET pv = 7 WHERE code = 'family'").update();

		Flyway.configure().dataSource(database).locations("classpath:db/migration").load().migrate();

		assertThat(jdbc.sql("SELECT m.code || ' ' || w.type || ' ' || w.balance::int FROM wallets w JOIN members m ON m.id = w.member_id")
			.query(String.class).list()).containsExactlyInAnyOrder("M1 INCOME 70", "M1 TOPUP 70", "M1 SHOPPING 0", "M2 INCOME 70",
					"M2 TOPUP 70", "M2 SHOPPING 0");
		assertThat(jdbc.sql("SELECT shopping_amount::int FROM orders").query(Integer.class).single()).isZero();
		assertThat(jdbc.sql("SELECT value FROM plan_settings WHERE key = 'withdrawal.min'").query(String.class).single())
			.as("a value chosen by the administrator").isEqualTo("750");
		assertThat(jdbc.sql("SELECT pv::int FROM activation_packages ORDER BY amount").query(Integer.class).list()).containsExactly(100, 7, 400);
	}

}
