package com.ayuvexa.backend.mock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.json.JsonMapper;

/**
 * Answers the API from the files in {@code resources/mock} instead of the database, while {@code app.mock-data} is
 * true. It needs the "local" profile, which refuses to start in production.
 */
@Configuration
@ConditionalOnBooleanProperty("app.mock-data")
class MockConfig implements WebMvcConfigurer {

	/** After the access rules, which have order 0: roles and permissions work as they do with real data. */
	private static final int AFTER_ACCESS_RULES = 10;

	private final JsonMapper json;

	MockConfig(Environment environment, JsonMapper json) {
		if (!environment.acceptsProfiles(Profiles.of("local"))) {
			throw new IllegalStateException("MOCK_DATA works only with the \"local\" profile");
		}
		this.json = json;
		Logger log = LoggerFactory.getLogger(MockConfig.class);
		log.warn("MOCK DATA IS ON: the API answers with sample data and saves nothing");
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(new MockInterceptor(new MockData(json), json)).order(AFTER_ACCESS_RULES);
	}

}
