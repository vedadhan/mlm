package com.ayuvexa.backend.member;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.ayuvexa.backend.auth.Restrictions;
import com.ayuvexa.backend.common.Company;
import com.ayuvexa.backend.common.FieldEncryption;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.member.MemberView.Bank;
import com.ayuvexa.backend.member.MemberView.Document;
import com.ayuvexa.backend.member.MemberView.Kyc;
import com.ayuvexa.backend.member.MemberView.Nominee;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Loads complete member records with their sponsor, tree neighbours, bank, KYC and login state. */
@Component
public class MemberReader {

	private static final String SELECT = """
			SELECT m.*, sponsor.code AS sponsor_code, sponsor.name AS sponsor_name, parent.code AS parent_code,
			       lft.code AS left_code, rgt.code AS right_code,
			       b.account_name, b.account_encrypted, b.account_type, b.ifsc, b.bank_name, b.branch,
			       u.id AS user_id, u.must_change_password, u.password_issued_at
			FROM members m
			LEFT JOIN members sponsor ON sponsor.id = m.sponsor_id
			LEFT JOIN members parent ON parent.id = m.parent_id
			LEFT JOIN members lft ON lft.parent_id = m.id AND lft.position = 'LEFT'
			LEFT JOIN members rgt ON rgt.parent_id = m.id AND rgt.position = 'RIGHT'
			LEFT JOIN member_bank_accounts b ON b.member_id = m.id
			LEFT JOIN users u ON u.member_id = m.id
			""";

	private final JdbcClient jdbc;
	private final FieldEncryption encryption;

	MemberReader(JdbcClient jdbc, FieldEncryption encryption) {
		this.jdbc = jdbc;
		this.encryption = encryption;
	}

	/** Null fields do not filter. */
	public record Filter(String q, String status, String kycStatus, Boolean blocked, LocalDate from, LocalDate to) {
	}

	public MemberView get(String code) {
		return getForAdmin(code).member();
	}

	public AdminMember getForAdmin(String code) {
		return load("WHERE m.code = :code", Map.of("code", code)).stream()
			.findFirst()
			.orElseThrow(() -> ApiException.notFound("Member not found"));
	}

	/** Newest members first. */
	public List<AdminMember> find(Filter filter) {
		Map<String, Object> params = new HashMap<>();
		var where = new StringBuilder("WHERE TRUE ");
		if (filter.q() != null && !filter.q().isBlank()) {
			// strpos instead of LIKE, so % and _ in the search text are ordinary characters
			where.append("""
					 AND (strpos(lower(m.name), :q) > 0 OR strpos(lower(m.code), :q) > 0
					   OR strpos(m.email, :q) > 0 OR strpos(m.mobile, :q) > 0)""");
			params.put("q", filter.q().trim().toLowerCase(Locale.ROOT));
		}
		if (filter.status() != null) {
			where.append(" AND m.status = upper(:status)");
			params.put("status", filter.status());
		}
		if (filter.kycStatus() != null) {
			where.append(" AND m.kyc_status = upper(:kycStatus)");
			params.put("kycStatus", filter.kycStatus());
		}
		if (filter.blocked() != null) {
			where.append(" AND m.block_login = :blocked");
			params.put("blocked", filter.blocked());
		}
		if (filter.from() != null) {
			where.append(" AND m.joined_at >= :from::date::timestamp AT TIME ZONE 'Asia/Kolkata'");
			params.put("from", filter.from());
		}
		if (filter.to() != null) {
			where.append(" AND m.joined_at < (:to::date + 1)::timestamp AT TIME ZONE 'Asia/Kolkata'");
			params.put("to", filter.to());
		}
		return load(where + " ORDER BY m.joined_at DESC, m.id DESC", params);
	}

	/** Everyone who has uploaded at least one document. */
	public List<MemberView> withKyc(String status) {
		return load("""
				WHERE m.kyc_status <> 'NOT_UPLOADED' AND (:status = '' OR m.kyc_status = upper(:status))
				ORDER BY m.joined_at DESC, m.id DESC""", Map.of("status", status == null ? "" : status)).stream()
			.map(AdminMember::member)
			.toList();
	}

	/** The members who joined last, for administrators. */
	public List<MemberView> newest(int limit) {
		return load("ORDER BY m.joined_at DESC, m.id DESC LIMIT :limit", Map.of("limit", limit)).stream()
			.map(AdminMember::member)
			.toList();
	}

	/** Everyone who holds a rank. */
	public List<MemberView> ranked() {
		return load("WHERE m.rank_level > 0 ORDER BY m.joined_at DESC, m.id DESC", Map.of()).stream()
			.map(AdminMember::member)
			.toList();
	}

	/** The newest members anywhere below the given one, without personal details. */
	public List<MemberView> recentJoinees(String code, int limit) {
		return load("""
				WHERE m.id IN (
				  WITH RECURSIVE down AS (
				    SELECT c.id FROM members c JOIN members root ON root.id = c.parent_id WHERE root.code = :code
				    UNION ALL
				    SELECT c.id FROM down JOIN members c ON c.parent_id = down.id
				  )
				  SELECT id FROM down)
				ORDER BY m.joined_at DESC, m.id DESC LIMIT :limit""", Map.of("code", code, "limit", limit)).stream()
			.map(row -> row.member().forOthers())
			.toList();
	}

	private record Row(long id, AdminMember member) {
	}

	private List<AdminMember> load(String where, Map<String, ?> params) {
		List<Row> rows = jdbc.sql(SELECT + where).params(params)
			.query((row, n) -> new Row(row.getLong("id"), map(row)))
			.list();
		Map<Long, Kyc> kyc = documents(rows.stream().map(Row::id).toList());
		return rows.stream().map(row -> withKyc(row.member(), kyc.getOrDefault(row.id(), Kyc.EMPTY))).toList();
	}

	private Map<Long, Kyc> documents(Collection<Long> memberIds) {
		if (memberIds.isEmpty()) {
			return Map.of();
		}
		Map<Long, Map<String, Document>> found = new HashMap<>();
		jdbc.sql("""
				SELECT k.member_id, k.doc_type, k.status, k.remark, f.file_name,
				       COALESCE(k.reviewed_at, k.uploaded_at) AS updated_at
				FROM kyc_documents k JOIN stored_files f ON f.id = k.file_id
				WHERE k.is_current AND k.member_id = ANY(:ids)""")
			.param("ids", memberIds.toArray(Long[]::new))
			.query(row -> {
				found.computeIfAbsent(row.getLong("member_id"), id -> new HashMap<>())
					.put(row.getString("doc_type"), new Document(Json.lower(row.getString("status")),
							row.getString("file_name"), instant(row, "updated_at"), row.getString("remark")));
			});
		Map<Long, Kyc> result = new HashMap<>();
		found.forEach((id, docs) -> result.put(id, new Kyc(docs.getOrDefault("AADHAAR", Document.MISSING),
				docs.getOrDefault("PAN", Document.MISSING), docs.getOrDefault("BANK", Document.MISSING))));
		return result;
	}

	private AdminMember map(ResultSet row) throws SQLException {
		String code = row.getString("code");
		String sponsor = row.getString("sponsor_code");
		var bank = new Bank(text(row, "account_name"),
				Json.blankIfNull(encryption.decrypt(row.getBytes("account_encrypted"), "bank:" + code)),
				Json.lower(row.getString("account_type")), text(row, "ifsc"), text(row, "bank_name"),
				text(row, "branch"));
		var member = new MemberView(code, row.getString("name"), row.getString("email"), row.getString("mobile"),
				row.getObject("dob", LocalDate.class), text(row, "gender"), text(row, "father_name"),
				text(row, "alt_phone"), text(row, "address"), text(row, "city"), text(row, "state"),
				text(row, "country"), text(row, "pincode"),
				Json.blankIfNull(encryption.decrypt(row.getBytes("pan_encrypted"), "pan:" + code)),
				sponsor == null ? Company.ID : sponsor, sponsor == null ? Company.NAME : row.getString("sponsor_name"),
				Json.lower(row.getString("position")), row.getString("parent_code"), row.getString("left_code"),
				row.getString("right_code"), row.getInt("left_count"), row.getInt("right_count"),
				row.getLong("left_bv"), row.getLong("right_bv"), row.getLong("carry_forward_left_bv"),
				row.getLong("carry_forward_right_bv"), row.getLong("self_bv"), row.getBigDecimal("self_dp"),
				row.getInt("depth"), row.getInt("rank_level"), Json.lower(row.getString("status")),
				instant(row, "joined_at"), instant(row, "activated_at"),
				new Nominee(text(row, "nominee_name"), text(row, "nominee_relation")), bank, Kyc.EMPTY,
				Json.lower(row.getString("kyc_status")), new Restrictions(row.getBoolean("block_login"),
						row.getBoolean("block_payout"), row.getBoolean("block_withdrawal")),
				Photos.url(code, row.getObject("photo_file_id", Long.class)));
		boolean hasLogin = row.getObject("user_id") != null;
		return new AdminMember(member, hasLogin, row.getBoolean("must_change_password"),
				instant(row, "password_issued_at"));
	}

	private static AdminMember withKyc(AdminMember row, Kyc kyc) {
		MemberView m = row.member();
		var member = new MemberView(m.id(), m.name(), m.email(), m.mobile(), m.dob(), m.gender(), m.fatherName(),
				m.altPhone(), m.address(), m.city(), m.state(), m.country(), m.pincode(), m.pan(), m.sponsorId(),
				m.sponsorName(), m.position(), m.parentId(), m.leftId(), m.rightId(), m.leftCount(), m.rightCount(),
				m.leftBv(), m.rightBv(), m.carryForwardLeftBv(), m.carryForwardRightBv(), m.selfBv(), m.selfDp(),
				m.level(), m.rankLevel(), m.status(), m.joinedAt(), m.activatedAt(), m.nominee(), m.bank(), kyc,
				m.kycStatus(), m.restrictions(), m.photoUrl());
		return new AdminMember(member, row.hasLogin(), row.mustChangePassword(), row.loginIssuedAt());
	}

	private static String text(ResultSet row, String column) throws SQLException {
		return Json.blankIfNull(row.getString(column));
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		Timestamp value = row.getTimestamp(column);
		return value == null ? null : value.toInstant();
	}

	Optional<Long> findId(String code) {
		return jdbc.sql("SELECT id FROM members WHERE code = :code").param("code", code).query(Long.class).optional();
	}

}
