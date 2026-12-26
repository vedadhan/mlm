package com.ayuvexa.backend;

import java.io.IOException;
import java.sql.SQLException;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * Runs the application with the "local" profile and a throwaway PostgreSQL, so nothing has to be installed:
 * {@code mvnw spring-boot:test-run}. While it runs, any database tool can look at the data on port 5433.
 * Data is lost when it stops.
 */
public class LocalServer {

	private static final int DATABASE_PORT = 5433;

	public static void main(String[] args) throws IOException, SQLException {
		// The dev tools restart would run this method again and start a second database
		System.setProperty("spring.devtools.restart.enabled", "false");
		var server = EmbeddedPostgres.builder().setPort(DATABASE_PORT).start();
		try (var connection = server.getPostgresDatabase().getConnection(); var statement = connection.createStatement()) {
			statement.execute("CREATE DATABASE mlm");
		}
		System.setProperty("spring.datasource.url", server.getJdbcUrl("postgres", "mlm"));
		System.setProperty("spring.profiles.active", "local");
		AyuvexaApplication.main(args);
	}

}
