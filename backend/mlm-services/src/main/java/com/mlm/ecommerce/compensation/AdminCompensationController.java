package com.mlm.ecommerce.compensation;

import java.time.LocalDate;
import java.util.List;

import com.mlm.ecommerce.auth.CurrentUser;
import com.mlm.ecommerce.auth.Permission;
import com.mlm.ecommerce.auth.RequirePermission;
import com.mlm.ecommerce.common.error.ApiException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Closings, ranks and rewards. */
@RestController
@RequestMapping("/admin")
class AdminCompensationController {

	private final Closings closings;
	private final RankAdmin ranks;
	private final Rewards rewards;

	AdminCompensationController(Closings closings, RankAdmin ranks, Rewards rewards) {
		this.closings = closings;
		this.ranks = ranks;
		this.rewards = rewards;
	}

	record ClosingRequest(String type, LocalDate periodStart) {

		ClosingType.Period period() {
			ClosingType closing = ClosingType.parse(type);
			if (periodStart == null || periodStart.getYear() < 2000 || periodStart.getYear() > 2999) {
				throw ApiException.invalid("Enter the first day of the period");
			}
			return new ClosingType.Period(closing, periodStart);
		}

	}

	record DeliverRequest(String remark) {
	}

	@RequirePermission(Permission.PAYOUTS_MANAGE)
	@GetMapping("/closings")
	List<Closings.Report> closings() {
		return closings.all();
	}

	@RequirePermission(Permission.PAYOUTS_MANAGE)
	@PostMapping("/closings/preview")
	Closings.Report preview(@RequestBody ClosingRequest body) {
		return closings.preview(body.period());
	}

	@RequirePermission(Permission.PAYOUTS_MANAGE)
	@PostMapping("/closings/run")
	Closings.Report run(@AuthenticationPrincipal CurrentUser admin, @RequestBody ClosingRequest body) {
		return closings.run(admin, body.period());
	}

	@RequirePermission(Permission.RANKS_MANAGE)
	@GetMapping("/ranks")
	List<RankAdmin.RankWithAchievers> ranks() {
		return ranks.all();
	}

	@RequirePermission(Permission.RANKS_MANAGE)
	@PutMapping("/ranks/{level}")
	Ranks.Rank updateRank(@AuthenticationPrincipal CurrentUser admin, @PathVariable int level,
			@RequestBody RankAdmin.RankInput body) {
		return ranks.update(admin, level, body);
	}

	@RequirePermission(Permission.REWARDS_MANAGE)
	@GetMapping("/rewards")
	List<Rewards.Reward> rewards() {
		return rewards.all();
	}

	@RequirePermission(Permission.REWARDS_MANAGE)
	@PostMapping("/rewards/{id}/deliver")
	Rewards.Reward deliver(@AuthenticationPrincipal CurrentUser admin, @PathVariable String id,
			@RequestBody(required = false) DeliverRequest body) {
		return rewards.deliver(admin, id, body == null ? null : body.remark());
	}

}
