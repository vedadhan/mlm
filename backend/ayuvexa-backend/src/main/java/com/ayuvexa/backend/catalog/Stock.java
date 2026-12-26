package com.ayuvexa.backend.catalog;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only way to change stock. Batches hold the truth; {@code products.stock} is what can still be sold.
 * Every change happens while the product rows are locked, so two people cannot buy the last item. Each change
 * to what is physically there is written to {@code stock_movements}; reserving is not a movement.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class Stock {

	static final String OPENING_BATCH = "OPENING";

	private static final String OF_ORDER = """
			(SELECT ib.batch_id, SUM(ib.qty) AS qty FROM order_item_batches ib JOIN order_items i ON i.id = ib.order_item_id
			 WHERE i.order_id = :order GROUP BY ib.batch_id)""";

	private final JdbcClient jdbc;
	private final Clock clock;

	Stock(JdbcClient jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	private record Batch(long id, int free) {
	}

	/** Always in the same order, so that two orders for the same products cannot block each other for good. */
	public void lock(Collection<Long> productIds) {
		jdbc.sql("SELECT id FROM products WHERE id IN (:ids) ORDER BY id FOR UPDATE").param("ids", productIds)
			.query(Long.class).list();
	}

	/** Holds stock for an order line, from the batch that expires first. Call {@link #lock} before. */
	public void reserve(long orderItemId, long productId, String productName, int quantity) {
		int missing = quantity;
		for (Batch batch : sellable(productId)) {
			int taken = Math.min(missing, batch.free());
			jdbc.sql("UPDATE product_batches SET reserved_qty = reserved_qty + :qty WHERE id = :id")
				.param("qty", taken).param("id", batch.id()).update();
			jdbc.sql("INSERT INTO order_item_batches (order_item_id, batch_id, qty) VALUES (:item, :batch, :qty)")
				.param("item", orderItemId).param("batch", batch.id()).param("qty", taken).update();
			missing -= taken;
			if (missing == 0) {
				refresh(productId);
				return;
			}
		}
		throw ApiException.invalid(productName + " is out of stock");
	}

	/** Goods that leave at once without an order, such as a joining kit. Call {@link #lock} before. */
	public void take(long productId, String productName, int quantity, String reference) {
		int missing = quantity;
		for (Batch batch : sellable(productId)) {
			int taken = Math.min(missing, batch.free());
			jdbc.sql("UPDATE product_batches SET available_qty = available_qty - :qty WHERE id = :id")
				.param("qty", taken).param("id", batch.id()).update();
			jdbc.sql("INSERT INTO stock_movements (batch_id, type, qty, ref) VALUES (:batch, 'SALE', :qty, :ref)")
				.param("batch", batch.id()).param("qty", -taken).param("ref", reference).update();
			missing -= taken;
			if (missing == 0) {
				refresh(productId);
				return;
			}
		}
		throw ApiException.invalid(productName + " is out of stock");
	}

	/** False if part of what was reserved has been recalled since: it must not be shipped. */
	public boolean canShip(long orderId) {
		return jdbc.sql("""
				SELECT NOT EXISTS (SELECT 1 FROM order_item_batches ib JOIN order_items i ON i.id = ib.order_item_id
				JOIN product_batches b ON b.id = ib.batch_id WHERE i.order_id = :order AND b.status = 'RECALLED')""")
			.param("order", orderId).query(Boolean.class).single();
	}

	/** The order was paid: what was reserved now leaves the stock. */
	public void sell(long orderId, String orderCode) {
		lockOrder(orderId);
		change(orderId, "available_qty = b.available_qty - o.qty, reserved_qty = b.reserved_qty - o.qty");
		moveOrder(orderId, orderCode, "SALE", -1);
	}

	/** The order was never paid. */
	public void release(long orderId) {
		lockOrder(orderId);
		change(orderId, "reserved_qty = b.reserved_qty - o.qty");
		productsOf(orderId).forEach(this::refresh);
	}

	/** A paid order was cancelled. Goods from a recalled or expired batch come back but cannot be sold again. */
	public void takeBack(long orderId, String orderCode) {
		lockOrder(orderId);
		change(orderId, "available_qty = b.available_qty + o.qty");
		moveOrder(orderId, orderCode, "RETURN", 1);
		productsOf(orderId).forEach(this::refresh);
	}

	long receive(long productId, String batchNo, LocalDate made, LocalDate expires, int quantity, BigDecimal cost,
			long userId) {
		long id = jdbc.sql("""
				INSERT INTO product_batches (product_id, batch_no, mfg_date, expiry_date, received_qty, available_qty, cost_price)
				VALUES (:product, :batch, :made, :expires, :qty, :qty, :cost) RETURNING id""")
			.param("product", productId)
			.param("batch", batchNo)
			.param("made", made)
			.param("expires", expires)
			.param("qty", quantity)
			.param("cost", cost)
			.query(Long.class)
			.single();
		move(id, "RECEIPT", quantity, null, userId);
		refresh(productId);
		return id;
	}

	void adjust(long productId, long batchId, int change, String note, long userId) {
		int updated = jdbc.sql("""
				UPDATE product_batches SET available_qty = available_qty + :change
				WHERE id = :id AND available_qty + :change >= reserved_qty""")
			.param("change", change).param("id", batchId).update();
		if (updated == 0) {
			throw ApiException.invalid("This batch does not have that many free items");
		}
		move(batchId, "ADJUSTMENT", change, note, userId);
		refresh(productId);
	}

	/** The product form edits one total: more goes to a batch without expiry, less comes from the earliest expiry. */
	void setTotal(long productId, int current, int wanted, long userId) {
		if (wanted > current) {
			Long opening = jdbc.sql("""
					SELECT id FROM product_batches
					WHERE product_id = :product AND expiry_date IS NULL AND status = 'ACTIVE' ORDER BY id LIMIT 1""")
				.param("product", productId).query(Long.class).optional().orElse(null);
			if (opening != null) {
				adjust(productId, opening, wanted - current, "Stock edited", userId);
				return;
			}
			int earlier = jdbc.sql("SELECT count(*) FROM product_batches WHERE product_id = :product AND batch_no LIKE 'OPENING%'")
				.param("product", productId).query(Integer.class).single();
			receive(productId, earlier == 0 ? OPENING_BATCH : OPENING_BATCH + "-" + (earlier + 1), null, null,
					wanted - current, null, userId);
			return;
		}
		int excess = current - wanted;
		for (Batch batch : sellable(productId)) {
			if (excess == 0) {
				return;
			}
			int taken = Math.min(excess, batch.free());
			adjust(productId, batch.id(), -taken, "Stock edited", userId);
			excess -= taken;
		}
	}

	/** Takes a batch off sale. Items held for unpaid orders stay counted until those orders are settled. */
	void withdraw(long productId, long batchId, String status, String note, Long userId) {
		int removed = jdbc.sql("SELECT available_qty - reserved_qty FROM product_batches WHERE id = :id").param("id", batchId)
			.query(Integer.class).single();
		jdbc.sql("UPDATE product_batches SET status = :status, available_qty = reserved_qty WHERE id = :id")
			.param("status", status).param("id", batchId).update();
		if (removed > 0) {
			move(batchId, status.equals("RECALLED") ? "RECALL" : "EXPIRY", -removed, note, userId);
		}
		refresh(productId);
	}

	void refresh(long productId) {
		jdbc.sql("""
				UPDATE products p SET stock = s.free, version = p.version + 1
				FROM (SELECT COALESCE(SUM(available_qty - reserved_qty), 0) AS free FROM product_batches
				      WHERE product_id = :id AND status = 'ACTIVE' AND (expiry_date IS NULL OR expiry_date > :today)) s
				WHERE p.id = :id AND p.stock <> s.free""")
			.param("id", productId).param("today", Date.valueOf(BusinessTime.today(clock))).update();
	}

	private List<Batch> sellable(long productId) {
		return jdbc.sql("""
				SELECT id, available_qty - reserved_qty AS free FROM product_batches
				WHERE product_id = :id AND status = 'ACTIVE' AND available_qty > reserved_qty
				  AND (expiry_date IS NULL OR expiry_date > :today)
				ORDER BY expiry_date NULLS LAST, id""")
			.param("id", productId).param("today", Date.valueOf(BusinessTime.today(clock))).query(Batch.class).list();
	}

	private List<Long> productsOf(long orderId) {
		return jdbc.sql("SELECT product_id FROM order_items WHERE order_id = :order ORDER BY product_id")
			.param("order", orderId).query(Long.class).list();
	}

	private void lockOrder(long orderId) {
		lock(productsOf(orderId));
	}

	private void change(long orderId, String assignment) {
		jdbc.sql("UPDATE product_batches b SET " + assignment + " FROM " + OF_ORDER + " o WHERE b.id = o.batch_id")
			.param("order", orderId).update();
	}

	private void moveOrder(long orderId, String orderCode, String type, int sign) {
		jdbc.sql("INSERT INTO stock_movements (batch_id, type, qty, ref) SELECT batch_id, :type, qty * :sign, :ref FROM "
				+ OF_ORDER + " o")
			.param("type", type).param("sign", sign).param("ref", orderCode).param("order", orderId).update();
	}

	private void move(long batchId, String type, int quantity, String note, Long userId) {
		jdbc.sql("INSERT INTO stock_movements (batch_id, type, qty, note, user_id) VALUES (:batch, :type, :qty, :note, :user)")
			.param("batch", batchId).param("type", type).param("qty", quantity).param("note", note).param("user", userId)
			.update();
	}

}
