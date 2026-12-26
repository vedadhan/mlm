package com.mlm.ecommerce.activation;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;

import com.mlm.ecommerce.common.Json;

/** @param paidBy the member whose top-up wallet paid; null when an administrator recorded the activation */
record Activation(String id, String memberId, String memberName, String packageId, String packageName,
		BigDecimal amount, long bv, String mode, String paidBy, Instant activatedAt, String deliveryStatus,
		Instant deliveredAt) {

	static final String SELECT = """
			SELECT a.*, m.code AS member_code, m.name AS member_name, payer.code AS payer_code
			FROM activations a JOIN members m ON m.id = a.member_id LEFT JOIN members payer ON payer.id = a.paid_by
			""";

	static Activation map(ResultSet row, int n) throws SQLException {
		Timestamp delivered = row.getTimestamp("delivered_at");
		return new Activation(row.getString("code"), row.getString("member_code"), row.getString("member_name"),
				row.getString("package_code"), row.getString("package_name"), row.getBigDecimal("amount"),
				row.getLong("bv"), row.getString("mode"), row.getString("payer_code"),
				row.getTimestamp("activated_at").toInstant(), Json.lower(row.getString("delivery_status")),
				delivered == null ? null : delivered.toInstant());
	}

}
