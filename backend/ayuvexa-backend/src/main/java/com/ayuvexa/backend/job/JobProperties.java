package com.ayuvexa.backend.job;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param trigger "http" when Cloud Scheduler calls the endpoints, "spring" when the application keeps time itself
 * @param oidcAudience and serviceAccount are what Cloud Scheduler's token must contain
 */
@ConfigurationProperties("app.jobs")
record JobProperties(String trigger, String oidcAudience, String serviceAccount, String jwksUri) {

	JobProperties {
		if (!trigger.equals("http") && !trigger.equals("spring")) {
			throw new IllegalStateException("JOBS_TRIGGER must be http or spring");
		}
		if (trigger.equals("http") && (oidcAudience.isBlank() || serviceAccount.isBlank())) {
			throw new IllegalStateException("JOBS_TRIGGER=http needs JOBS_OIDC_AUDIENCE and JOBS_SERVICE_ACCOUNT");
		}
	}

}
