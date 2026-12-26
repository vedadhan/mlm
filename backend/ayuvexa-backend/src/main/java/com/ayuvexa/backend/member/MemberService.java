package com.ayuvexa.backend.member;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.MemberLogins;
import com.ayuvexa.backend.auth.MemberLogins.Credentials;
import com.ayuvexa.backend.auth.MemberLogins.LoginInput;
import com.ayuvexa.backend.auth.Restrictions;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.Company;
import com.ayuvexa.backend.common.FieldEncryption;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.network.BinaryTree;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class MemberService {

	private final JdbcClient jdbc;
	private final MemberReader reader;
	private final BinaryTree tree;
	private final MemberLogins logins;
	private final FieldEncryption encryption;
	private final AuditLog audit;
	private final Clock clock;

	MemberService(JdbcClient jdbc, MemberReader reader, BinaryTree tree, MemberLogins logins,
			FieldEncryption encryption, AuditLog audit, Clock clock) {
		this.jdbc = jdbc;
		this.reader = reader;
		this.tree = tree;
		this.logins = logins;
		this.encryption = encryption;
		this.audit = audit;
		this.clock = clock;
	}

	record Created(AdminMember member, Credentials credentials) {
	}

	private record Contact(String code, String name) {
	}

	/** Creates the member, their place in the tree, their wallets and their login, or nothing at all. */
	@Transactional
	Created create(CurrentUser admin, ProfileInput input, LoginInput login) {
		if (input == null) {
			throw ApiException.invalid("Enter the member's details");
		}
		var rules = new MemberRules(clock);
		ProfileInput profile = rules.clean(input);
		rules.require("name", profile.name(), "Enter the full name");
		rules.require("email", profile.email(), "Enter a valid email address");
		rules.require("mobile", profile.mobile(), "Enter a valid 10-digit mobile number");
		rules.requirePosition(profile.position());
		rules.throwIfInvalid();
		var prepared = logins.prepare(login);

		tree.lock();
		Long sponsorId = sponsorId(profile.sponsorId());
		checkContact(profile, null, true);
		String side = profile.position().toUpperCase(Locale.ROOT);
		var slot = tree.findSlot(sponsorId, side);
		String code = jdbc.sql("SELECT 'AYU' || nextval('member_code_seq')").query(String.class).single();
		long id = jdbc.sql("""
				INSERT INTO members (code, name, email, mobile, sponsor_id, parent_id, position, depth, joined_at)
				VALUES (:code, :name, :email, :mobile, :sponsor, :parent, :side, :depth, now()) RETURNING id""")
			.param("code", code)
			.param("name", profile.name())
			.param("email", profile.email())
			.param("mobile", profile.mobile())
			.param("sponsor", sponsorId)
			.param("parent", slot.parentId())
			.param("side", side)
			.param("depth", slot.depth())
			.query(Long.class)
			.single();
		tree.countNewMember(id);
		saveProfile(id, code, profile);
		jdbc.sql("INSERT INTO wallets (member_id, type) VALUES (:id, 'INCOME'), (:id, 'TOPUP'), (:id, 'SHOPPING')").param("id", id).update();
		Credentials credentials = logins.save(id, code, profile.name(), profile.email(), prepared);
		AdminMember member = reader.getForAdmin(code);
		audit.record(admin, "member.create", "member", code, null, Map.of("name", profile.name(), "sponsorId",
				member.member().sponsorId(), "position", profile.position()));
		return new Created(member, credentials);
	}

	/** A member's own changes. Payouts go to the bank account, so only an administrator may change that. */
	@Transactional
	MemberView updateOwn(String code, ProfileInput input) {
		if (input.bank() != null) {
			throw ApiException.forbidden("Bank details can only be changed by the administrator");
		}
		update(code, withoutPan(input), false);
		return reader.get(code);
	}

	@Transactional
	AdminMember updateByAdmin(CurrentUser admin, String code, ProfileInput input) {
		MemberView before = reader.get(code);
		update(before.id(), input, true);
		AdminMember after = reader.getForAdmin(before.id());
		var was = auditable(before);
		var is = auditable(after.member());
		is.entrySet().removeIf(entry -> entry.getValue().equals(was.get(entry.getKey())));
		was.keySet().retainAll(is.keySet());
		audit.record(admin, "member.update", "member", before.id(), was, is);
		return after;
	}

	@Transactional
	Credentials resetPassword(CurrentUser admin, String code, LoginInput login) {
		MemberView member = reader.get(code);
		var prepared = logins.prepare(login);
		Credentials credentials = logins.save(lock(member.id()), member.id(), member.name(), member.email(), prepared);
		audit.record(admin, "member.password", "member", member.id(), null,
				Map.of("mustChangePassword", credentials.mustChangePassword()));
		return credentials;
	}

	@Transactional
	AdminMember restrict(CurrentUser admin, String code, Restrictions restrictions) {
		long id = lock(code);
		MemberView before = reader.get(code);
		jdbc.sql("""
				UPDATE members SET block_login = :login, block_payout = :payout, block_withdrawal = :withdrawal
				WHERE id = :id""")
			.param("login", restrictions.login())
			.param("payout", restrictions.payout())
			.param("withdrawal", restrictions.withdrawal())
			.param("id", id)
			.update();
		if (restrictions.login()) {
			logins.endSessions(id);
		}
		audit.record(admin, "member.restrict", "member", code, before.restrictions(), restrictions);
		return reader.getForAdmin(code);
	}

	/** Changes the status only: no package, BV or payment. */
	@Transactional
	AdminMember setStatus(CurrentUser admin, String code, String status) {
		if (!List.of("active", "inactive").contains(status == null ? "" : status)) {
			throw ApiException.invalid("Unknown member status");
		}
		long id = lock(code);
		MemberView before = reader.get(code);
		jdbc.sql("""
				UPDATE members SET status = upper(:status),
				  activated_at = CASE WHEN :status = 'active' THEN COALESCE(activated_at, now()) ELSE activated_at END
				WHERE id = :id""").param("status", status).param("id", id).update();
		audit.record(admin, "member.status", "member", code, Map.of("status", before.status()), Map.of("status", status));
		return reader.getForAdmin(code);
	}

	/** Null for the company, which is what an empty sponsor means. */
	Long sponsorId(String code) {
		if (code == null || code.isBlank() || code.equals(Company.ID)) {
			return null;
		}
		return reader.findId(code).orElseThrow(() -> ApiException.invalid("Sponsor ID " + code + " was not found"));
	}

	private long lock(String code) {
		return jdbc.sql("SELECT id FROM members WHERE code = :code FOR UPDATE").param("code", code).query(Long.class)
			.optional().orElseThrow(() -> ApiException.notFound("Member not found"));
	}

	private void update(String code, ProfileInput input, boolean byAdmin) {
		var rules = new MemberRules(clock);
		ProfileInput profile = rules.clean(input);
		rules.throwIfInvalid();
		long id = lock(code);
		checkContact(profile, id, byAdmin);
		saveProfile(id, code, profile);
		// Shown to the administrator for logins; the member record is what the application reads
		jdbc.sql("UPDATE users u SET display_name = m.name, email = m.email FROM members m WHERE m.id = :id AND u.member_id = m.id")
			.param("id", id).update();
	}

	/** @param showOwner tells an administrator, but not a member, who already uses the address or number */
	private void checkContact(ProfileInput profile, Long exceptId, boolean showOwner) {
		jdbc.sql("""
				SELECT code, name FROM members
				WHERE (email = :email OR mobile = :mobile) AND id <> :except LIMIT 1""")
			.param("email", profile.email() == null ? "" : profile.email())
			.param("mobile", profile.mobile() == null ? "" : profile.mobile())
			.param("except", exceptId == null ? -1 : exceptId)
			.query(Contact.class)
			.optional()
			.ifPresent(clash -> {
				throw ApiException.invalid(showOwner
						? "Email or mobile is already used by %s (%s)".formatted(clash.name(), clash.code())
						: "This email or mobile number is already in use");
			});
	}

	private void saveProfile(long id, String code, ProfileInput p) {
		var nominee = p.nominee() == null ? new ProfileInput.NomineeInput(null, null) : p.nominee();
		jdbc.sql("""
				UPDATE members SET
				  name = COALESCE(:name, name), email = COALESCE(:email, email), mobile = COALESCE(:mobile, mobile),
				  dob = COALESCE(:dob::date, dob), gender = COALESCE(:gender, gender),
				  father_name = COALESCE(:fatherName, father_name), alt_phone = COALESCE(:altPhone, alt_phone),
				  address = COALESCE(:address, address), city = COALESCE(:city, city), state = COALESCE(:state, state),
				  pincode = COALESCE(:pincode, pincode),
				  pan_encrypted = CASE WHEN :panSent THEN :pan::bytea ELSE pan_encrypted END,
				  nominee_name = COALESCE(:nomineeName, nominee_name),
				  nominee_relation = COALESCE(:nomineeRelation, nominee_relation)
				WHERE id = :id""")
			.param("name", p.name())
			.param("email", p.email())
			.param("mobile", p.mobile())
			.param("dob", p.dob())
			.param("gender", p.gender())
			.param("fatherName", p.fatherName())
			.param("altPhone", p.altPhone())
			.param("address", p.address())
			.param("city", p.city())
			.param("state", p.state())
			.param("pincode", p.pincode())
			.param("panSent", p.pan() != null)
			.param("pan", encryption.encrypt(p.pan(), "pan:" + code))
			.param("nomineeName", nominee.name())
			.param("nomineeRelation", nominee.relation())
			.param("id", id)
			.update();
		if (p.bank() != null) {
			saveBank(id, code, p.bank());
		}
	}

	private void saveBank(long id, String code, ProfileInput.BankInput bank) {
		String number = bank.accountNumber();
		jdbc.sql("""
				INSERT INTO member_bank_accounts AS b
				  (member_id, account_name, account_encrypted, account_last4, account_type, ifsc, bank_name, branch)
				VALUES (:id, :name, :number::bytea, :last4, NULLIF(:type, ''), :ifsc, :bankName, :branch)
				ON CONFLICT (member_id) DO UPDATE SET
				  account_name = COALESCE(EXCLUDED.account_name, b.account_name),
				  account_encrypted = CASE WHEN :numberSent THEN EXCLUDED.account_encrypted ELSE b.account_encrypted END,
				  account_last4 = CASE WHEN :numberSent THEN EXCLUDED.account_last4 ELSE b.account_last4 END,
				  account_type = COALESCE(EXCLUDED.account_type, b.account_type),
				  ifsc = COALESCE(EXCLUDED.ifsc, b.ifsc),
				  bank_name = COALESCE(EXCLUDED.bank_name, b.bank_name),
				  branch = COALESCE(EXCLUDED.branch, b.branch)""")
			.param("id", id)
			.param("name", bank.accountName())
			.param("number", encryption.encrypt(number, "bank:" + code))
			.param("last4", number == null || number.isEmpty() ? null : number.substring(number.length() - 4))
			.param("type", bank.accountType())
			.param("ifsc", bank.ifsc())
			.param("bankName", bank.bankName())
			.param("branch", bank.branch())
			.param("numberSent", number != null)
			.update();
	}

	private static ProfileInput withoutPan(ProfileInput p) {
		return new ProfileInput(p.name(), p.email(), p.mobile(), p.dob(), p.gender(), p.fatherName(), p.altPhone(),
				p.address(), p.city(), p.state(), p.pincode(), null, null, null, null, p.nominee());
	}

	private static Map<String, Object> auditable(MemberView m) {
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("name", m.name());
		values.put("email", m.email());
		values.put("mobile", m.mobile());
		values.put("dob", String.valueOf(m.dob()));
		values.put("gender", m.gender());
		values.put("fatherName", m.fatherName());
		values.put("altPhone", m.altPhone());
		values.put("address", m.address());
		values.put("city", m.city());
		values.put("state", m.state());
		values.put("pincode", m.pincode());
		values.put("pan", masked(m.pan()));
		values.put("nominee", m.nominee());
		values.put("bank", new MemberView.Bank(m.bank().accountName(), masked(m.bank().accountNumber()),
				m.bank().accountType(), m.bank().ifsc(), m.bank().bankName(), m.bank().branch()));
		return values;
	}

	private static String masked(String value) {
		return value.length() <= 4 ? value : "*".repeat(value.length() - 4) + value.substring(value.length() - 4);
	}

}
