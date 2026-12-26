package com.ayuvexa.backend.member;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.MemberLogins.Credentials;
import com.ayuvexa.backend.auth.MemberLogins.LoginInput;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.RequirePermission;
import com.ayuvexa.backend.auth.Restrictions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
class AdminMemberController {

	private final MemberReader reader;
	private final MemberService members;
	private final JoinRequests joinRequests;
	private final KycService kyc;

	AdminMemberController(MemberReader reader, MemberService members, JoinRequests joinRequests, KycService kyc) {
		this.reader = reader;
		this.members = members;
		this.joinRequests = joinRequests;
		this.kyc = kyc;
	}

	record CreateRequest(ProfileInput profile, LoginInput login) {
	}

	record StatusRequest(String status) {
	}

	record RemarkRequest(@Size(max = 255, message = "Use at most 255 characters for the remark") String remark) {
	}

	record KycReview(String status, String documentId, String remark) {
	}

	@RequirePermission(Permission.MEMBERS_VIEW)
	@GetMapping("/members")
	List<AdminMember> list(@RequestParam(required = false) String q, @RequestParam(required = false) String status,
			@RequestParam(required = false) String kycStatus, @RequestParam(required = false) Boolean blocked,
			@RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
		return reader.find(new MemberReader.Filter(q, status, kycStatus, blocked, from, to));
	}

	@RequirePermission(Permission.MEMBERS_VIEW)
	@GetMapping("/members/{memberId}")
	AdminMember get(@PathVariable String memberId) {
		return reader.getForAdmin(code(memberId));
	}

	@RequirePermission({ Permission.MEMBERS_CREATE, Permission.MEMBERS_CREDENTIALS })
	@PostMapping("/members")
	@ResponseStatus(HttpStatus.CREATED)
	MemberService.Created create(@AuthenticationPrincipal CurrentUser admin, @RequestBody CreateRequest body) {
		return members.create(admin, body.profile(), body.login());
	}

	@RequirePermission(Permission.MEMBERS_EDIT)
	@PatchMapping("/members/{memberId}")
	AdminMember update(@AuthenticationPrincipal CurrentUser admin, @PathVariable String memberId,
			@RequestBody ProfileInput changes) {
		return members.updateByAdmin(admin, code(memberId), changes);
	}

	@RequirePermission(Permission.MEMBERS_CREDENTIALS)
	@PostMapping("/members/{memberId}/password")
	Credentials resetPassword(@AuthenticationPrincipal CurrentUser admin, @PathVariable String memberId,
			@RequestBody(required = false) LoginInput login) {
		return members.resetPassword(admin, code(memberId), login);
	}

	@RequirePermission(Permission.MEMBERS_ACCESS)
	@PutMapping("/members/{memberId}/restrictions")
	AdminMember restrict(@AuthenticationPrincipal CurrentUser admin, @PathVariable String memberId,
			@RequestBody Restrictions restrictions) {
		return members.restrict(admin, code(memberId), restrictions);
	}

	@RequirePermission(Permission.MEMBERS_ACCESS)
	@PutMapping("/members/{memberId}/status")
	AdminMember setStatus(@AuthenticationPrincipal CurrentUser admin, @PathVariable String memberId,
			@RequestBody StatusRequest body) {
		return members.setStatus(admin, code(memberId), body.status());
	}

	@RequirePermission(Permission.JOIN_REQUESTS_REVIEW)
	@GetMapping("/join-requests")
	List<JoinRequests.JoinRequest> joinRequests() {
		return joinRequests.all();
	}

	@RequirePermission({ Permission.JOIN_REQUESTS_REVIEW, Permission.MEMBERS_CREATE })
	@PostMapping("/join-requests/{id}/approve")
	JoinRequests.Approved approve(@AuthenticationPrincipal CurrentUser admin, @PathVariable String id,
			@RequestBody(required = false) LoginInput login) {
		return joinRequests.approve(admin, id, login);
	}

	@RequirePermission(Permission.JOIN_REQUESTS_REVIEW)
	@PostMapping("/join-requests/{id}/reject")
	JoinRequests.JoinRequest reject(@AuthenticationPrincipal CurrentUser admin, @PathVariable String id,
			@Valid @RequestBody RemarkRequest body) {
		return joinRequests.reject(admin, id, body.remark());
	}

	@RequirePermission(Permission.KYC_REVIEW)
	@GetMapping("/kyc")
	List<MemberView> kycRequests(@RequestParam(required = false) String status) {
		return reader.withKyc(status);
	}

	@RequirePermission(Permission.KYC_REVIEW)
	@PutMapping("/kyc/{memberId}")
	MemberView reviewKyc(@AuthenticationPrincipal CurrentUser admin, @PathVariable String memberId,
			@RequestBody KycReview body) {
		return kyc.review(admin, code(memberId), body.status(), body.documentId(), body.remark());
	}

	private static String code(String memberId) {
		return memberId.trim().toUpperCase(Locale.ROOT);
	}

}
