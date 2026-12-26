package com.ayuvexa.backend.activation;

import java.time.LocalDate;
import java.util.List;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.RequirePermission;
import com.ayuvexa.backend.common.DateRange;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
class AdminActivationController {

	private final Activations activations;
	private final Packages packages;

	AdminActivationController(Activations activations, Packages packages) {
		this.activations = activations;
		this.packages = packages;
	}

	record RecordRequest(String memberId, String packageId, String mode) {
	}

	record DeliveryRequest(String status) {
	}

	@RequirePermission(Permission.ACTIVATIONS_MANAGE)
	@GetMapping("/activations")
	List<Activation> activations(@RequestParam(required = false) String packageId,
			@RequestParam(required = false) String memberId, @RequestParam(required = false) String deliveryStatus,
			@RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
		return activations.all(new Activations.Filter(packageId, memberId, deliveryStatus, new DateRange(from, to)));
	}

	@RequirePermission(Permission.ACTIVATIONS_MANAGE)
	@PostMapping("/activations")
	@ResponseStatus(HttpStatus.CREATED)
	Activation activate(@AuthenticationPrincipal CurrentUser admin, @RequestBody RecordRequest body) {
		return activations.recordPaid(admin, body.memberId(), body.packageId(), body.mode());
	}

	@RequirePermission(Permission.ACTIVATIONS_MANAGE)
	@PutMapping("/activations/{id}/delivery")
	Activation setDelivery(@AuthenticationPrincipal CurrentUser admin, @PathVariable String id,
			@RequestBody DeliveryRequest body) {
		return activations.setDelivery(admin, id, body.status());
	}

	@RequirePermission(Permission.MASTERS_MANAGE)
	@GetMapping("/packages")
	List<Packages.JoiningPackage> packages() {
		return packages.all();
	}

	@RequirePermission(Permission.MASTERS_MANAGE)
	@PostMapping("/packages")
	@ResponseStatus(HttpStatus.CREATED)
	Packages.JoiningPackage createPackage(@AuthenticationPrincipal CurrentUser admin,
			@RequestBody Packages.PackageInput body) {
		return packages.create(admin, body);
	}

	@RequirePermission(Permission.MASTERS_MANAGE)
	@PutMapping("/packages/{id}")
	Packages.JoiningPackage updatePackage(@AuthenticationPrincipal CurrentUser admin, @PathVariable String id,
			@RequestBody Packages.PackageInput body) {
		return packages.update(admin, id, body);
	}

}
