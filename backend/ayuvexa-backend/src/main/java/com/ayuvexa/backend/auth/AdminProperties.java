package com.ayuvexa.backend.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.admin")
record AdminProperties(String username, String password, String email) {
}
