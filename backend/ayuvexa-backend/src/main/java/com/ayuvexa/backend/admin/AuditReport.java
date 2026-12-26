package com.ayuvexa.backend.admin;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.ayuvexa.backend.common.Json;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Who changed what, and when. */
@Component
class AuditReport {

	/** The log only grows, so older entries are reached with a date range. */
	private static final int NEWEST = 1_000;

	private final JdbcClient jdbc;
	private final JsonMapper json;

	AuditReport(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	record Entry(long id, String user, String action, String entity, String entityId, JsonNode before, JsonNode after,
			Instant at) {
	}

	List<Entry> find(String entity, String user, LocalDate from, LocalDate to) {
		Map<String, Object> params = new HashMap<>();
		params.put("entity", Json.blankIfNull(entity).trim());
		params.put("user", Json.blankIfNull(user).trim());
		var where = new StringBuilder("WHERE (:entity = '' OR a.entity = :entity) AND (:user = '' OR lower(u.username) = lower(:user))");
		if (from != null) {
			where.append(" AND a.at >= :from::date::timestamp AT TIME ZONE 'Asia/Kolkata'");
			params.put("from", from);
		}
		if (to != null) {
			where.append(" AND a.at < (:to::date + 1)::timestamp AT TIME ZONE 'Asia/Kolkata'");
			params.put("to", to);
		}
		return jdbc.sql("SELECT a.*, u.username FROM audit_log a JOIN users u ON u.id = a.user_id " + where
				+ " ORDER BY a.id DESC LIMIT " + NEWEST).params(params).query(this::map).list();
	}

	private Entry map(ResultSet row, int n) throws SQLException {
		return new Entry(row.getLong("id"), row.getString("username"), row.getString("action"), row.getString("entity"),
				row.getString("entity_ref"), read(row.getString("before_data")), read(row.getString("after_data")),
				row.getTimestamp("at").toInstant());
	}

	private JsonNode read(String text) {
		return text == null ? null : json.readTree(text);
	}

}
