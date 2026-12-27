package com.ayuvexa.backend.support;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Messages from the public contact form. */
@Service
class Enquiries {

	private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
	private static final Pattern MOBILE = Pattern.compile("[6-9]\\d{9}");

	private static final int MAX_PER_DAY = 3;

	private final JdbcClient jdbc;
	private final AuditLog audit;

	Enquiries(JdbcClient jdbc, AuditLog audit) {
		this.jdbc = jdbc;
		this.audit = audit;
	}

	record Enquiry(String id, String name, String email, String mobile, String subject, String message,
			Instant createdAt, String status, String reply) {
	}

	record EnquiryInput(String name, String email, String mobile, String subject, String message) {
	}

	@Transactional
	void send(EnquiryInput input) {
		String name = Json.blankIfNull(input.name()).trim();
		String email = Json.blankIfNull(input.email()).trim().toLowerCase(Locale.ROOT);
		String mobile = Json.blankIfNull(input.mobile()).trim();
		String subject = SupportText.subject(input.subject());
		String message = SupportText.body(input.message(), "message");
		if (name.isEmpty() || name.length() > 120) {
			throw ApiException.invalid("Enter your name");
		}
		if (email.length() > 160 || !EMAIL.matcher(email).matches()) {
			throw ApiException.invalid("Enter a valid email address");
		}
		if (!MOBILE.matcher(mobile).matches()) {
			throw ApiException.invalid("Enter a valid 10-digit mobile number");
		}
		if (message.isEmpty()) {
			throw ApiException.invalid("Enter a message");
		}
		int recent = jdbc.sql("""
				SELECT count(*) FROM enquiries
				WHERE (email = :email OR mobile = :mobile) AND created_at > now() - interval '1 day'""")
			.param("email", email).param("mobile", mobile).query(Integer.class).single();
		if (recent >= MAX_PER_DAY) {
			throw ApiException.tooManyRequests("We already have your messages and will get back to you soon.");
		}
		jdbc.sql("""
				INSERT INTO enquiries (code, name, email, mobile, subject, message)
				VALUES ('ENQ' || nextval('enquiry_code_seq'), :name, :email, :mobile, :subject, :message)""")
			.param("name", name)
			.param("email", email)
			.param("mobile", mobile)
			.param("subject", subject.isEmpty() ? "General enquiry" : subject)
			.param("message", message)
			.update();
	}

	List<Enquiry> all() {
		return jdbc.sql("SELECT * FROM enquiries ORDER BY id DESC").query(Enquiries::map).list();
	}

	/** Only a note for the office: nothing is sent to the visitor. A blank note just resolves the enquiry. */
	@Transactional
	Enquiry reply(CurrentUser admin, String code, String text) {
		String reply = SupportText.body(text, "reply");
		Enquiry before = find(code);
		jdbc.sql("UPDATE enquiries SET reply = NULLIF(:reply, ''), status = 'RESOLVED' WHERE code = :code")
			.param("reply", reply).param("code", code).update();
		audit.record(admin, "enquiry.reply", "enquiry", code,
				Map.of("status", before.status(), "reply", Json.blankIfNull(before.reply())),
				Map.of("status", "resolved", "reply", reply));
		return find(code);
	}

	private Enquiry find(String code) {
		return jdbc.sql("SELECT * FROM enquiries WHERE code = :code").param("code", code).query(Enquiries::map).optional()
			.orElseThrow(() -> ApiException.notFound("Enquiry not found"));
	}

	private static Enquiry map(ResultSet row, int n) throws SQLException {
		return new Enquiry(row.getString("code"), row.getString("name"), row.getString("email"), row.getString("mobile"),
				row.getString("subject"), row.getString("message"), row.getTimestamp("created_at").toInstant(),
				Json.lower(row.getString("status")), row.getString("reply"));
	}

}
