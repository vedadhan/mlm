package com.ayuvexa.backend.support;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Complaints and suggestions from members. */
@Service
class Tickets {

	private static final String SELECT = """
			SELECT t.*, m.code AS member_code, m.name AS member_name, m.mobile, m.email
			FROM support_tickets t JOIN members m ON m.id = t.member_id
			""";

	private final JdbcClient jdbc;
	private final AuditLog audit;

	Tickets(JdbcClient jdbc, AuditLog audit) {
		this.jdbc = jdbc;
		this.audit = audit;
	}

	/** @param mobile and the email: only for administrators */
	record Ticket(String id, String memberId, String memberName, String kind, String subject, String message,
			Instant createdAt, String status, String reply,
			@JsonInclude(JsonInclude.Include.NON_NULL) String mobile, @JsonInclude(JsonInclude.Include.NON_NULL) String email) {
	}

	record TicketInput(String kind, String subject, String message) {
	}

	List<Ticket> of(String memberCode) {
		return jdbc.sql(SELECT + "WHERE m.code = :code ORDER BY t.id DESC").param("code", memberCode)
			.query((row, n) -> map(row, false)).list();
	}

	List<Ticket> all(String kind, String status) {
		return jdbc.sql(SELECT + """
				WHERE (:kind = '' OR lower(t.kind) = :kind) AND (:status = '' OR lower(t.status) = :status) ORDER BY t.id DESC""")
			.param("kind", Json.blankIfNull(kind)).param("status", Json.blankIfNull(status))
			.query((row, n) -> map(row, true)).list();
	}

	@Transactional
	Ticket create(String memberCode, TicketInput input) {
		String kind = Json.blankIfNull(input.kind());
		if (!kind.equals("complaint") && !kind.equals("suggestion")) {
			throw ApiException.invalid("Select complaint or suggestion");
		}
		String subject = SupportText.subject(input.subject());
		String message = SupportText.body(input.message(), "message");
		if (subject.isEmpty() || message.isEmpty()) {
			throw ApiException.invalid("Enter a subject and a message");
		}
		return find(false, jdbc.sql("""
				INSERT INTO support_tickets (code, member_id, kind, subject, message)
				SELECT 'TKT' || nextval('ticket_code_seq'), id, upper(:kind), :subject, :message FROM members WHERE code = :code
				RETURNING code""")
			.param("kind", kind)
			.param("subject", subject)
			.param("message", message)
			.param("code", memberCode)
			.query(String.class)
			.single());
	}

	/** Resolves the ticket. A second reply replaces the first. */
	@Transactional
	Ticket reply(CurrentUser admin, String code, String text) {
		String reply = SupportText.body(text, "reply");
		if (reply.isEmpty()) {
			throw ApiException.invalid("Enter a reply");
		}
		Ticket before = find(true, code);
		jdbc.sql("""
				UPDATE support_tickets SET reply = :reply, status = 'RESOLVED', replied_by = :admin, replied_at = now()
				WHERE code = :code""")
			.param("reply", reply).param("admin", admin.userId()).param("code", code).update();
		audit.record(admin, "ticket.reply", "ticket", code,
				Map.of("status", before.status(), "reply", Json.blankIfNull(before.reply())),
				Map.of("status", "resolved", "reply", reply));
		return find(true, code);
	}

	private Ticket find(boolean forAdmin, String code) {
		return jdbc.sql(SELECT + "WHERE t.code = :code").param("code", code)
			.query((row, n) -> map(row, forAdmin)).optional()
			.orElseThrow(() -> ApiException.notFound("Ticket not found"));
	}

	private static Ticket map(ResultSet row, boolean forAdmin) throws SQLException {
		return new Ticket(row.getString("code"), row.getString("member_code"), row.getString("member_name"),
				Json.lower(row.getString("kind")), row.getString("subject"), row.getString("message"),
				row.getTimestamp("created_at").toInstant(), Json.lower(row.getString("status")), row.getString("reply"),
				forAdmin ? row.getString("mobile") : null, forAdmin ? row.getString("email") : null);
	}

}
