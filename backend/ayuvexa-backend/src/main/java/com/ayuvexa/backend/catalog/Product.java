package com.ayuvexa.backend.catalog;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/** @param hsnCode this and the fields after it are only sent to administrators */
public record Product(String id, String name, String category, BigDecimal mrp, BigDecimal dp, long bv, String size,
		String description, BigDecimal rating, int stock, boolean bestSeller,
		@JsonProperty("isActive") boolean isActive, String sku, BigDecimal pv, String imageUrl, String ingredients,
		String usage, String ayushLicenceNo, @JsonInclude(JsonInclude.Include.NON_NULL) String hsnCode,
		@JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal gstRate,
		@JsonInclude(JsonInclude.Include.NON_NULL) Integer reorderLevel,
		@JsonInclude(JsonInclude.Include.NON_NULL) LocalDate nextExpiry,
		@JsonInclude(JsonInclude.Include.NON_NULL) Integer version) {

	static Product forShop(ResultSet row) throws SQLException {
		return map(row, false);
	}

	static Product forAdmin(ResultSet row) throws SQLException {
		return map(row, true);
	}

	private static Product map(ResultSet row, boolean admin) throws SQLException {
		String code = row.getString("code");
		Long image = row.getObject("image_file_id", Long.class);
		return new Product(code, row.getString("name"), row.getString("category_code"), row.getBigDecimal("mrp"),
				row.getBigDecimal("dp"), row.getLong("bv"), row.getString("size"), row.getString("description"),
				row.getBigDecimal("rating"), row.getInt("stock"), row.getBoolean("best_seller"),
				row.getBoolean("is_active"), row.getString("sku"), row.getBigDecimal("pv"),
				// The number changes with the picture, so browsers can keep it for a long time
				image == null ? null : "/api/products/" + code + "/image?v=" + image, row.getString("ingredients"),
				row.getString("usage_instructions"), row.getString("ayush_licence_no"),
				admin ? row.getString("hsn_code") : null, admin ? row.getBigDecimal("gst_rate") : null,
				admin ? row.getInt("reorder_level") : null, admin ? row.getObject("next_expiry", LocalDate.class) : null,
				admin ? row.getInt("version") : null);
	}

}
