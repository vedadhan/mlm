package com.ayuvexa.backend.order;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.catalog.Stock;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.compensation.PlanSettings;
import com.ayuvexa.backend.compensation.SaleIncomes;
import com.ayuvexa.backend.network.BvLedger;
import com.ayuvexa.backend.wallet.WalletLedger;
import com.ayuvexa.backend.wallet.WalletType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every change of an order's status. Each method locks the order first, so that a payment, its webhook, a
 * cancellation and the expiry job can arrive together and only one of them takes effect. After the order,
 * locks are always taken in the same sequence: products, wallets, tree.
 */
@Service
public class OrderLifecycle {

	private static final Logger log = LoggerFactory.getLogger(OrderLifecycle.class);

	/** @param method CARD, UPI, NETBANKING or null; @param confirmedBy VERIFY, WEBHOOK or POLL */
	public record PaidOnline(String paymentId, String signature, String method, String confirmedBy) {
	}

	public enum Outcome {

		CONFIRMED,
		/** Nothing to do: a repeat of something that was already handled. */
		ALREADY_CONFIRMED,
		/** The order could not go ahead. The money is marked for refund. */
		REFUNDED

	}

	private record Order(long id, String code, long memberId, String status, BigDecimal totalDp, long totalBv,
			BigDecimal totalPv, BigDecimal walletAmount, BigDecimal shoppingAmount, String paymentMethod, boolean activatedMember) {
	}

	private final JdbcClient jdbc;
	private final Stock stock;
	private final WalletLedger wallets;
	private final BvLedger bv;
	private final SaleIncomes incomes;
	private final Invoices invoices;
	private final PlanSettings settings;
	private final AuditLog audit;

	OrderLifecycle(JdbcClient jdbc, Stock stock, WalletLedger wallets, BvLedger bv, SaleIncomes incomes,
			Invoices invoices, PlanSettings settings, AuditLog audit) {
		this.jdbc = jdbc;
		this.stock = stock;
		this.wallets = wallets;
		this.bv = bv;
		this.incomes = incomes;
		this.invoices = invoices;
		this.settings = settings;
		this.audit = audit;
	}

	/** Shared by verify, the webhook and the expiry job. @param paid null when the wallet paid for everything */
	@Transactional
	public Outcome confirm(long orderId, PaidOnline paid) {
		Order order = lock("id = :key", orderId);
		if (order.status().equals("CANCELLED")) {
			refundLatePayment(order, paid);
			return Outcome.REFUNDED;
		}
		if (!order.status().equals("PENDING")) {
			warnIfPaidTwice(order, paid);
			return Outcome.ALREADY_CONFIRMED;
		}
		if (paid != null) {
			savePayment(order, paid, "CAPTURED");
		}
		if (!stock.canShip(order.id())) {
			cancel(order, null, "A product in this order was recalled");
			return Outcome.REFUNDED;
		}
		stock.sell(order.id(), order.code());
		String mode = paymentMode(order.paymentMethod(), paid == null ? "" : methodName(paid.method()),
				order.shoppingAmount());
		jdbc.sql("UPDATE orders SET status = 'CONFIRMED', payment_mode = :mode WHERE id = :id")
			.param("mode", mode).param("id", order.id()).update();
		recordStep(order.id(), "PENDING", "CONFIRMED", null, null);
		bv.post(new BvLedger.Posting(order.memberId(), BvLedger.Source.ORDER, order.code(), order.totalBv(),
				order.totalPv(), order.totalDp()));
		activateMember(order);
		invoices.issue(order.id());
		jdbc.sql("""
				DELETE FROM cart_items WHERE cart_id = (SELECT id FROM carts WHERE member_id = :member)
				AND product_id IN (SELECT product_id FROM order_items WHERE order_id = :order)""")
			.param("member", order.memberId()).param("order", order.id()).update();
		return Outcome.CONFIRMED;
	}

	@Transactional
	void cancelByMember(CurrentUser member, String code, String reason) {
		Order order = lock("code = :key", code);
		if (!Set.of("PENDING", "CONFIRMED").contains(order.status())) {
			throw ApiException.conflict(order.status().equals("CANCELLED") ? "This order is already cancelled"
					: "This order has been shipped and can no longer be cancelled");
		}
		cancel(order, member.userId(), limited(reason, "Cancelled by the member", 255, "reason"));
	}

	/** Used by the expiry job, and when Razorpay could not be reached. False if the order is no longer waiting. */
	@Transactional
	public boolean cancelUnpaid(long orderId, String reason) {
		Order order = lock("id = :key", orderId);
		if (!order.status().equals("PENDING")) {
			return false;
		}
		cancel(order, null, reason);
		return true;
	}

	record StatusChange(String status, String courier, String trackingNo, String reason) {
	}

	@Transactional
	void changeByAdmin(CurrentUser admin, String code, StatusChange change) {
		Order order = lock("code = :key", code);
		String from = order.status();
		switch (Json.blankIfNull(change.status())) {
			case "shipped" -> {
				require(from.equals("CONFIRMED"), from);
				ship(order, admin, change);
			}
			case "delivered" -> {
				require(Set.of("CONFIRMED", "SHIPPED").contains(from), from);
				if (from.equals("CONFIRMED")) {
					ship(order, admin, change);
				}
				setStatus(order.id(), "SHIPPED", "DELIVERED", admin.userId());
				incomes.orderDelivered(code);
				bv.orderDelivered(code);
			}
			case "cancelled" -> {
				require(Set.of("PENDING", "CONFIRMED", "SHIPPED").contains(from), from);
				cancel(order, admin.userId(), limited(change.reason(), "Cancelled by the company", 255, "reason"));
			}
			default -> throw ApiException.invalid("Status must be shipped, delivered or cancelled");
		}
		audit.record(admin, "order." + change.status(), "order", code, Map.of("status", from), change);
	}

	private void ship(Order order, CurrentUser admin, StatusChange change) {
		jdbc.sql("UPDATE orders SET courier = :courier, tracking_no = :tracking WHERE id = :id")
			.param("courier", limited(change.courier(), null, 80, "courier"))
			.param("tracking", limited(change.trackingNo(), null, 80, "tracking number"))
			.param("id", order.id())
			.update();
		setStatus(order.id(), "CONFIRMED", "SHIPPED", admin.userId());
	}

	/** Puts everything back: stock, the wallet part, BV and the activation. The online part is marked for refund. */
	private void cancel(Order order, Long userId, String reason) {
		boolean confirmed = !order.status().equals("PENDING");
		if (confirmed) {
			stock.takeBack(order.id(), order.code());
		}
		else {
			stock.release(order.id());
		}
		if (order.walletAmount().signum() > 0) {
			wallets.credit(order.memberId(), WalletType.INCOME, order.walletAmount(),
					new WalletLedger.Event("order-refund", order.code(), "Refund for cancelled order " + order.code()));
		}
		if (order.shoppingAmount().signum() > 0) {
			wallets.credit(order.memberId(), WalletType.SHOPPING, order.shoppingAmount(),
					new WalletLedger.Event("order-refund", order.code(), "Refund for cancelled order " + order.code()));
		}
		jdbc.sql("""
				UPDATE payments SET status = CASE status WHEN 'CAPTURED' THEN 'REFUND_PENDING' ELSE 'EXPIRED' END
				WHERE order_id = :order AND status IN ('CREATED', 'CAPTURED')""").param("order", order.id()).update();
		jdbc.sql("UPDATE orders SET status = 'CANCELLED', cancel_reason = :reason WHERE id = :id")
			.param("reason", reason).param("id", order.id()).update();
		recordStep(order.id(), order.status(), "CANCELLED", userId, reason);
		if (confirmed) {
			bv.post(new BvLedger.Posting(order.memberId(), BvLedger.Source.REVERSAL, order.code(), -order.totalBv(),
					order.totalPv().negate(), order.totalDp().negate()));
			undoActivation(order);
		}
	}

	private void refundLatePayment(Order order, PaidOnline paid) {
		boolean waiting = jdbc.sql("SELECT status = 'EXPIRED' FROM payments WHERE order_id = :order")
			.param("order", order.id()).query(Boolean.class).single();
		if (waiting) {
			savePayment(order, paid, "REFUND_PENDING");
			log.info("Order {} was paid after it had been cancelled; refunding", order.code());
		}
		else {
			warnIfPaidTwice(order, paid);
		}
	}

	private void savePayment(Order order, PaidOnline paid, String status) {
		jdbc.sql("""
				UPDATE payments SET razorpay_payment_id = :payment, razorpay_signature = :signature, method = :method,
				  confirmed_by = :by, captured_at = now(), status = :status, last_failure = NULL WHERE order_id = :order""")
			.param("payment", paid.paymentId())
			.param("signature", paid.signature())
			.param("method", paid.method())
			.param("by", paid.confirmedBy())
			.param("status", status)
			.param("order", order.id())
			.update();
	}

	/** Razorpay accepts one payment per order, so this should never happen. If it does, a person must refund it. */
	private void warnIfPaidTwice(Order order, PaidOnline paid) {
		String known = jdbc.sql("SELECT razorpay_payment_id FROM payments WHERE order_id = :order").param("order", order.id())
			.query((row, n) -> Json.blankIfNull(row.getString(1))).optional().orElse("");
		if (paid != null && !known.equals(paid.paymentId())) {
			log.error("Order {} was paid twice: {} is recorded, {} must be refunded by hand", order.code(), known, paid.paymentId());
		}
	}

	/** Called while BvLedger holds the tree lock, so two orders cannot both claim the activation. */
	private void activateMember(Order order) {
		if (order.totalDp().compareTo(settings.load().number("activation.min_order_dp")) < 0) {
			return;
		}
		int activated = jdbc.sql("UPDATE members SET status = 'ACTIVE', activated_at = now() WHERE id = :id AND status = 'INACTIVE'")
			.param("id", order.memberId()).update();
		if (activated == 1) {
			jdbc.sql("UPDATE orders SET activated_member = TRUE WHERE id = :id").param("id", order.id()).update();
		}
	}

	/** The ID stays active if a package or another order also qualifies it; that order then takes over. */
	private void undoActivation(Order order) {
		if (!order.activatedMember()) {
			return;
		}
		jdbc.sql("UPDATE orders SET activated_member = FALSE WHERE id = :id").param("id", order.id()).update();
		boolean hasPackage = jdbc.sql("SELECT EXISTS (SELECT 1 FROM activations WHERE member_id = :member)")
			.param("member", order.memberId()).query(Boolean.class).single();
		int takenOver = hasPackage ? 1 : jdbc.sql("""
				UPDATE orders SET activated_member = TRUE WHERE id = (
				  SELECT id FROM orders WHERE member_id = :member AND status IN ('CONFIRMED', 'SHIPPED', 'DELIVERED')
				  AND total_dp >= :minimum ORDER BY id LIMIT 1)""")
			.param("member", order.memberId()).param("minimum", settings.load().number("activation.min_order_dp")).update();
		if (takenOver == 0) {
			jdbc.sql("UPDATE members SET status = 'INACTIVE', activated_at = NULL WHERE id = :id")
				.param("id", order.memberId()).update();
		}
	}

	@Transactional(propagation = Propagation.MANDATORY)
	void recordStep(long orderId, String from, String to, Long userId, String note) {
		jdbc.sql("""
				INSERT INTO order_status_history (order_id, from_status, to_status, changed_by, note, changed_at)
				VALUES (:order, :from, :to, :user, :note, now())""")
			.param("order", orderId).param("from", from).param("to", to).param("user", userId).param("note", note).update();
	}

	private void setStatus(long orderId, String from, String to, long userId) {
		jdbc.sql("UPDATE orders SET status = :to WHERE id = :id").param("to", to).param("id", orderId).update();
		recordStep(orderId, from, to, userId, null);
	}

	private Order lock(String condition, Object key) {
		return jdbc.sql("""
				SELECT id, code, member_id, status, total_dp, total_bv, total_pv, wallet_amount, shopping_amount, payment_method,
				       activated_member
				FROM orders WHERE """ + " " + condition + " FOR UPDATE")
			.param("key", key).query(Order.class).optional().orElseThrow(OrderReader::notFound);
	}

	private static void require(boolean allowed, String from) {
		if (!allowed) {
			throw ApiException.conflict("This order is " + (from.equals("CONFIRMED") ? "processing" : Json.lower(from))
					+ " and cannot be changed to that status");
		}
	}

	/** Wallet, UPI, or Shopping + Wallet + UPI. */
	static String paymentMode(String paymentMethod, String online, BigDecimal shopping) {
		return (shopping.signum() > 0 ? "Shopping + " : "") + switch (paymentMethod) {
			case "WALLET" -> "Wallet";
			case "RAZORPAY" -> online;
			default -> "Wallet + " + online;
		};
	}

	private static String methodName(String method) {
		return switch (Json.blankIfNull(method)) {
			case "UPI" -> "UPI";
			case "CARD" -> "Card";
			case "NETBANKING" -> "Netbanking";
			default -> "Razorpay";
		};
	}

	private static String limited(String value, String fallback, int max, String field) {
		if (value == null || value.isBlank()) {
			return fallback;
		}
		if (value.trim().length() > max) {
			throw ApiException.invalid("Use at most " + max + " characters for the " + field);
		}
		return value.trim();
	}

}
