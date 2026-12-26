package com.ayuvexa.backend.common;

import com.ayuvexa.backend.auth.CurrentUser;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.json.JsonMapper;

/** Records what administrators do. Never pass a password, PAN, full account number or document. */
@Component
public class AuditLog {

	private final JdbcClient jdbc;
	private final JsonMapper json;

	AuditLog(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	/** Joins the caller's transaction, so an action that fails leaves no record of having happened. */
	public void record(CurrentUser user, String action, String entity, String reference, Object before, Object after) {
		String ip = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes web
				? web.getRequest().getRemoteAddr() : null;
		jdbc.sql("""
				INSERT INTO audit_log (user_id, action, entity, entity_ref, before_data, after_data, ip, at)
				VALUES (:user, :action, :entity, :ref, :before::jsonb, :after::jsonb, :ip, now())""")
			.param("user", user.userId())
			.param("action", action)
			.param("entity", entity)
			.param("ref", reference)
			.param("before", before == null ? null : json.writeValueAsString(before))
			.param("after", after == null ? null : json.writeValueAsString(after))
			.param("ip", ip)
			.update();
	}

}
