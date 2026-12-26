package com.ayuvexa.backend.auth;

import java.time.Clock;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the first administrator from the environment. Does nothing once one exists. */
@Component
class FirstAdmin implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(FirstAdmin.class);

	private final UserRepository users;
	private final PasswordEncoder passwords;
	private final AdminProperties properties;
	private final Clock clock;

	FirstAdmin(UserRepository users, PasswordEncoder passwords, AdminProperties properties, Clock clock) {
		this.users = users;
		this.passwords = passwords;
		this.properties = properties;
		this.clock = clock;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (users.existsByRole(Role.ROLE_ADMIN)) {
			return;
		}
		if (properties.username().isBlank() || properties.password().isBlank()) {
			log.warn("There is no administrator. Set ADMIN_USERNAME and ADMIN_PASSWORD and restart to create one.");
			return;
		}
		AuthService.checkNewPassword(properties.password());
		String username = properties.username().trim().toUpperCase(Locale.ROOT);
		try {
			users.save(User.admin(username, properties.email(), passwords.encode(properties.password()),
					clock.instant()));
			log.info("Created the first administrator");
		}
		catch (DataIntegrityViolationException ex) {
			log.info("Another instance created the first administrator");
		}
	}

}
