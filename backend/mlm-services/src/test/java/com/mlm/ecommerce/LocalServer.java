package com.mlm.ecommerce;

/**
 * Runs the application with the "local" profile and a throwaway PostgreSQL, so nothing has to be installed:
 * {@code mvnw spring-boot:test-run}. Data is lost when it stops.
 */
public class LocalServer {

	public static void main(String[] args) {
		// The dev tools restart would run this method again and start a second database
		System.setProperty("spring.devtools.restart.enabled", "false");
		System.setProperty("spring.datasource.url", TestDatabase.newDatabase());
		System.setProperty("spring.profiles.active", "local");
		MlmApplication.main(args);
	}

}
