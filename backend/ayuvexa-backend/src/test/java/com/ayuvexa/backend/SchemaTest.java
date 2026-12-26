package com.ayuvexa.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.annotation.Transactional;

// A setting of its own gives this class a database that no other test has changed
@TestPropertySource(properties = "test.database=schema")
@ApiTest
@Transactional
class SchemaTest {

	@Autowired
	JdbcClient jdbc;

	@Autowired
	javax.sql.DataSource dataSource;

	@Test
	void runsOnTheProductionMajorVersion() {
		assertThat(jdbc.sql("SHOW server_version_num").query(Integer.class).single()).isBetween(160000, 169999);
	}

	@Test
	void hasEveryTableWithTimestamps() {
		assertThat(count("""
				information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
				AND table_name <> 'flyway_schema_history'""")).isEqualTo(47);
		for (String column : List.of("created_at", "updated_at")) {
			assertThat(count("information_schema.columns WHERE table_schema = 'public' AND column_name = '" + column + "'"))
				.isEqualTo(47);
		}
	}

	@Test
	void hasTheReferenceAndDemoData() {
		assertThat(count("ranks")).isEqualTo(15);
		assertThat(count("categories")).isEqualTo(6);
		assertThat(count("activation_packages")).isEqualTo(3);
		assertThat(count("plan_settings")).isEqualTo(17);
		assertThat(count("states")).isEqualTo(32);
		assertThat(count("products")).isEqualTo(18);
	}

	@Test
	void demoStockMatchesItsBatches() {
		assertThat(count("""
				products p WHERE stock <> (SELECT COALESCE(SUM(available_qty - reserved_qty), 0)
				FROM product_batches b WHERE b.product_id = p.id)""")).isZero();
	}

	@Test
	void demoDataCanBeLoadedAgain() {
		// A separate connection, committed: Flyway repeats this file whenever it changes
		new ResourceDatabasePopulator(new ClassPathResource("db/local/R__demo_data.sql")).execute(dataSource);
		assertThat(count("products")).isEqualTo(18);
		assertThat(count("product_batches")).isEqualTo(count("stock_movements"));
		assertThat(count("wallet_entries WHERE ref = 'DEMO'")).isEqualTo(2);
		assertThat(count("users WHERE username IN ('ADMIN', 'AYU100245')")).isEqualTo(2);
	}

	@Test
	void updatedAtFollowsChanges() {
		jdbc.sql("UPDATE ranks SET updated_at = '2020-01-01', gift = 'Mug' WHERE level = 1").update();
		assertThat(count("ranks WHERE level = 1 AND updated_at > '2021-01-01'")).isEqualTo(1);
	}

	@Test
	void ledgersCannotBeEdited() {
		assertThatThrownBy(() -> jdbc.sql("UPDATE stock_movements SET qty = 1").update())
			.isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
	}

	@Test
	void ledgersCannotBeDeleted() {
		assertThatThrownBy(() -> jdbc.sql("DELETE FROM stock_movements").update())
			.isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
	}

	@Test
	void aTreeSlotHoldsOneMember() {
		addMember("AYU200001", "a@x.in", "9000000001", "AYU100245", "LEFT");
		assertThatThrownBy(() -> addMember("AYU200002", "b@x.in", "9000000002", "AYU100245", "LEFT"))
			.isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("ux_members_slot");
	}

	@Test
	void aWalletCannotGoNegative() {
		assertThatThrownBy(() -> jdbc.sql("UPDATE wallets SET balance = -1").update())
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	/** The spillover query from section 5.1, which until now had only been tried on SQLite. */
	@Test
	void spilloverFindsTheEndOfTheLeg() {
		addMember("AYU200001", "a@x.in", "9000000001", "AYU100245", "LEFT");
		addMember("AYU200002", "b@x.in", "9000000002", "AYU200001", "LEFT");
		addMember("AYU200003", "c@x.in", "9000000003", "AYU200002", "RIGHT");
		assertThat(endOfLeg("AYU100245", "LEFT")).isEqualTo("AYU200002");
		assertThat(endOfLeg("AYU100245", "RIGHT")).isEqualTo("AYU100245");
		assertThat(endOfLeg("AYU200002", "RIGHT")).isEqualTo("AYU200003");
	}

	private String endOfLeg(String sponsor, String side) {
		return jdbc.sql("""
				WITH RECURSIVE leg AS (
				  SELECT id, 0 AS steps FROM members WHERE code = :sponsor
				  UNION ALL
				  SELECT c.id, leg.steps + 1 FROM leg JOIN members c ON c.parent_id = leg.id AND c.position = :side
				)
				SELECT m.code FROM leg JOIN members m ON m.id = leg.id ORDER BY steps DESC LIMIT 1
				""").param("sponsor", sponsor).param("side", side).query(String.class).single();
	}

	private void addMember(String code, String email, String mobile, String parent, String side) {
		jdbc.sql("""
				INSERT INTO members (code, name, email, mobile, parent_id, position, joined_at)
				SELECT ?, 'Test', ?, ?, id, ?, now() FROM members WHERE code = ?
				""").params(code, email, mobile, side, parent).update();
	}

	private int count(String from) {
		return jdbc.sql("SELECT count(*) FROM " + from).query(Integer.class).single();
	}

}
