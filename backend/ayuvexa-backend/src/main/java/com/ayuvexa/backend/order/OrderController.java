package com.ayuvexa.backend.order;

import java.util.List;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.RequirePermission;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** The member's own cart and orders. Orders are created by the payment controller. */
@RestController
@RequestMapping("/members/{memberId}")
class OrderController {

	private final Carts carts;
	private final OrderReader orders;
	private final OrderLifecycle lifecycle;
	private final Invoices invoices;
	private final Refunds refunds;

	OrderController(Carts carts, OrderReader orders, OrderLifecycle lifecycle, Invoices invoices, Refunds refunds) {
		this.carts = carts;
		this.orders = orders;
		this.lifecycle = lifecycle;
		this.invoices = invoices;
		this.refunds = refunds;
	}

	record Quantity(Integer qty) {
	}

	record CancelRequest(String reason) {
	}

	@RequirePermission(Permission.SHOP_ORDER)
	@GetMapping("/cart")
	Carts.Cart cart(@AuthenticationPrincipal CurrentUser user) {
		return carts.get(user.code());
	}

	@RequirePermission(Permission.SHOP_ORDER)
	@PostMapping("/cart/items")
	Carts.Cart addItem(@AuthenticationPrincipal CurrentUser user, @RequestBody OrderRequest.Line body) {
		return carts.add(user.code(), body);
	}

	@RequirePermission(Permission.SHOP_ORDER)
	@PatchMapping("/cart/items/{productId}")
	Carts.Cart setQuantity(@AuthenticationPrincipal CurrentUser user, @PathVariable String productId,
			@RequestBody Quantity body) {
		return carts.set(user.code(), productId, body.qty());
	}

	@RequirePermission(Permission.SHOP_ORDER)
	@DeleteMapping("/cart/items/{productId}")
	Carts.Cart removeItem(@AuthenticationPrincipal CurrentUser user, @PathVariable String productId) {
		return carts.remove(user.code(), productId);
	}

	@RequirePermission(Permission.SHOP_ORDER)
	@PostMapping("/cart/merge")
	Carts.Cart merge(@AuthenticationPrincipal CurrentUser user, @RequestBody Carts.Items body) {
		return carts.merge(user.code(), body);
	}

	@RequirePermission(Permission.SHOP_ORDER)
	@DeleteMapping("/cart")
	Carts.Cart clear(@AuthenticationPrincipal CurrentUser user) {
		return carts.clear(user.code());
	}

	@RequirePermission(Permission.SHOP_ORDER)
	@GetMapping("/orders")
	List<OrderView> orders(@AuthenticationPrincipal CurrentUser user, @RequestParam(required = false) String status,
			@RequestParam(defaultValue = "false") boolean includePending) {
		return orders.list(new OrderReader.Filter(user.code(), status, includePending, null, null));
	}

	@RequirePermission(Permission.SHOP_ORDER)
	@GetMapping("/orders/{orderId}")
	OrderView order(@AuthenticationPrincipal CurrentUser user, @PathVariable String orderId) {
		return orders.own(user.code(), orderId);
	}

	@RequirePermission(Permission.SHOP_ORDER)
	@PostMapping("/orders/{orderId}/cancel")
	OrderView cancel(@AuthenticationPrincipal CurrentUser user, @PathVariable String orderId,
			@RequestBody(required = false) CancelRequest body) {
		orders.own(user.code(), orderId);
		lifecycle.cancelByMember(user, orderId, body == null ? null : body.reason());
		refunds.send(orderId);
		return orders.get(orderId);
	}

	@RequirePermission(Permission.SHOP_ORDER)
	@GetMapping("/orders/{orderId}/invoice")
	JsonNode invoice(@AuthenticationPrincipal CurrentUser user, @PathVariable String orderId) {
		orders.own(user.code(), orderId);
		return invoices.get(orderId);
	}

}
