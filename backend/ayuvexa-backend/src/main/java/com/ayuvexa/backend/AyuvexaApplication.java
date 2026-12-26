package com.ayuvexa.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

// Logins live in the users table, so Spring must not generate its own default user
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class AyuvexaApplication {

	public static void main(String[] args) {
		SpringApplication.run(AyuvexaApplication.class, args);
	}

}
