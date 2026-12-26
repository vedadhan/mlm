package com.ayuvexa.backend.activation;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;

import com.ayuvexa.backend.common.Company;
import com.ayuvexa.backend.common.Json;

/**
 * The member's sponsor, city, mobile and joining date are for the delivery report.
 * @param paidBy the member whose top-up wallet paid; null when an administrator recorded the activation
 */
record Activation(String id, String memberId, String memberName, String packageId, String packageName,
		BigDecimal amount, long bv, String mode, String paidBy, Instant activatedAt, String deliveryStatus,
		Instant deliveredAt, String sponsorId, String city, String mobile, Instant joinedAt) {

	static final String SELECT = """
			SELECT a.*, m.code AS member_code, m.name AS member_name, payer.code AS payer_code,
			       sponsor.code AS sponsor_code, m.city, m.mobile, m.joined_at
			FROM activations a JOIN members m ON m.id = a.member_id LEFT JOIN members payer ON payer.id = a.paid_by
			LEFT JOIN members sponsor ON sponsor.id = m.sponsor_id
			""";

	static Activation map(ResultSet row, int n) throws SQLException {
		String sponsor = row.getString("sponsor_code");
		Timestamp delivered = row.getTimestamp("delivered_at");
		return new Activation(row.getString("code"), row.getString("member_code"), row.getString("member_name"),
				row.getString("package_code"), row.getString("package_name"), row.getBigDecimal("amount"),
				row.getLong("bv"), row.getString("mode"), row.getString("payer_code"),
				row.getTimestamp("activated_at").toInstant(), Json.lower(row.getString("delivery_status")),
				delivered == null ? null : delivered.toInstant(), sponsor == null ? Company.ID : sponsor,
				Json.blankIfNull(row.getString("city")), row.getString("mobile"), row.getTimestamp("joined_at").toInstant());
	}

}
