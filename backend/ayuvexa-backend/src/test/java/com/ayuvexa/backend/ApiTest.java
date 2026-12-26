package com.ayuvexa.backend;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

/** The whole application on a real port, with the demo data loaded. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = { "app.security.public-requests-per-minute=10000",
				// So that the timer does not run jobs in the middle of a test
				"app.jobs.trigger=http", "app.jobs.oidc-audience=https://mlm.test", "app.jobs.service-account=jobs@mlm.test" })
@ContextConfiguration(initializers = TestDatabase.class)
@ActiveProfiles("local")
public @interface ApiTest {
}
