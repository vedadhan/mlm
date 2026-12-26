package com.ayuvexa.backend.member;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.MemberLogins.Credentials;
import com.ayuvexa.backend.auth.MemberLogins.LoginInput;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.Company;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sign-ups from the website. They become members only when an administrator approves them. */
@Service
class JoinRequests {

	private static final String TAKEN = "This email or mobile number is already registered or awaiting approval";

	private static final String SELECT = """
			SELECT j.*, s.code AS sponsor_code, s.name AS sponsor_name, m.code AS member_code
			FROM join_requests j
			LEFT JOIN members s ON s.id = j.sponsor_id
			LEFT JOIN members m ON m.id = j.member_id
			""";

	private final JdbcClient jdbc;
	private final MemberService members;
	private final AuditLog audit;
	private final Clock clock;

	JoinRequests(JdbcClient jdbc, MemberService members, AuditLog audit, Clock clock) {
		this.jdbc = jdbc;
		this.members = members;
		this.audit = audit;
		this.clock = clock;
	}

	record JoinRequest(String id, String name, String email, String mobile, LocalDate dob, String gender, String city,
			String state, String pincode, String sponsorId, String sponsorName, String position, Instant requestedAt,
			String status, String memberId, String remark,
			@JsonInclude(JsonInclude.Include.NON_NULL) Instant reviewedAt) {
	}

	record Approved(AdminMember member, Credentials credentials, JoinRequest request) {
	}

	@Transactional
	JoinRequest submit(ProfileInput input) {
		var rules = new MemberRules(clock);
		ProfileInput p = rules.clean(input);
		rules.require("name", p.name(), "Enter the full name");
		rules.require("email", p.email(), "Enter a valid email address");
		rules.require("mobile", p.mobile(), "Enter a valid 10-digit mobile number");
		rules.require("dob", p.dob(), "Enter your date of birth");
		rules.require("gender", p.gender(), "Select a gender");
		rules.require("city", p.city(), "Enter your city");
		rules.require("state", p.state(), "Select your state");
		rules.require("pincode", p.pincode(), "Enter a valid 6-digit PIN code");
		rules.requirePosition(p.position());
		rules.throwIfInvalid();
		Long sponsorId = members.sponsorId(p.sponsorId());
		boolean member = jdbc.sql("SELECT EXISTS (SELECT 1 FROM members WHERE email = :email OR mobile = :mobile)")
			.param("email", p.email()).param("mobile", p.mobile()).query(Boolean.class).single();
		if (member) {
			throw ApiException.invalid(TAKEN);
		}
		try {
			String code = jdbc.sql("""
					INSERT INTO join_requests (code, name, email, mobile, dob, gender, city, state, pincode, sponsor_id,
					                           position, status, requested_at)
					VALUES ('JR' || nextval('join_request_code_seq'), :name, :email, :mobile, :dob, :gender, :city, :state,
					        :pincode, :sponsor, :side, 'PENDING', now()) RETURNING code""")
				.param("name", p.name())
				.param("email", p.email())
				.param("mobile", p.mobile())
				.param("dob", p.dob())
				.param("gender", p.gender())
				.param("city", p.city())
				.param("state", p.state())
				.param("pincode", p.pincode())
				.param("sponsor", sponsorId)
				.param("side", p.position().toUpperCase(Locale.ROOT))
				.query(String.class)
				.single();
			return get(code, "");
		}
		catch (DuplicateKeyException ex) {
			// The unique indexes on pending requests also stop two submissions at the same moment
			throw ApiException.invalid(TAKEN);
		}
	}

	List<JoinRequest> all() {
		return jdbc.sql(SELECT + "ORDER BY j.requested_at DESC, j.id DESC").query(JoinRequests::map).list();
	}

	@Transactional
	Approved approve(CurrentUser admin, String code, LoginInput login) {
		JoinRequest request = pending(code);
		var profile = new ProfileInput(request.name(), request.email(), request.mobile(), request.dob(),
				request.gender(), null, null, null, request.city(), request.state(), request.pincode(), null,
				request.sponsorId(), request.position(), null, null);
		var created = members.create(admin, profile, login);
		jdbc.sql("""
				UPDATE join_requests SET status = 'APPROVED', reviewed_by = :admin, reviewed_at = now(),
				  member_id = (SELECT id FROM members WHERE code = :member) WHERE code = :code""")
			.param("admin", admin.userId())
			.param("member", created.member().member().id())
			.param("code", code)
			.update();
		audit.record(admin, "join-request.approve", "join-request", code, null,
				Map.of("memberId", created.member().member().id()));
		return new Approved(created.member(), created.credentials(), get(code, ""));
	}

	@Transactional
	JoinRequest reject(CurrentUser admin, String code, String remark) {
		pending(code);
		jdbc.sql("""
				UPDATE join_requests SET status = 'REJECTED', remark = :remark, reviewed_by = :admin, reviewed_at = now()
				WHERE code = :code""")
			.param("remark", remark)
			.param("admin", admin.userId())
			.param("code", code)
			.update();
		JoinRequest rejected = get(code, "");
		audit.record(admin, "join-request.reject", "join-request", code, null, rejected);
		return rejected;
	}

	/** Locks the request, so that two administrators cannot both review it. */
	private JoinRequest pending(String code) {
		JoinRequest request = get(code, " FOR UPDATE OF j");
		if (!request.status().equals("pending")) {
			throw ApiException.conflict("This request has already been reviewed");
		}
		return request;
	}

	private JoinRequest get(String code, String lock) {
		return jdbc.sql(SELECT + "WHERE j.code = :code" + lock).param("code", code).query(JoinRequests::map).optional()
			.orElseThrow(() -> ApiException.notFound("Join request not found"));
	}

	private static JoinRequest map(ResultSet row, int n) throws SQLException {
		String sponsor = row.getString("sponsor_code");
		Timestamp reviewed = row.getTimestamp("reviewed_at");
		return new JoinRequest(row.getString("code"), row.getString("name"), row.getString("email"),
				row.getString("mobile"), row.getObject("dob", LocalDate.class), row.getString("gender"),
				row.getString("city"), row.getString("state"), row.getString("pincode"),
				sponsor == null ? Company.ID : sponsor, sponsor == null ? Company.NAME : row.getString("sponsor_name"),
				Json.lower(row.getString("position")), row.getTimestamp("requested_at").toInstant(),
				Json.lower(row.getString("status")), row.getString("member_code"), row.getString("remark"),
				reviewed == null ? null : reviewed.toInstant());
	}

}
