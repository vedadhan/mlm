package com.ayuvexa.backend.order;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class OrderReader {

	private static final String SELECT = """
			SELECT o.*, m.code AS member_code, v.invoice_no,
			       (SELECT json_agg(json_build_object('productId', p.code, 'name', i.name, 'qty', i.qty, 'dp', i.dp,
			                                          'mrp', i.mrp, 'bv', i.bv) ORDER BY i.id)::text
			        FROM order_items i JOIN products p ON p.id = i.product_id WHERE i.order_id = o.id) AS items
			FROM orders o JOIN members m ON m.id = o.member_id LEFT JOIN invoices v ON v.order_id = o.id
			""";

	private final JdbcClient jdbc;
	private final JsonMapper json;

	OrderReader(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	/** @param memberCode empty for all members; {@code status} is the website's name for it */
	record Filter(String memberCode, String status, boolean includePending, LocalDate from, LocalDate to) {
	}

	List<OrderView> list(Filter filter) {
		String status = Json.blankIfNull(filter.status()).toUpperCase(Locale.ROOT);
		return jdbc.sql(SELECT + """
				WHERE (:member = '' OR m.code = :member) AND (:status = '' OR o.status = :status)
				  AND (o.status <> 'PENDING' OR :pending)
				  AND (:from::date IS NULL OR o.placed_at >= :from::date::timestamp AT TIME ZONE 'Asia/Kolkata')
				  AND (:to::date IS NULL OR o.placed_at < (:to::date + 1)::timestamp AT TIME ZONE 'Asia/Kolkata')
				ORDER BY o.id DESC""")
			.param("member", Json.blankIfNull(filter.memberCode()).trim().toUpperCase(Locale.ROOT))
			.param("status", status.equals("PROCESSING") ? "CONFIRMED" : status)
			.param("pending", filter.includePending() || status.equals("PENDING"))
			.param("from", filter.from())
			.param("to", filter.to())
			.query(this::map)
			.list();
	}

	public OrderView get(String code) {
		return jdbc.sql(SELECT + "WHERE o.code = :code").param("code", code).query(this::map).optional()
			.orElseThrow(OrderReader::notFound);
	}

	/** Another member's order is reported as missing, so order numbers cannot be probed. */
	public OrderView own(String memberCode, String code) {
		OrderView order = get(code);
		if (!order.memberId().equals(memberCode)) {
			throw notFound();
		}
		return order;
	}

	static ApiException notFound() {
		return ApiException.notFound("Order not found");
	}

	private OrderView map(ResultSet row, int n) throws SQLException {
		String status = row.getString("status");
		return new OrderView(row.getString("code"), row.getString("member_code"), row.getString("member_name"),
				row.getTimestamp("placed_at").toInstant(),
				List.of(json.readValue(row.getString("items"), OrderView.Item[].class)), row.getBigDecimal("total_dp"),
				row.getLong("total_bv"), row.getString("payment_mode"),
				status.equals("CONFIRMED") ? "processing" : Json.lower(status), row.getString("ship_address"),
				row.getBigDecimal("total_pv"), row.getBigDecimal("payable"), row.getBigDecimal("wallet_amount"),
				row.getBigDecimal("shopping_amount"), row.getBigDecimal("gateway_amount"), Json.lower(row.getString("order_type")), row.getString("invoice_no"),
				row.getString("courier"), row.getString("tracking_no"), row.getString("cancel_reason"),
				row.getString("payment_method"), status, row.getString("customer_name"), row.getString("customer_mobile"));
	}

}
