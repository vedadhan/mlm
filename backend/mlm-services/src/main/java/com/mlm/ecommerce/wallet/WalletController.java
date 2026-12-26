package com.mlm.ecommerce.wallet;

import java.time.LocalDate;
import java.util.List;

import com.mlm.ecommerce.auth.CurrentUser;
import com.mlm.ecommerce.auth.Permission;
import com.mlm.ecommerce.auth.RequirePermission;
import com.mlm.ecommerce.common.Idempotency;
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

/** The member's own wallets. {@code user.code()} is used for the data; the path is only checked against it. */
@RestController
@RequestMapping("/members/{memberId}")
class WalletController {

	private final WalletReports reports;
	private final Transfers transfers;
	private final FundRequests fundRequests;
	private final Withdrawals withdrawals;
	private final Idempotency idempotency;

	WalletController(WalletReports reports, Transfers transfers, FundRequests fundRequests, Withdrawals withdrawals,
			Idempotency idempotency) {
		this.reports = reports;
		this.transfers = transfers;
		this.fundRequests = fundRequests;
		this.withdrawals = withdrawals;
		this.idempotency = idempotency;
	}

	@RequirePermission(Permission.WALLET_VIEW)
	@GetMapping("/wallet")
	WalletReports.IncomeSummary wallet(@AuthenticationPrincipal CurrentUser user) {
		return reports.income(user.code());
	}

	@RequirePermission(Permission.WALLET_VIEW)
	@GetMapping("/wallet/ledger")
	List<WalletReports.Entry> ledger(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) String type, @RequestParam(required = false) String source,
			@RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
		return reports.entries(user.code(), WalletType.INCOME, new WalletReports.EntryFilter(type, source, from, to));
	}

	@RequirePermission(Permission.WALLET_VIEW)
	@GetMapping("/topup-wallet")
	WalletReports.TopupSummary topupWallet(@AuthenticationPrincipal CurrentUser user) {
		return reports.topup(user.code());
	}

	@RequirePermission(Permission.WALLET_VIEW)
	@GetMapping("/topup-wallet/ledger")
	List<WalletReports.Entry> topupLedger(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(required = false) String type, @RequestParam(required = false) String source,
			@RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
		return reports.entries(user.code(), WalletType.TOPUP, new WalletReports.EntryFilter(type, source, from, to));
	}

	@RequirePermission(Permission.WALLET_VIEW)
	@GetMapping("/conversions")
	List<Transfers.Conversion> conversions(@AuthenticationPrincipal CurrentUser user) {
		return transfers.conversions(user.code());
	}

	@RequirePermission(Permission.WALLET_TRANSFER)
	@PostMapping("/conversions")
	@ResponseStatus(HttpStatus.CREATED)
	Object convert(@AuthenticationPrincipal CurrentUser user, @RequestBody Transfers.AmountInput body,
			@RequestHeader(name = Idempotency.HEADER, required = false) String key) {
		return idempotency.run(user, key, "conversion", body, () -> transfers.convert(user.code(), body));
	}

	@RequirePermission(Permission.WALLET_VIEW)
	@GetMapping("/fund-requests")
	List<FundRequests.FundRequest> fundRequests(@AuthenticationPrincipal CurrentUser user) {
		return fundRequests.of(user.code());
	}

	@RequirePermission(Permission.WALLET_FUND_REQUEST)
	@PostMapping("/fund-requests")
	@ResponseStatus(HttpStatus.CREATED)
	Object requestFund(@AuthenticationPrincipal CurrentUser user, @RequestBody FundRequests.FundInput body,
			@RequestHeader(name = Idempotency.HEADER, required = false) String key) {
		return idempotency.run(user, key, "fund-request", body, () -> fundRequests.submit(user.code(), body));
	}

	@RequirePermission(Permission.WALLET_VIEW)
	@GetMapping("/transfers")
	List<Transfers.Transfer> transfers(@AuthenticationPrincipal CurrentUser user) {
		return transfers.sent(user.code());
	}

	@RequirePermission(Permission.WALLET_TRANSFER)
	@PostMapping("/transfers")
	@ResponseStatus(HttpStatus.CREATED)
	Object transfer(@AuthenticationPrincipal CurrentUser user, @RequestBody Transfers.TransferInput body,
			@RequestHeader(name = Idempotency.HEADER, required = false) String key) {
		return idempotency.run(user, key, "transfer", body, () -> transfers.send(user.code(), body));
	}

	@RequirePermission(Permission.WALLET_VIEW)
	@GetMapping("/withdrawals")
	List<Withdrawals.Withdrawal> withdrawals(@AuthenticationPrincipal CurrentUser user) {
		return withdrawals.of(user.code());
	}

	@RequirePermission(Permission.WALLET_WITHDRAW)
	@PostMapping("/withdrawals")
	@ResponseStatus(HttpStatus.CREATED)
	Object withdraw(@AuthenticationPrincipal CurrentUser user, @RequestBody Transfers.AmountInput body,
			@RequestHeader(name = Idempotency.HEADER, required = false) String key) {
		return idempotency.run(user, key, "withdrawal", body, () -> withdrawals.request(user.code(), body));
	}

}
