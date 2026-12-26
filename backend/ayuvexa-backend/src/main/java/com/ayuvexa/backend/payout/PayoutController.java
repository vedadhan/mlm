package com.ayuvexa.backend.payout;

import java.math.BigDecimal;
import java.util.List;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.RequirePermission;
import com.ayuvexa.backend.common.Idempotency;
import com.ayuvexa.backend.compensation.Bonanzas;
import com.ayuvexa.backend.compensation.Income;
import com.ayuvexa.backend.compensation.IncomeReader;
import com.ayuvexa.backend.wallet.Money;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
class PayoutController {

	private final Payouts payouts;
	private final IncomeReader incomes;
	private final Bonanzas bonanzas;
	private final Idempotency idempotency;

	PayoutController(Payouts payouts, IncomeReader incomes, Bonanzas bonanzas, Idempotency idempotency) {
		this.payouts = payouts;
		this.incomes = incomes;
		this.bonanzas = bonanzas;
		this.idempotency = idempotency;
	}

	record BonanzaRequest(List<String> memberIds, BigDecimal gross, String description) {
	}

	@RequirePermission(Permission.PAYOUTS_MANAGE)
	@GetMapping("/payouts")
	Payouts.Overview payouts() {
		return payouts.overview();
	}

	@RequirePermission(Permission.PAYOUTS_MANAGE)
	@PostMapping("/payouts/release")
	Object release(@AuthenticationPrincipal CurrentUser admin,
			@RequestHeader(name = Idempotency.HEADER, required = false) String key) {
		return idempotency.run(admin, key, "payout.release", "", () -> payouts.release(admin));
	}

	@RequirePermission(Permission.PAYOUTS_MANAGE)
	@GetMapping("/payouts/upcoming")
	List<Payouts.Upcoming> upcoming() {
		return payouts.upcoming();
	}

	@RequirePermission(Permission.PAYOUTS_MANAGE)
	@GetMapping("/incomes")
	List<Income> incomes(@RequestParam(required = false) String type, @RequestParam(required = false) String status,
			@RequestParam(required = false) String memberId) {
		return incomes.all(new IncomeReader.Filter(memberId, type, status));
	}

	@RequirePermission(Permission.PAYOUTS_MANAGE)
	@PostMapping("/incomes/bonanza")
	@ResponseStatus(HttpStatus.CREATED)
	Object bonanza(@AuthenticationPrincipal CurrentUser admin,
			@RequestHeader(name = Idempotency.HEADER, required = false) String key, @RequestBody BonanzaRequest body) {
		return idempotency.run(admin, key, "income.bonanza", body, () -> bonanzas.create(admin, body.memberIds(),
				Money.positive(body.gross()), body.description()));
	}

}
