package com.ayuvexa.backend.support;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** "Forgot password" requests, which administrators handle as support tickets. */
@Component
public class PasswordResetTickets {

	private static final String SUBJECT = "Password reset request";

	private final JdbcClient jdbc;

	PasswordResetTickets(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Repeated requests do not add tickets while one is still open. */
	public void open(long memberId) {
		jdbc.sql("""
				INSERT INTO support_tickets (code, member_id, kind, subject, message)
				SELECT 'TKT' || nextval('ticket_code_seq'), :member, 'COMPLAINT', :subject,
				       'Requested from the Forgot Password page. Please issue a new password.'
				WHERE NOT EXISTS (
				  SELECT 1 FROM support_tickets WHERE member_id = :member AND subject = :subject AND status = 'OPEN')
				""").param("member", memberId).param("subject", SUBJECT).update();
	}

}
