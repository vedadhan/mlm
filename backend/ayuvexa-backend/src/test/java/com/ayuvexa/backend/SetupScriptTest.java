package com.ayuvexa.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.stream.Collectors;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * {@code database/setup_database.sql} is all migrations in one file, for setting up a server by hand. This test
 * fails when a migration is added without updating it. To write it again:
 * {@code mvn test -Dtest=SetupScriptTest -Dsetup.write=true}
 */
class SetupScriptTest {

	private static final Path SCRIPT = Path.of("database/setup_database.sql");
	private static final Path MIGRATIONS = Path.of("src/main/resources/db/migration");

	private static final String HEADER = """
			-- Ayuvexa Lifecare: the complete database in one file, for an EMPTY PostgreSQL 16 database.
			-- Generated from src/main/resources/db/migration by SetupScriptTest. Do not edit it; see database/README.md.
			--
			-- Run it as the user the application signs in with (DB_USERNAME), so that the user owns the tables:
			--   psql -v ON_ERROR_STOP=1 -h HOST -U DB_USERNAME -d mlm -f setup_database.sql
			-- It contains no demo data and no logins. Everything is undone if any statement fails.

			BEGIN;

			DO $$
			BEGIN
			  IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = current_schema()) THEN
			    RAISE EXCEPTION 'This database already has tables. The script only sets up an empty database.';
			  END IF;
			END $$;
			""";

	private static final String HISTORY = """

			-- ==================== Flyway's own record ====================
			-- Tells the application that these migrations have run. Without it the application would not start.
			CREATE TABLE flyway_schema_history (
			  installed_rank INT NOT NULL,
			  version VARCHAR(50),
			  description VARCHAR(200) NOT NULL,
			  type VARCHAR(20) NOT NULL,
			  script VARCHAR(1000) NOT NULL,
			  checksum INTEGER,
			  installed_by VARCHAR(100) NOT NULL,
			  installed_on TIMESTAMP NOT NULL DEFAULT now(),
			  execution_time INTEGER NOT NULL,
			  success BOOLEAN NOT NULL,
			  CONSTRAINT flyway_schema_history_pk PRIMARY KEY (installed_rank)
			);
			CREATE INDEX flyway_schema_history_s_idx ON flyway_schema_history (success);
			INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success) VALUES
			""";

	/** Everything that makes up the structure, one line each. */
	private static final String STRUCTURE = """
			SELECT 'column ' || table_name || '.' || ordinal_position || ' ' || column_name || ' ' || data_type || ' '
			       || COALESCE(character_maximum_length, numeric_precision, 0) || ' ' || COALESCE(numeric_scale, 0) || ' '
			       || is_nullable || ' ' || COALESCE(column_default, '') || ' ' || is_identity
			FROM information_schema.columns WHERE table_schema = 'public'
			UNION ALL SELECT 'index ' || indexdef FROM pg_indexes WHERE schemaname = 'public'
			UNION ALL SELECT 'constraint ' || conrelid::regclass || ' ' || conname || ' ' || pg_get_constraintdef(oid)
			FROM pg_constraint WHERE connamespace = 'public'::regnamespace
			UNION ALL SELECT 'trigger ' || pg_get_triggerdef(oid) FROM pg_trigger WHERE NOT tgisinternal
			UNION ALL SELECT 'function ' || replace(pg_get_functiondef(oid), chr(13), '') FROM pg_proc WHERE pronamespace = 'public'::regnamespace
			UNION ALL SELECT 'sequence ' || sequencename || ' ' || start_value || ' ' || COALESCE(last_value, 0)
			FROM pg_sequences WHERE schemaname = 'public'
			ORDER BY 1""";

	private static DriverManagerDataSource migrated;

	@BeforeAll
	static void migrateAndWrite() throws IOException {
		migrated = database();
		Flyway.configure().dataSource(migrated).locations("classpath:db/migration").load().migrate();
		if (Boolean.getBoolean("setup.write")) {
			Files.createDirectories(SCRIPT.getParent());
			Files.writeString(SCRIPT, expected());
		}
	}

	@Test
	void containsEveryMigration() throws IOException {
		assertThat(read(SCRIPT)).as("run with -Dsetup.write=true").isEqualTo(expected());
	}

	@Test
	void buildsTheSameDatabaseAndTheApplicationStartsOnIt() throws Exception {
		var database = database();
		run(database, read(SCRIPT));

		assertThat(rows(database, STRUCTURE)).isNotEmpty().isEqualTo(rows(migrated, STRUCTURE));
		for (String table : rows(migrated, "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' ORDER BY 1")) {
			String content = "SELECT (to_jsonb(t) - '{created_at,updated_at,installed_on,execution_time}'::text[])::text FROM " + table + " t ORDER BY 1";
			assertThat(rows(database, content)).as(table).isEqualTo(rows(migrated, content));
		}
		var flyway = Flyway.configure().dataSource(database).locations("classpath:db/migration").load();
		assertThat(flyway.validateWithResult().validationSuccessful).isTrue();
		assertThat(flyway.migrate().migrationsExecuted).as("nothing left to run").isZero();

		new SpringApplicationBuilder(AyuvexaApplication.class).run("--server.port=0", "--DB_URL=" + database.getUrl(),
				"--DB_USERNAME=postgres", "--DB_PASSWORD=postgres", "--FILES_DIR=target/test-files", "--JOBS_TRIGGER=http",
				"--JOBS_OIDC_AUDIENCE=https://mlm.test", "--JOBS_SERVICE_ACCOUNT=jobs@mlm.test",
				"--JWT_SECRET=a-production-like-secret-of-enough-length", "--DATA_ENCRYPTION_KEY=" + ProductionStartTest.KEY,
				"--ADMIN_USERNAME=boss", "--ADMIN_PASSWORD=long-enough-1").close();
		assertThat(rows(database, "SELECT username FROM users")).containsExactly("BOSS");
	}

	@Test
	void leavesADatabaseWithTablesAlone() {
		assertThatThrownBy(() -> run(migrated, read(SCRIPT))).hasMessageContaining("already has tables");
	}

	private static String expected() throws IOException {
		var script = new StringBuilder(HEADER);
		for (String file : rows(migrated, "SELECT script FROM flyway_schema_history ORDER BY installed_rank")) {
			script.append("\n-- ==================== ").append(file).append(" ====================\n")
				.append(read(MIGRATIONS.resolve(file)).strip()).append('\n');
		}
		return script.append(HISTORY)
			.append(rows(migrated, """
					SELECT format('  (%s, %L, %L, %L, %L, %s, current_user, 0, TRUE)', installed_rank, version, description, type, script, checksum)
					FROM flyway_schema_history ORDER BY installed_rank""").stream().collect(Collectors.joining(",\n", "", ";\n")))
			.append("\nCOMMIT;\n").toString();
	}

	private static String read(Path file) throws IOException {
		return Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n");
	}

	private static DriverManagerDataSource database() {
		return new DriverManagerDataSource(TestDatabase.newDatabase(), "postgres", "postgres");
	}

	private static void run(DriverManagerDataSource database, String sql) throws SQLException {
		try (Connection connection = database.getConnection(); var statement = connection.createStatement()) {
			statement.execute(sql);
		}
	}

	private static List<String> rows(DriverManagerDataSource database, String sql) {
		return JdbcClient.create(database).sql(sql).query(String.class).list();
	}

}
