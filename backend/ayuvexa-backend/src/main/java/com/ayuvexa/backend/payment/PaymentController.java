package com.ayuvexa.backend.payment;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.PublicEndpoint;
import com.ayuvexa.backend.auth.RequirePermission;
import com.ayuvexa.backend.common.Idempotency;
import com.ayuvexa.backend.order.OrderRequest;
import com.ayuvexa.backend.order.OrderView;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/payments")
class PaymentController {

	private final Payments payments;
	private final Webhook webhook;

	PaymentController(Payments payments, Webhook webhook) {
		this.payments = payments;
		this.webhook = webhook;
	}

	@RequirePermission(Permission.SHOP_ORDER)
	@PostMapping("/create-order")
	@ResponseStatus(HttpStatus.CREATED)
	Payments.Checkout createOrder(@AuthenticationPrincipal CurrentUser user, @RequestBody OrderRequest body,
			@RequestHeader(name = Idempotency.HEADER, required = false) String key) {
		return payments.createOrder(user, body, key);
	}

	@RequirePermission(Permission.SHOP_ORDER)
	@PostMapping("/verify")
	ResponseEntity<OrderView> verify(@AuthenticationPrincipal CurrentUser user, @RequestBody Payments.Verification body) {
		Payments.Verified result = payments.verify(user, body);
		return ResponseEntity.status(result.captured() ? HttpStatus.OK : HttpStatus.ACCEPTED).body(result.order());
	}

	/** Called by Razorpay. The signature is the authentication. */
	@PublicEndpoint
	@PostMapping("/webhook")
	void webhook(@RequestBody byte[] body,
			@RequestHeader(name = "X-Razorpay-Signature", required = false) String signature,
			@RequestHeader(name = "X-Razorpay-Event-Id", required = false) String eventId) {
		webhook.receive(body, signature, eventId);
	}

	@RequirePermission(Permission.SHOP_ORDER)
	@GetMapping("/orders/{orderId}")
	Payments.Checkout payment(@AuthenticationPrincipal CurrentUser user, @PathVariable String orderId) {
		return payments.checkout(user.code(), orderId);
	}

}
