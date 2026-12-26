package com.ayuvexa.backend.compensation;

import static org.assertj.core.api.Assertions.assertThat;

import com.ayuvexa.backend.TestDatabase;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** V12 has to work out, for orders that already exist, which of them count for ranks. */
class RankMigrationTest {

	@Test
	void existingOrdersCountFromTheirDelivery() {
		var database = new DriverManagerDataSource(TestDatabase.newDatabase(), "postgres", "postgres");
		var jdbc = JdbcClient.create(database);
		Flyway.configure().dataSource(database).locations("classpath:db/migration").target("11").load().migrate();
		for (String member : new String[] { "1, 'TOP', NULL, 'LEFT'", "2, 'MID', 1, 'RIGHT'", "3, 'LOW', 2, 'LEFT'" }) {
			String n = member.substring(0, 1);
			jdbc.sql("""
					INSERT INTO members (id, code, parent_id, position, name, email, mobile, joined_at) OVERRIDING SYSTEM VALUE
					SELECT v.id, v.code, v.parent::bigint, v.side, 'Test', :mail, :mobile, now() FROM (VALUES (%s)) AS v(id, code, parent, side)"""
				.formatted(member)).param("mail", n + "@x.in").param("mobile", "900000000" + n).update();
		}
		order(jdbc, "SENT", "SHIPPED", 100);
		order(jdbc, "DONE", "DELIVERED", 40);
		order(jdbc, "BACK", "CANCELLED", 7);
		entry(jdbc, "REVERSAL", "BACK", -7);
		entry(jdbc, "ACTIVATION", "KIT", 500);
		// Paid in January, delivered on 1 February in India, although it was still January in UTC
		jdbc.sql("""
				INSERT INTO order_status_history (order_id, from_status, to_status, changed_at)
				SELECT id, 'SHIPPED', 'DELIVERED', '2026-01-31T20:00:00Z' FROM orders WHERE code = 'DONE'""").update();
		jdbc.sql("INSERT INTO member_period_bv VALUES (1, 'MONTH', '2026-01-01', 0, 640), (1, 'WEEK', '2026-01-05', 0, 640)").update();

		Flyway.configure().dataSource(database).locations("classpath:db/migration").load().migrate();

		assertThat(jdbc.sql("SELECT code || ' ' || rank_self_bv || ' ' || rank_self_dp || ' ' || rank_left_bv || ' ' || rank_right_bv FROM members ORDER BY id")
			.query(String.class).list()).containsExactly("TOP 0 0.00 0 540", "MID 0 0.00 540 0", "LOW 540 20.00 0 0");
		assertThat(jdbc.sql("""
				SELECT period_type || ' ' || period_start || ' ' || left_bv || ' ' || right_bv FROM member_period_bv
				WHERE member_id = 1 ORDER BY period_type, period_start""").query(String.class).list())
			.containsExactly("MONTH 2026-01-01 0 500", "MONTH 2026-02-01 0 40", "WEEK 2026-01-05 0 640");
	}

	private static void order(JdbcClient jdbc, String code, String status, long bv) {
		jdbc.sql("""
				INSERT INTO orders (code, member_id, member_name, order_type, status, total_mrp, total_dp, total_bv, payable, wallet_amount,
				  payment_method, payment_mode, ship_address, placed_at)
				VALUES (:code, 3, 'Test', 'REPURCHASE', :status, 30, 20, :bv, 20, 20, 'WALLET', 'Wallet', 'x', '2026-01-10T06:00:00Z')""")
			.param("code", code).param("status", status).param("bv", bv).update();
		entry(jdbc, "ORDER", code, bv);
	}

	private static void entry(JdbcClient jdbc, String source, String reference, long bv) {
		jdbc.sql("""
				INSERT INTO bv_entries (member_id, source_type, source_ref, bv, dp_amount, posted_at)
				VALUES (3, :source, :ref, :bv, CASE :source WHEN 'ACTIVATION' THEN 0 ELSE 20 * sign(:bv) END, '2026-01-10T06:00:00Z')""")
			.param("source", source).param("ref", reference).param("bv", bv).update();
	}

}
