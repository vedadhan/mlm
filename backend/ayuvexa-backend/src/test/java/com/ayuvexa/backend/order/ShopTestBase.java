package com.ayuvexa.backend.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicInteger;

import com.ayuvexa.backend.Api;
import com.ayuvexa.backend.Api.Reply;
import com.ayuvexa.backend.wallet.WalletCheck;
import com.ayuvexa.backend.wallet.WalletLedger;
import com.ayuvexa.backend.wallet.WalletType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** A fresh member for every test, and a check that stock, wallets and BV still add up after it. */
public abstract class ShopTestBase {

	private static final AtomicInteger SEQUENCE = new AtomicInteger();

	@LocalServerPort
	int port;

	@Autowired
	protected JdbcClient jdbc;

	@Autowired
	WalletLedger ledger;

	@Autowired
	WalletCheck walletCheck;

	@Autowired
	TransactionTemplate transaction;

	protected Api api;
	protected String admin;
	protected String me;
	protected String token;

	@BeforeEach
	void signInAsNewMember() {
		api = new Api(port);
		admin = api.adminLogin("ADMIN", "12345").text("token");
		me = member("AYU100245");
		token = signIn(me);
	}

	@AfterEach
	void booksBalance() {
		walletCheck.run();
		assertNone("products that disagree with their batches", """
				SELECT p.code FROM products p LEFT JOIN product_batches b ON b.product_id = p.id AND b.status = 'ACTIVE'
				GROUP BY p.id HAVING p.stock <> COALESCE(SUM(b.available_qty - b.reserved_qty), 0)""");
		assertNone("batches that disagree with their movements", """
				SELECT b.batch_no FROM product_batches b LEFT JOIN stock_movements m ON m.batch_id = b.id
				GROUP BY b.id HAVING b.available_qty <> COALESCE(SUM(m.qty), 0)""");
		assertNone("reservations without a waiting order", """
				SELECT b.batch_no FROM product_batches b WHERE b.reserved_qty <> (
				  SELECT COALESCE(SUM(ib.qty), 0) FROM order_item_batches ib JOIN order_items i ON i.id = ib.order_item_id
				  JOIN orders o ON o.id = i.order_id WHERE ib.batch_id = b.id AND o.status = 'PENDING')""");
		assertNone("members whose own BV disagrees with the BV ledger", """
				SELECT m.code FROM members m WHERE m.self_bv <> (SELECT COALESCE(SUM(bv), 0) FROM bv_entries WHERE member_id = m.id)""");
		assertNone("members whose team BV disagrees with the BV ledger", """
				SELECT m.code FROM members m WHERE m.parent_id IS NULL AND m.left_bv + m.right_bv + m.self_bv <> (
				  WITH RECURSIVE down AS (SELECT m.id UNION ALL SELECT c.id FROM down JOIN members c ON c.parent_id = down.id)
				  SELECT COALESCE(SUM(e.bv), 0) FROM bv_entries e JOIN down ON down.id = e.member_id)""");
		assertNone("members whose rank totals disagree with delivered orders", """
				WITH counted AS (SELECT e.member_id, e.bv, e.dp_amount FROM bv_entries e
				  WHERE e.source_type IN ('ACTIVATION', 'ADJUSTMENT')
				     OR (e.source_type = 'ORDER' AND e.source_ref IN (SELECT code FROM orders WHERE status = 'DELIVERED')))
				SELECT m.code FROM members m
				WHERE m.rank_self_bv <> (SELECT COALESCE(SUM(bv), 0) FROM counted WHERE member_id = m.id)
				   OR m.rank_self_dp <> (SELECT COALESCE(SUM(dp_amount), 0) FROM counted WHERE member_id = m.id)
				   OR (m.parent_id IS NULL AND m.rank_left_bv + m.rank_right_bv + m.rank_self_bv <> (
				  WITH RECURSIVE down AS (SELECT m.id UNION ALL SELECT c.id FROM down JOIN members c ON c.parent_id = down.id)
				  SELECT COALESCE(SUM(e.bv), 0) FROM counted e JOIN down ON down.id = e.member_id))""");
	}

	private void assertNone(String what, String sql) {
		assertThat(jdbc.sql(sql).query(String.class).list()).as(what).isEmpty();
	}

	protected static int next() {
		return SEQUENCE.incrementAndGet();
	}

	protected String member(String sponsor) {
		return member(sponsor, "left");
	}

	protected String member(String sponsor, String position) {
		int n = next();
		Reply reply = api.post("/admin/members", """
				{"profile":{"name":"Buyer %d","email":"%s%d@example.com","mobile":"88%08d","position":"%s","sponsorId":"%s",
				 "address":"1 Main Road","city":"Lucknow","state":"Uttar Pradesh","pincode":"226001"},
				 "login":{"password":"Start@1234","mustChangePassword":false}}"""
			.formatted(n, getClass().getSimpleName().toLowerCase(), n, n, position, sponsor), admin);
		assertThat(reply.status()).as(reply.raw().body()).isEqualTo(201);
		String id = reply.body().at("/member/id").asString();
		// New members start active only when an order or a package activates them
		jdbc.sql("UPDATE members SET status = 'INACTIVE', activated_at = NULL WHERE code = :c").param("c", id).update();
		return id;
	}

	protected String signIn(String id) {
		return api.login(id, "Start@1234").text("token");
	}

	protected void fund(String amount) {
		long id = jdbc.sql("SELECT id FROM members WHERE code = :c").param("c", me).query(Long.class).single();
		transaction.executeWithoutResult(status -> ledger.credit(id, WalletType.INCOME, new BigDecimal(amount),
				new WalletLedger.Event("adjustment", "SHOP" + next(), "Test funds")));
	}

	/** MRP 150, DP 105 (5% GST included), 50 BV. */
	protected String product(int stock) {
		Reply reply = api.post("/admin/products", """
				{"name":"Test product %d","category":"health-care","size":"100 g","mrp":"150","dp":"105","bv":"50",
				 "stock":"%d","description":"For tests","gstRate":5,"hsnCode":"3004"}""".formatted(next(), stock), admin);
		assertThat(reply.status()).as(reply.raw().body()).isEqualTo(201);
		return reply.text("id");
	}

	protected String order(String product, int qty, String method, String more) {
		return """
				{"items":[{"productId":"%s","qty":%d}],"paymentMethod":"%s","address":"1 Main Road, Lucknow"%s}"""
			.formatted(product, qty, method, more);
	}

	protected Reply buy(String product, int qty, String method) {
		return api.post("/payments/create-order", order(product, qty, method, ""), token);
	}

	protected Reply mine(String path) {
		return api.get("/members/" + me + path, token);
	}

	protected int stock(String product) {
		return jdbc.sql("SELECT stock FROM products WHERE code = :c").param("c", product).query(Integer.class).single();
	}

	protected String balance() {
		return jdbc.sql("SELECT balance::text FROM wallets w JOIN members m ON m.id = w.member_id WHERE m.code = :c AND w.type = 'INCOME'")
			.param("c", me).query(String.class).single();
	}

	protected String memberStatus() {
		return jdbc.sql("SELECT status FROM members WHERE code = :c").param("c", me).query(String.class).single();
	}

	protected String payment(String order, String column) {
		return jdbc.sql("SELECT p." + column + "::text FROM payments p JOIN orders o ON o.id = p.order_id WHERE o.code = :c")
			.param("c", order).query((row, n) -> String.valueOf(row.getString(1))).single();
	}

	protected void timeOut(String order) {
		jdbc.sql("UPDATE orders SET payment_due_at = now() - interval '1 second' WHERE code = :c").param("c", order).update();
	}

}
