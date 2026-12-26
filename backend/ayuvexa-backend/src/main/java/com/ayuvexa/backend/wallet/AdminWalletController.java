package com.ayuvexa.backend.wallet;

import java.time.LocalDate;
import java.util.List;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.RequirePermission;
import com.ayuvexa.backend.common.DateRange;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
class AdminWalletController {

	private final WalletReports reports;
	private final FundRequests fundRequests;
	private final Withdrawals withdrawals;

	AdminWalletController(WalletReports reports, FundRequests fundRequests, Withdrawals withdrawals) {
		this.reports = reports;
		this.fundRequests = fundRequests;
		this.withdrawals = withdrawals;
	}

	@RequirePermission(Permission.WITHDRAWALS_REVIEW)
	@GetMapping("/withdrawals")
	List<Withdrawals.Withdrawal> withdrawals(@RequestParam(required = false) String status,
			@RequestParam(required = false) String memberId, @RequestParam(required = false) LocalDate from,
			@RequestParam(required = false) LocalDate to) {
		return withdrawals.all(status, memberId, new DateRange(from, to));
	}

	@RequirePermission(Permission.WITHDRAWALS_REVIEW)
	@PutMapping("/withdrawals/{id}/review")
	Withdrawals.Withdrawal reviewWithdrawal(@AuthenticationPrincipal CurrentUser admin, @PathVariable String id,
			@RequestBody ReviewInput decision) {
		return withdrawals.review(admin, id, decision);
	}

	@RequirePermission(Permission.FUND_REQUESTS_REVIEW)
	@GetMapping("/fund-requests")
	List<FundRequests.FundRequest> fundRequests(@RequestParam(required = false) String status) {
		return fundRequests.all(status);
	}

	@RequirePermission(Permission.FUND_REQUESTS_REVIEW)
	@PutMapping("/fund-requests/{id}/review")
	FundRequests.FundRequest reviewFundRequest(@AuthenticationPrincipal CurrentUser admin, @PathVariable String id,
			@RequestBody ReviewInput decision) {
		return fundRequests.review(admin, id, decision);
	}

	@RequirePermission(Permission.TRANSACTIONS_VIEW)
	@GetMapping("/transactions")
	List<WalletReports.Transaction> transactions(@RequestParam(required = false) String category,
			@RequestParam(required = false) String memberId, @RequestParam(required = false) LocalDate from,
			@RequestParam(required = false) LocalDate to) {
		return reports.transactions(category, memberId, from, to);
	}

}
