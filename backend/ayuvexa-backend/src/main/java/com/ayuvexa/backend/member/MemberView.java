package com.ayuvexa.backend.member;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.ayuvexa.backend.auth.Restrictions;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * A member's full record. Only for the member and administrators; use {@link #forOthers()} elsewhere.
 * @param photoUrl null without a photo
 */
public record MemberView(String id, String name, String email, String mobile, LocalDate dob, String gender,
		String fatherName, String altPhone, String address, String city, String state, String country, String pincode,
		String pan, String sponsorId, String sponsorName, String position, String parentId, String leftId,
		String rightId, int leftCount, int rightCount, long leftBv, long rightBv, long carryForwardLeftBv,
		long carryForwardRightBv, long selfBv, BigDecimal selfDp, int level, int rankLevel, String status,
		Instant joinedAt, Instant activatedAt, Nominee nominee, Bank bank, Kyc kyc, String kycStatus,
		Restrictions restrictions, String photoUrl) {

	public record Nominee(String name, String relation) {
	}

	public record Bank(String accountName, String accountNumber, String accountType, String ifsc, String bankName,
			String branch) {

		static final Bank EMPTY = new Bank("", "", null, "", "", "");

	}

	public record Kyc(Document aadhaar, Document pan, Document bank) {

		static final Kyc EMPTY = new Kyc(Document.MISSING, Document.MISSING, Document.MISSING);

	}

	public record Document(String status, String fileName, Instant updatedAt,
			@JsonInclude(JsonInclude.Include.NON_NULL) String remark) {

		static final Document MISSING = new Document("not_uploaded", null, null, null);

	}

	/** The same shape with everything personal removed, for other members of the team. */
	public MemberView forOthers() {
		return new MemberView(id, name, "", mobile, null, gender, "", "", "", city, state, country, "", "", sponsorId,
				sponsorName, position, parentId, leftId, rightId, leftCount, rightCount, leftBv, rightBv,
				carryForwardLeftBv, carryForwardRightBv, selfBv, selfDp, level, rankLevel, status, joinedAt, activatedAt,
				new Nominee("", ""), Bank.EMPTY, Kyc.EMPTY, "not_uploaded", Restrictions.NONE, null);
	}

}
