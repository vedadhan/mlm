package com.ayuvexa.backend.compensation;

import java.util.List;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.RequirePermission;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/members/{memberId}")
class IncomeController {

	private final IncomeReader incomes;
	private final Rewards rewards;

	IncomeController(IncomeReader incomes, Rewards rewards) {
		this.incomes = incomes;
		this.rewards = rewards;
	}

	@RequirePermission(Permission.INCOME_VIEW)
	@GetMapping("/incomes")
	List<Income> incomes(@AuthenticationPrincipal CurrentUser user, @RequestParam(required = false) String type,
			@RequestParam(required = false) String status) {
		return incomes.of(user.code(), type, status);
	}

	@RequirePermission(Permission.INCOME_VIEW)
	@GetMapping("/matching")
	List<IncomeReader.MatchingRow> matching(@AuthenticationPrincipal CurrentUser user) {
		return incomes.matching(user.code());
	}

	@RequirePermission(Permission.RANKS_VIEW)
	@GetMapping("/rewards")
	List<Rewards.RewardStatus> rewards(@AuthenticationPrincipal CurrentUser user) {
		return rewards.of(user.code());
	}

}
