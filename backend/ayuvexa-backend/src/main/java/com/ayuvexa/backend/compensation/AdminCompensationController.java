package com.ayuvexa.backend.compensation;

import java.time.LocalDate;
import java.util.List;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.RequirePermission;
import com.ayuvexa.backend.common.DateRange;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Closings, ranks and rewards. */
@RestController
@RequestMapping("/admin")
class AdminCompensationController {

	private final Closings closings;
	private final RankAdmin ranks;
	private final Rewards rewards;
	private final IncomeReader incomes;

	AdminCompensationController(Closings closings, RankAdmin ranks, Rewards rewards, IncomeReader incomes) {
		this.closings = closings;
		this.ranks = ranks;
		this.rewards = rewards;
		this.incomes = incomes;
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

	/** Every member's matching result, closing by closing. */
	@RequirePermission(Permission.PAYOUTS_MANAGE)
	@GetMapping("/matching")
	List<IncomeReader.MatchingRow> matching(@RequestParam(required = false) String memberId,
			@RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
		return incomes.matching(memberId, new DateRange(from, to), true);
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
