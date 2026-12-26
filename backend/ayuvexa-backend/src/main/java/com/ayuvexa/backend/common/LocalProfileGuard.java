package com.ayuvexa.backend.common;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Stops the "local" profile, which creates logins with published passwords, from reaching production.
 * It runs before any other bean is created, so before Flyway touches the database.
 */
@Component
@Profile("local")
class LocalProfileGuard implements BeanFactoryPostProcessor, EnvironmentAware {

	private Environment environment;

	@Override
	public void setEnvironment(Environment environment) {
		this.environment = environment;
	}

	@Override
	public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
		// Cloud Run always sets K_SERVICE
		if (environment.acceptsProfiles(Profiles.of("prod")) || environment.containsProperty("K_SERVICE")) {
			throw new IllegalStateException("The \"local\" profile creates demo logins and must not run in production");
		}
	}

}
