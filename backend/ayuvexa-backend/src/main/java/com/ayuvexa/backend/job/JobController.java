package com.ayuvexa.backend.job;

import com.ayuvexa.backend.auth.PublicEndpoint;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Called by Cloud Scheduler. Public only in the sense that Google's token is checked instead of a member's. */
@RestController
class JobController {

	private final Jobs jobs;
	private final JobTokens tokens;
	private final JobProperties properties;

	JobController(Jobs jobs, JobTokens tokens, JobProperties properties) {
		this.jobs = jobs;
		this.tokens = tokens;
		this.properties = properties;
	}

	@PublicEndpoint
	@PostMapping("/internal/jobs/{job}")
	ResponseEntity<Jobs.Report> run(@PathVariable String job,
			@RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
		if (!properties.trigger().equals("http")) {
			throw ApiException.notFound("Not found");
		}
		tokens.require(authorization);
		if (!jobs.exists(job)) {
			throw ApiException.notFound("Unknown job");
		}
		Jobs.Report report = jobs.run(job);
		return ResponseEntity.status(report.status().equals("failed") ? 500 : 200).body(report);
	}

}
