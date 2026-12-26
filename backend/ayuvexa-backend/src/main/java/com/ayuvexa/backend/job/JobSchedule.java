package com.ayuvexa.backend.job;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableConfigurationProperties(JobProperties.class)
class JobSchedule {

	/** For local use or a server that is always on. Cloud Run stops the application between requests. */
	@Configuration
	@EnableScheduling
	@ConditionalOnProperty(name = "app.jobs.trigger", havingValue = "spring")
	static class SpringTrigger {

		private final Jobs jobs;

		SpringTrigger(Jobs jobs) {
			this.jobs = jobs;
		}

		@Scheduled(cron = "0 */5 * * * *", zone = "Asia/Kolkata")
		void payments() {
			jobs.run("payments");
		}

		@Scheduled(cron = "0 30 0 * * *", zone = "Asia/Kolkata")
		void nightly() {
			jobs.run("nightly");
		}

	}

}
