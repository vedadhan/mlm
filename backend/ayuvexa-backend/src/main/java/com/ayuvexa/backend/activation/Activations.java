package com.ayuvexa.backend.activation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.ayuvexa.backend.activation.Packages.JoiningPackage;
import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.catalog.Stock;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.Company;
import com.ayuvexa.backend.common.DateRange;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.compensation.SaleIncomes;
import com.ayuvexa.backend.network.BinaryTree;
import com.ayuvexa.backend.network.BvLedger;
import com.ayuvexa.backend.wallet.WalletLedger;
import com.ayuvexa.backend.wallet.WalletType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Turns a free ID into an active one with a joining package, and follows the kit until it is delivered. */
@Service
class Activations {

	private static final String TOPUP_WALLET = "Top-up wallet";
	private static final List<String> ADMIN_MODES = List.of("Admin", "Cash", "UPI", "Bank Transfer");
	private static final List<String> DELIVERY = List.of("pending", "dispatched", "delivered");

	private final JdbcClient jdbc;
	private final Packages packages;
	private final BinaryTree tree;
	private final BvLedger bv;
	private final SaleIncomes incomes;
	private final WalletLedger wallets;
	private final Stock stock;
	private final AuditLog audit;

	Activations(JdbcClient jdbc, Packages packages, BinaryTree tree, BvLedger bv, SaleIncomes incomes,
			WalletLedger wallets, Stock stock, AuditLog audit) {
		this.jdbc = jdbc;
		this.packages = packages;
		this.tree = tree;
		this.bv = bv;
		this.incomes = incomes;
		this.wallets = wallets;
		this.stock = stock;
		this.audit = audit;
	}

	record FreeId(String id, String name, String mobile, String sponsorId, String position, Instant joinedAt,
			String status) {
	}

	record Filter(String packageId, String memberId, String deliveryStatus, DateRange activated) {
	}

	private record KitItem(long id, String name, int qty) {
	}

	private record Target(long id, String code, String status) {
	}

	/** The member's own ID and everyone below it, as far as they are still free. Nearest first. */
	List<FreeId> activatable(String memberCode) {
		return jdbc.sql("""
				WITH RECURSIVE down AS (
				  SELECT id FROM members WHERE code = :code
				  UNION ALL
				  SELECT c.id FROM down JOIN members c ON c.parent_id = down.id
				)
				SELECT m.code, m.name, m.mobile, s.code AS sponsor_code, m.position, m.joined_at, m.status
				FROM down JOIN members m ON m.id = down.id LEFT JOIN members s ON s.id = m.sponsor_id
				WHERE m.status = 'INACTIVE' ORDER BY m.depth, m.id""")
			.param("code", memberCode)
			.query((row, n) -> new FreeId(row.getString("code"), row.getString("name"), row.getString("mobile"),
					row.getString("sponsor_code") == null ? Company.ID : row.getString("sponsor_code"),
					Json.lower(row.getString("position")), row.getTimestamp("joined_at").toInstant(),
					Json.lower(row.getString("status"))))
			.list();
	}

	List<Activation> paidBy(String memberCode) {
		return jdbc.sql(Activation.SELECT + "WHERE payer.code = :code ORDER BY a.id DESC").param("code", memberCode)
			.query(Activation::map).list();
	}

	List<Activation> all(Filter filter) {
		return jdbc.sql(Activation.SELECT + """
				WHERE (:package = '' OR a.package_code = :package) AND (:member = '' OR m.code = :member)
				  AND (:delivery = '' OR lower(a.delivery_status) = :delivery)""" + DateRange.sql("a.activated_at")
				+ "ORDER BY a.id DESC")
			.param("package", Json.blankIfNull(filter.packageId()))
			.param("member", code(filter.memberId()))
			.param("delivery", Json.blankIfNull(filter.deliveryStatus()))
			.param("from", filter.activated().from())
			.param("to", filter.activated().to())
			.query(Activation::map)
			.list();
	}

	/** Paid from the member's top-up wallet, for the member or anyone in the member's downline. */
	@Transactional
	Activation buy(CurrentUser payer, String targetCode, String packageId) {
		Target target = target(targetCode);
		if (!tree.isInDownline(payer.code(), target.code())) {
			throw ApiException.forbidden("You can activate your own ID or an ID in your downline only");
		}
		requireFree(target);
		JoiningPackage chosen = chosen(packageId);
		String code = nextCode();
		long payerId = target(payer.code()).id();
		// Locks are always taken in the same order: products, wallets, tree
		List<KitItem> kit = takeKit(chosen, code);
		BigDecimal balance = jdbc.sql("SELECT balance FROM wallets WHERE member_id = :member AND type = 'TOPUP' FOR UPDATE")
			.param("member", payerId).query(BigDecimal.class).single();
		if (chosen.amount().compareTo(balance) > 0) {
			throw ApiException.invalid("Insufficient top-up wallet balance");
		}
		wallets.debit(payerId, WalletType.TOPUP, chosen.amount(), new WalletLedger.Event("activation", code,
				"ID activation " + target.code() + " — " + chosen.name()));
		return activate(code, target, chosen, kit, TOPUP_WALLET, payerId);
	}

	/** Recorded by an administrator who received the money another way; no wallet is touched. */
	@Transactional
	Activation recordPaid(CurrentUser admin, String targetCode, String packageId, String mode) {
		String paidWith = mode == null || mode.isBlank() ? ADMIN_MODES.get(0) : mode;
		if (!ADMIN_MODES.contains(paidWith)) {
			throw ApiException.invalid("Select a payment mode");
		}
		Target target = target(targetCode);
		JoiningPackage chosen = chosen(packageId);
		requireFree(target);
		String code = nextCode();
		Activation created = activate(code, target, chosen, takeKit(chosen, code), paidWith, null);
		audit.record(admin, "activation.create", "activation", created.id(), null, created);
		return created;
	}

	@Transactional
	Activation setDelivery(CurrentUser admin, String code, String status) {
		if (!DELIVERY.contains(Json.blankIfNull(status))) {
			throw ApiException.invalid("Status must be pending, dispatched or delivered");
		}
		String before = jdbc.sql("SELECT lower(delivery_status) FROM activations WHERE code = :code FOR UPDATE")
			.param("code", code).query(String.class).optional()
			.orElseThrow(() -> ApiException.notFound("Activation not found"));
		if (!before.equals(status)) {
			jdbc.sql("""
					UPDATE activations SET delivery_status = upper(:status),
					  delivered_at = CASE :status WHEN 'delivered' THEN now() END WHERE code = :code""")
				.param("status", status).param("code", code).update();
			audit.record(admin, "activation.delivery", "activation", code, Map.of("status", before), Map.of("status", status));
		}
		return get(code);
	}

	/** The content of the kit leaves the stock at once, so that it cannot be sold before it is sent. */
	private List<KitItem> takeKit(JoiningPackage chosen, String code) {
		List<KitItem> kit = jdbc.sql("""
				SELECT p.id, p.name, i.qty FROM package_items i JOIN products p ON p.id = i.product_id
				WHERE i.package_code = :package ORDER BY p.id""").param("package", chosen.id()).query(KitItem.class).list();
		if (!kit.isEmpty()) {
			stock.lock(kit.stream().map(KitItem::id).toList());
			kit.forEach(item -> stock.take(item.id(), item.name(), item.qty(), code));
		}
		return kit;
	}

	private Activation activate(String code, Target target, JoiningPackage chosen, List<KitItem> kit, String mode, Long payerId) {
		tree.lock();
		// Checked again under the lock: an order or a second click may have activated the ID in the meantime
		int activated = jdbc.sql("UPDATE members SET status = 'ACTIVE', activated_at = now() WHERE id = :id AND status = 'INACTIVE'")
			.param("id", target.id()).update();
		if (activated == 0) {
			throw alreadyActive(target);
		}
		jdbc.sql("""
				INSERT INTO activations (code, member_id, package_code, package_name, amount, bv, mode, paid_by, activated_at)
				VALUES (:code, :member, :package, :name, :amount, :bv, :mode, :payer, now())""")
			.param("code", code)
			.param("member", target.id())
			.param("package", chosen.id())
			.param("name", chosen.name())
			.param("amount", chosen.amount())
			.param("bv", chosen.bv())
			.param("mode", mode)
			.param("payer", payerId)
			.update();
		for (KitItem item : kit) {
			jdbc.sql("""
					INSERT INTO activation_items (activation_id, product_id, name, qty)
					SELECT id, :product, :name, :qty FROM activations WHERE code = :code""")
				.param("product", item.id()).param("name", item.name()).param("qty", item.qty()).param("code", code).update();
		}
		bv.post(new BvLedger.Posting(target.id(), BvLedger.Source.ACTIVATION, code, chosen.bv(), chosen.pv(), BigDecimal.ZERO));
		incomes.idActivated(code);
		return get(code);
	}

	private Activation get(String code) {
		return jdbc.sql(Activation.SELECT + "WHERE a.code = :code").param("code", code).query(Activation::map).single();
	}

	private Target target(String memberCode) {
		return jdbc.sql("SELECT id, code, status FROM members WHERE code = :code").param("code", code(memberCode))
			.query(Target.class).optional().orElseThrow(() -> ApiException.notFound("Member not found"));
	}

	private JoiningPackage chosen(String packageId) {
		return packages.onSale(packageId).orElseThrow(() -> ApiException.invalid("Select a package"));
	}

	private String nextCode() {
		return jdbc.sql("SELECT 'ACT' || nextval('activation_code_seq')").query(String.class).single();
	}

	private static void requireFree(Target target) {
		if (target.status().equals("ACTIVE")) {
			throw alreadyActive(target);
		}
	}

	private static ApiException alreadyActive(Target target) {
		return ApiException.conflict(target.code() + " is already active");
	}

	private static String code(String memberId) {
		return Json.blankIfNull(memberId).trim().toUpperCase(Locale.ROOT);
	}

}
