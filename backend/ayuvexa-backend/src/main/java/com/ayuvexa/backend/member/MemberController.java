package com.ayuvexa.backend.member;

import java.util.Locale;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.PublicEndpoint;
import com.ayuvexa.backend.auth.RateLimiter;
import com.ayuvexa.backend.auth.RequirePermission;
import com.ayuvexa.backend.auth.Role;
import com.ayuvexa.backend.auth.SignedIn;
import com.ayuvexa.backend.common.StoredFiles;
import com.ayuvexa.backend.compensation.Ranks;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** The member's own record. {@code user.code()} is used for the data, because the path is only checked against it. */
@RestController
class MemberController {

	private final MemberReader reader;
	private final MemberService members;
	private final JoinRequests joinRequests;
	private final KycService kyc;
	private final DashboardService dashboards;
	private final Ranks ranks;
	private final RateLimiter limiter;
	private final Photos photos;
	private final StoredFiles files;

	MemberController(MemberReader reader, MemberService members, JoinRequests joinRequests, KycService kyc,
			DashboardService dashboards, Ranks ranks, RateLimiter limiter, Photos photos, StoredFiles files) {
		this.reader = reader;
		this.members = members;
		this.joinRequests = joinRequests;
		this.kyc = kyc;
		this.dashboards = dashboards;
		this.ranks = ranks;
		this.limiter = limiter;
		this.photos = photos;
		this.files = files;
	}

	record Lookup(String id, String name) {
	}

	@PublicEndpoint
	@PostMapping("/join-requests")
	@ResponseStatus(HttpStatus.CREATED)
	JoinRequests.JoinRequest join(@RequestBody ProfileInput form, HttpServletRequest request) {
		limiter.check(RateLimiter.Action.JOIN, request);
		return joinRequests.submit(form);
	}

	/** Confirms a sponsor or receiver by name. IDs are sequential, hence the limit. */
	@PublicEndpoint
	@GetMapping("/members/{memberId}/lookup")
	Lookup lookup(@PathVariable String memberId, HttpServletRequest request) {
		limiter.check(RateLimiter.Action.LOOKUP, request);
		MemberView member = reader.get(memberId.trim().toUpperCase(Locale.ROOT));
		return new Lookup(member.id(), member.name());
	}

	@RequirePermission(Permission.PROFILE_VIEW)
	@GetMapping("/members/{memberId}")
	MemberView profile(@AuthenticationPrincipal CurrentUser user) {
		return reader.get(user.code());
	}

	@RequirePermission(Permission.PROFILE_EDIT)
	@PatchMapping("/members/{memberId}")
	MemberView update(@AuthenticationPrincipal CurrentUser user, @RequestBody ProfileInput changes) {
		return members.updateOwn(user.code(), changes);
	}

	@RequirePermission(Permission.PROFILE_VIEW)
	@GetMapping("/members/{memberId}/dashboard")
	DashboardService.Dashboard dashboard(@AuthenticationPrincipal CurrentUser user) {
		return dashboards.of(user.code(), !user.restrictions().payout());
	}

	@RequirePermission(Permission.RANKS_VIEW)
	@GetMapping("/members/{memberId}/rank-progress")
	Ranks.RankProgress rankProgress(@AuthenticationPrincipal CurrentUser user) {
		return ranks.progress(user.code());
	}

	@RequirePermission(Permission.KYC_UPLOAD)
	@PostMapping("/members/{memberId}/kyc/{documentId}")
	MemberView.Kyc uploadKyc(@AuthenticationPrincipal CurrentUser user, @PathVariable String documentId,
			@RequestParam("file") MultipartFile file) {
		return kyc.upload(user.code(), documentId, file);
	}

	/** The member's own document, or any member's for an administrator who reviews KYC. */
	@SignedIn
	@GetMapping("/members/{memberId}/kyc/{documentId}/file")
	ResponseEntity<byte[]> kycFile(@AuthenticationPrincipal CurrentUser user, @PathVariable String memberId,
			@PathVariable String documentId) {
		user.require(user.role() == Role.ROLE_ADMIN ? Permission.KYC_REVIEW : Permission.KYC_UPLOAD);
		user.requireSelf(memberId);
		return files.inline(kyc.open(user, memberId.toUpperCase(Locale.ROOT), documentId));
	}

	@RequirePermission(Permission.PROFILE_EDIT)
	@PostMapping("/members/{memberId}/photo")
	Photos.Photo uploadPhoto(@AuthenticationPrincipal CurrentUser user, @RequestParam("file") MultipartFile file) {
		return photos.save(user.code(), file);
	}

	/** The member's own photo, or any member's for an administrator. */
	@SignedIn
	@GetMapping("/members/{memberId}/photo")
	ResponseEntity<byte[]> photo(@AuthenticationPrincipal CurrentUser user, @PathVariable String memberId) {
		user.require(user.role() == Role.ROLE_ADMIN ? Permission.MEMBERS_VIEW : Permission.PROFILE_VIEW);
		user.requireSelf(memberId);
		return files.inline(photos.of(memberId.toUpperCase(Locale.ROOT)));
	}

}
