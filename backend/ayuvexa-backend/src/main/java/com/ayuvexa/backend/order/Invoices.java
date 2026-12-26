package com.ayuvexa.backend.order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;

import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.common.Company;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** GST invoices. An invoice is stored as it was issued and never recalculated. */
@Component
class Invoices {

	private static final BigDecimal HUNDRED = new BigDecimal(100);

	private final JdbcClient jdbc;
	private final JsonMapper json;
	private final Clock clock;
	private final Seller seller;

	Invoices(JdbcClient jdbc, JsonMapper json, Clock clock, @Value("${app.company.gstin}") String gstin,
			@Value("${app.company.address}") String address, @Value("${app.company.state}") String state) {
		this.jdbc = jdbc;
		this.json = json;
		this.clock = clock;
		this.seller = new Seller(Company.LEGAL_NAME, gstin, address, state);
	}

	record Seller(String name, String gstin, String address, String state) {
	}

	record Buyer(String id, String name, String address, String state) {
	}

	record Tax(BigDecimal taxable, BigDecimal cgst, BigDecimal sgst, BigDecimal igst) {
	}

	record Line(String productId, String name, String hsnCode, String batchNo, LocalDate expiryDate, int qty,
			BigDecimal rate, BigDecimal gstRate, BigDecimal taxable, BigDecimal cgst, BigDecimal sgst, BigDecimal igst,
			BigDecimal total) {
	}

	record Payment(String mode, BigDecimal wallet, BigDecimal shopping, BigDecimal razorpay) {
	}

	record Invoice(String invoiceNo, Instant issuedAt, String orderId, Seller seller, Buyer buyer, List<Line> lines,
			BigDecimal taxable, BigDecimal cgst, BigDecimal sgst, BigDecimal igst, BigDecimal total, Payment payment) {
	}

	private record OrderRow(String code, String memberCode, String memberName, String customerName, String shipAddress,
			String shipState, String paymentMode, BigDecimal walletAmount, BigDecimal shoppingAmount, BigDecimal gatewayAmount) {
	}

	private record ItemRow(String productId, String name, String hsnCode, String batches, LocalDate expiry, int qty,
			BigDecimal rate, BigDecimal gstRate) {
	}

	@Transactional(propagation = Propagation.MANDATORY)
	void issue(long orderId) {
		OrderRow order = jdbc.sql("""
				SELECT o.code, m.code AS member_code, o.member_name, o.customer_name, o.ship_address, o.ship_state,
				       o.payment_mode, o.wallet_amount, o.shopping_amount, o.gateway_amount
				FROM orders o JOIN members m ON m.id = o.member_id WHERE o.id = :id""")
			.param("id", orderId).query(OrderRow.class).single();
		String state = Json.blankIfNull(order.shipState()).isBlank() ? seller.state() : order.shipState();
		boolean sameState = state.equalsIgnoreCase(seller.state());
		List<Line> lines = jdbc.sql("""
				SELECT p.code AS product_id, i.name, i.hsn_code, i.qty, i.gst_rate,
				       CASE o.order_type WHEN 'RETAIL' THEN i.mrp ELSE i.dp END AS rate,
				       (SELECT string_agg(b.batch_no, ', ' ORDER BY b.expiry_date NULLS LAST, b.id)
				        FROM order_item_batches ib JOIN product_batches b ON b.id = ib.batch_id WHERE ib.order_item_id = i.id) AS batches,
				       (SELECT MIN(b.expiry_date)
				        FROM order_item_batches ib JOIN product_batches b ON b.id = ib.batch_id WHERE ib.order_item_id = i.id) AS expiry
				FROM order_items i JOIN orders o ON o.id = i.order_id JOIN products p ON p.id = i.product_id
				WHERE o.id = :id ORDER BY i.id""")
			.param("id", orderId).query(ItemRow.class).list().stream().map(item -> line(item, sameState)).toList();
		Instant now = clock.instant();
		var invoice = new Invoice(nextNumber(), now, order.code(), seller,
				new Buyer(order.memberCode(), order.customerName() == null ? order.memberName() : order.customerName(),
						order.shipAddress(), state),
				lines, sum(lines, Line::taxable), sum(lines, Line::cgst), sum(lines, Line::sgst), sum(lines, Line::igst),
				sum(lines, Line::total), new Payment(order.paymentMode(), order.walletAmount(),
						order.shoppingAmount(), order.gatewayAmount()));
		jdbc.sql("""
				INSERT INTO invoices (invoice_no, order_id, issued_at, taxable, cgst, sgst, igst, total, snapshot)
				VALUES (:number, :order, :issued, :taxable, :cgst, :sgst, :igst, :total, :snapshot::jsonb)""")
			.param("number", invoice.invoiceNo())
			.param("order", orderId)
			.param("issued", Timestamp.from(now))
			.param("taxable", invoice.taxable())
			.param("cgst", invoice.cgst())
			.param("sgst", invoice.sgst())
			.param("igst", invoice.igst())
			.param("total", invoice.total())
			.param("snapshot", json.writeValueAsString(invoice))
			.update();
	}

	JsonNode get(String orderCode) {
		return jdbc.sql("SELECT v.snapshot::text FROM invoices v JOIN orders o ON o.id = v.order_id WHERE o.code = :code")
			.param("code", orderCode).query(String.class).optional().map(json::readTree)
			.orElseThrow(() -> ApiException.conflict("The invoice is issued once the order is paid"));
	}

	/** The counter row stays locked until the order commits, so a failed order leaves no gap. */
	private String nextNumber() {
		String year = BusinessTime.financialYear(BusinessTime.today(clock));
		int number = jdbc.sql("""
				INSERT INTO invoice_counters (financial_year, last_number) VALUES (:year, 1)
				ON CONFLICT (financial_year) DO UPDATE SET last_number = invoice_counters.last_number + 1
				RETURNING last_number""").param("year", year).query(Integer.class).single();
		return "AYU/%s/%06d".formatted(year, number);
	}

	private static Line line(ItemRow item, boolean sameState) {
		BigDecimal total = item.rate().multiply(BigDecimal.valueOf(item.qty()));
		Tax tax = tax(total, item.gstRate(), sameState);
		return new Line(item.productId(), item.name(), item.hsnCode(), item.batches(), item.expiry(), item.qty(),
				item.rate(), item.gstRate(), tax.taxable(), tax.cgst(), tax.sgst(), tax.igst(), total);
	}

	/** Prices include GST. CGST and SGST must be equal, so half the tax is rounded and the rest is the taxable value. */
	static Tax tax(BigDecimal total, BigDecimal rate, boolean sameState) {
		BigDecimal parts = HUNDRED.add(rate).multiply(BigDecimal.valueOf(sameState ? 2 : 1));
		BigDecimal tax = total.multiply(rate).divide(parts, 2, RoundingMode.HALF_UP);
		BigDecimal zero = BigDecimal.ZERO.setScale(2);
		return sameState ? new Tax(total.subtract(tax).subtract(tax), tax, tax, zero)
				: new Tax(total.subtract(tax), zero, zero, tax);
	}

	private static BigDecimal sum(List<Line> lines, Function<Line, BigDecimal> value) {
		return lines.stream().map(value).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

}
