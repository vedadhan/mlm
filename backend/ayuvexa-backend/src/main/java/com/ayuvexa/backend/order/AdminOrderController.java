package com.ayuvexa.backend.order;

import java.time.LocalDate;
import java.util.List;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.RequirePermission;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/admin/orders")
class AdminOrderController {

	private final OrderReader orders;
	private final OrderLifecycle lifecycle;
	private final Invoices invoices;
	private final Refunds refunds;

	AdminOrderController(OrderReader orders, OrderLifecycle lifecycle, Invoices invoices, Refunds refunds) {
		this.orders = orders;
		this.lifecycle = lifecycle;
		this.invoices = invoices;
		this.refunds = refunds;
	}

	@RequirePermission(Permission.ORDERS_MANAGE)
	@GetMapping
	List<OrderView> orders(@RequestParam(required = false) String status, @RequestParam(required = false) String memberId,
			@RequestParam(defaultValue = "false") boolean includePending, @RequestParam(required = false) LocalDate from,
			@RequestParam(required = false) LocalDate to) {
		return orders.list(new OrderReader.Filter(memberId, status, includePending, from, to));
	}

	@RequirePermission(Permission.ORDERS_MANAGE)
	@PutMapping("/{orderId}/status")
	OrderView changeStatus(@AuthenticationPrincipal CurrentUser admin, @PathVariable String orderId,
			@RequestBody OrderLifecycle.StatusChange body) {
		lifecycle.changeByAdmin(admin, orderId, body);
		refunds.send(orderId);
		return orders.get(orderId);
	}

	@RequirePermission(Permission.ORDERS_MANAGE)
	@GetMapping("/{orderId}/invoice")
	JsonNode invoice(@PathVariable String orderId) {
		orders.get(orderId);
		return invoices.get(orderId);
	}

}
