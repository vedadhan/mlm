package com.ayuvexa.backend.activation;

import java.util.List;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.RequirePermission;
import com.ayuvexa.backend.common.Idempotency;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/members/{memberId}")
class ActivationController {

	private final Activations activations;
	private final Idempotency idempotency;

	ActivationController(Activations activations, Idempotency idempotency) {
		this.activations = activations;
		this.idempotency = idempotency;
	}

	record ActivateRequest(String targetId, String packageId) {
	}

	@RequirePermission(Permission.ID_ACTIVATE)
	@GetMapping("/activatable")
	List<Activations.FreeId> activatable(@AuthenticationPrincipal CurrentUser user) {
		return activations.activatable(user.code());
	}

	@RequirePermission(Permission.ID_ACTIVATE)
	@GetMapping("/activations")
	List<Activation> activations(@AuthenticationPrincipal CurrentUser user) {
		return activations.paidBy(user.code());
	}

	@RequirePermission(Permission.ID_ACTIVATE)
	@PostMapping("/activations")
	@ResponseStatus(HttpStatus.CREATED)
	Object activate(@AuthenticationPrincipal CurrentUser user, @RequestBody ActivateRequest body,
			@RequestHeader(name = Idempotency.HEADER, required = false) String key) {
		return idempotency.run(user, key, "activation", body,
				() -> activations.buy(user, body.targetId(), body.packageId()));
	}

}
