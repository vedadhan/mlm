package com.ayuvexa.backend.order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.ayuvexa.backend.catalog.Stock;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.compensation.PlanSettings;
import com.ayuvexa.backend.wallet.Money;
import com.ayuvexa.backend.wallet.WalletLedger;
import com.ayuvexa.backend.wallet.WalletType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Turns a request into an order: checks it, prices it from the database, holds the stock, takes the wallet part. */
@Service
public class OrderPlacement {

	private static final int MAX_LINES = 50;
	static final int MAX_QTY = 99;
	private static final String NO_FUNDS = "Insufficient wallet balance. Add funds or choose another payment mode.";
	private static final BigDecimal SMALLEST_ONLINE_PAYMENT = BigDecimal.ONE;

	private final JdbcClient jdbc;
	private final Stock stock;
	private final Carts carts;
	private final WalletLedger wallets;
	private final PlanSettings settings;
	private final OrderLifecycle lifecycle;

	OrderPlacement(JdbcClient jdbc, Stock stock, Carts carts, WalletLedger wallets, PlanSettings settings,
			OrderLifecycle lifecycle) {
		this.jdbc = jdbc;
		this.stock = stock;
		this.carts = carts;
		this.wallets = wallets;
		this.settings = settings;
		this.lifecycle = lifecycle;
	}

	private record Buyer(long id, String name, String state, String pincode) {
	}

	private record Item(long id, String code, String name, BigDecimal mrp, BigDecimal dp, long bv, BigDecimal pv,
			String hsnCode, BigDecimal gstRate, boolean isActive) {
	}

	private record Destination(String address, String state, String pincode) {
	}

	/**
	 * A wallet order is confirmed at once. Any other order waits for {@link OrderLifecycle#confirm}.
	 * @return the order code
	 */
	@Transactional
	public String place(String memberCode, OrderRequest request) {
		boolean retail = "RETAIL".equals(request.orderType());
		if (!retail && request.orderType() != null && !request.orderType().equals("REPURCHASE")) {
			throw ApiException.invalid("Unknown order type");
		}
		String method = Json.blankIfNull(request.paymentMethod());
		if (!List.of("RAZORPAY", "WALLET", "WALLET_PLUS_RAZORPAY").contains(method)) {
			throw ApiException.invalid("Select a payment method");
		}
		if (retail) {
			checkCustomer(request, method);
		}
		Buyer buyer = jdbc.sql("SELECT id, name, state, pincode FROM members WHERE code = :code").param("code", memberCode)
			.query(Buyer.class).single();
		Destination destination = destination(request, buyer);
		Map<String, Integer> wanted = wanted(memberCode, request.items());

		List<Item> items = lockItems(wanted.keySet());
		BigDecimal totalMrp = total(items, wanted, Item::mrp);
		BigDecimal totalDp = total(items, wanted, Item::dp);
		BigDecimal payable = retail ? totalMrp : totalDp;
		var plan = settings.load();
		BigDecimal fromShopping = shoppingPart(request.shoppingAmount(), retail, totalDp, plan.number("shopping.max_order_pct"));
		BigDecimal rest = payable.subtract(fromShopping);
		BigDecimal fromWallet = walletPart(buyer.id(), method, request.walletAmount(), rest);
		BigDecimal online = rest.subtract(fromWallet);

		String code = jdbc.sql("SELECT 'ORD' || nextval('order_code_seq')").query(String.class).single();
		long orderId = jdbc.sql("""
				INSERT INTO orders (code, member_id, member_name, order_type, customer_name, customer_mobile, placed_at,
				  total_mrp, total_dp, total_bv, total_pv, payable, wallet_amount, shopping_amount, gateway_amount, payment_method,
				  payment_mode, status, payment_due_at, ship_address, ship_state, ship_pincode)
				VALUES (:code, :member, :memberName, :type, :customer, :mobile, now(), :mrp, :dp, :bv, :pv, :payable, :wallet,
				  :shopping, :online, :method, :mode, 'PENDING', now() + make_interval(mins => :minutes), :address, :state, :pincode)
				RETURNING id""")
			.param("code", code)
			.param("member", buyer.id())
			.param("memberName", buyer.name())
			.param("type", retail ? "RETAIL" : "REPURCHASE")
			.param("customer", retail ? request.customerName().trim() : null)
			.param("mobile", retail ? request.customerMobile().trim() : null)
			.param("mrp", totalMrp)
			.param("dp", totalDp)
			.param("bv", items.stream().mapToLong(item -> item.bv() * wanted.get(item.code())).sum())
			.param("pv", total(items, wanted, Item::pv))
			.param("payable", payable)
			.param("wallet", fromWallet)
			.param("shopping", fromShopping)
			.param("online", online)
			.param("method", method)
			.param("mode", OrderLifecycle.paymentMode(method, "Razorpay", fromShopping))
			.param("minutes", plan.number("order.payment_timeout_minutes").intValueExact())
			.param("address", destination.address())
			.param("state", destination.state())
			.param("pincode", destination.pincode())
			.query(Long.class)
			.single();
		lifecycle.recordStep(orderId, null, "PENDING", null, null);
		for (Item item : items) {
			addItem(orderId, item, wanted.get(item.code()));
		}
		if (fromWallet.signum() > 0) {
			wallets.debit(buyer.id(), WalletType.INCOME, fromWallet,
					new WalletLedger.Event("order", code, "Product purchase " + code));
		}
		if (fromShopping.signum() > 0) {
			wallets.debit(buyer.id(), WalletType.SHOPPING, fromShopping,
					new WalletLedger.Event("order", code, "Product purchase " + code));
		}
		if (online.signum() == 0) {
			lifecycle.confirm(orderId, null);
		}
		else {
			jdbc.sql("INSERT INTO payments (order_id, amount_paise, status) VALUES (:order, :paise, 'CREATED')")
				.param("order", orderId).param("paise", online.movePointRight(2).longValueExact()).update();
		}
		return code;
	}

	private Map<String, Integer> wanted(String memberCode, List<OrderRequest.Line> requested) {
		Map<String, Integer> wanted = new LinkedHashMap<>();
		if (requested == null) {
			wanted.putAll(carts.quantities(memberCode));
		}
		else {
			for (OrderRequest.Line line : requested) {
				if (line == null || line.productId() == null || line.qty() == null || line.qty() < 1 || line.qty() > MAX_QTY) {
					throw ApiException.invalid("Choose a quantity from 1 to " + MAX_QTY);
				}
				wanted.merge(line.productId(), line.qty(), Integer::sum);
			}
		}
		if (wanted.isEmpty()) {
			throw ApiException.invalid("Your cart is empty");
		}
		if (wanted.size() > MAX_LINES || wanted.values().stream().anyMatch(qty -> qty > MAX_QTY)) {
			throw ApiException.invalid("Order at most " + MAX_LINES + " products, and " + MAX_QTY + " of each");
		}
		return wanted;
	}

	/** Reads prices only once the products are locked, so they cannot change halfway. */
	private List<Item> lockItems(Collection<String> codes) {
		List<Long> ids = jdbc.sql("SELECT id FROM products WHERE code IN (:codes)").param("codes", codes).query(Long.class).list();
		if (ids.size() == codes.size()) {
			stock.lock(ids);
			List<Item> items = jdbc.sql("""
					SELECT id, code, name, mrp, dp, bv, pv, hsn_code, gst_rate, is_active FROM products
					WHERE id IN (:ids) ORDER BY id""").param("ids", ids).query(Item.class).list();
			if (items.stream().allMatch(Item::isActive)) {
				return items;
			}
		}
		throw ApiException.invalid("A product in your cart is no longer available");
	}

	private void addItem(long orderId, Item item, int quantity) {
		long id = jdbc.sql("""
				INSERT INTO order_items (order_id, product_id, name, qty, mrp, dp, bv, pv, hsn_code, gst_rate)
				VALUES (:order, :product, :name, :qty, :mrp, :dp, :bv, :pv, :hsn, :gst) RETURNING id""")
			.param("order", orderId)
			.param("product", item.id())
			.param("name", item.name())
			.param("qty", quantity)
			.param("mrp", item.mrp())
			.param("dp", item.dp())
			.param("bv", item.bv())
			.param("pv", item.pv())
			.param("hsn", item.hsnCode())
			.param("gst", item.gstRate())
			.query(Long.class)
			.single();
		stock.reserve(id, item.id(), item.name(), quantity);
	}

	/** Limited to a share of the DP, so that every order also brings in new money. */
	private static BigDecimal shoppingPart(BigDecimal requested, boolean retail, BigDecimal totalDp, BigDecimal maxPercent) {
		if (requested == null || requested.signum() == 0) {
			return BigDecimal.ZERO;
		}
		if (retail) {
			throw ApiException.invalid("The shopping wallet can only be used for your own orders");
		}
		BigDecimal amount = Money.positive(requested);
		BigDecimal most = totalDp.multiply(maxPercent).movePointLeft(2).setScale(2, RoundingMode.DOWN);
		if (amount.compareTo(most) > 0) {
			throw ApiException.invalid("You can pay at most " + Money.rupees(most) + " of this order from your shopping wallet");
		}
		return amount;
	}

	private BigDecimal walletPart(long memberId, String method, BigDecimal requested, BigDecimal payable) {
		if (method.equals("RAZORPAY")) {
			requireOnlineAmount(payable);
			return BigDecimal.ZERO;
		}
		BigDecimal balance = jdbc.sql("SELECT balance FROM wallets WHERE member_id = :member AND type = 'INCOME' FOR UPDATE")
			.param("member", memberId).query(BigDecimal.class).single();
		BigDecimal amount = method.equals("WALLET") ? payable : requested == null ? balance : Money.positive(requested);
		if (amount.signum() == 0 || amount.compareTo(balance) > 0) {
			throw ApiException.invalid(NO_FUNDS);
		}
		if (method.equals("WALLET_PLUS_RAZORPAY")) {
			requireOnlineAmount(payable.subtract(amount));
		}
		return amount;
	}

	private static void requireOnlineAmount(BigDecimal amount) {
		if (amount.compareTo(SMALLEST_ONLINE_PAYMENT) < 0) {
			throw ApiException.invalid("At least ₹1 must be paid online. Choose Wallet to pay everything from your wallet.");
		}
	}

	/** The customer's money must reach the company before the member earns the retail margin on it. */
	private static void checkCustomer(OrderRequest request, String method) {
		if (!method.equals("RAZORPAY")) {
			throw ApiException.invalid("A retail order must be paid online by the customer");
		}
		if (Json.blankIfNull(request.customerName()).isBlank() || request.customerName().trim().length() > 120) {
			throw ApiException.invalid("Enter the customer's name");
		}
		if (!Json.blankIfNull(request.customerMobile()).trim().matches("[6-9]\\d{9}")) {
			throw ApiException.invalid("Enter the customer's 10-digit mobile number");
		}
	}

	private Destination destination(OrderRequest request, Buyer buyer) {
		OrderRequest.Shipping to = request.shipping();
		String address = Json.blankIfNull(request.address()).trim();
		String state = buyer.state();
		String pincode = buyer.pincode();
		if (to != null) {
			state = jdbc.sql("SELECT name FROM states WHERE lower(name) = lower(:name)")
				.param("name", Json.blankIfNull(to.state()).trim()).query(String.class).optional()
				.orElseThrow(() -> ApiException.invalid("Select a state"));
			pincode = Json.blankIfNull(to.pincode()).trim();
			if (!pincode.matches("[1-9]\\d{5}")) {
				throw ApiException.invalid("Enter a 6-digit pincode");
			}
			address = Stream.of(to.name(), to.mobile(), to.line1(), to.city(), state + " - " + pincode)
				.filter(part -> part != null && !part.isBlank()).map(String::trim).collect(Collectors.joining(", "));
			if (Json.blankIfNull(to.line1()).isBlank() || Json.blankIfNull(to.city()).isBlank()) {
				throw ApiException.invalid("Enter the delivery address");
			}
		}
		if (address.isEmpty() || address.length() > 500) {
			throw ApiException.invalid("Enter the delivery address, using at most 500 characters");
		}
		return new Destination(address, state, pincode);
	}

	private static BigDecimal total(List<Item> items, Map<String, Integer> wanted,
			Function<Item, BigDecimal> value) {
		return items.stream().map(item -> value.apply(item).multiply(BigDecimal.valueOf(wanted.get(item.code()))))
			.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

}
