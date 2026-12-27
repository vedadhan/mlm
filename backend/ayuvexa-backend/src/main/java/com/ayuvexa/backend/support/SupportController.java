package com.ayuvexa.backend.support;

import java.util.List;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.PublicEndpoint;
import com.ayuvexa.backend.auth.RateLimiter;
import com.ayuvexa.backend.auth.RequirePermission;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class SupportController {

	private final Tickets tickets;
	private final Enquiries enquiries;
	private final RateLimiter limiter;

	SupportController(Tickets tickets, Enquiries enquiries, RateLimiter limiter) {
		this.tickets = tickets;
		this.enquiries = enquiries;
		this.limiter = limiter;
	}

	record Message(String message) {
	}

	record ReplyRequest(String reply) {
	}

	@PublicEndpoint
	@PostMapping("/enquiries")
	Message enquire(@RequestBody Enquiries.EnquiryInput body, HttpServletRequest request) {
		limiter.check(RateLimiter.Action.ENQUIRY, request);
		enquiries.send(body);
		return new Message("Thank you! Our team will get back to you shortly.");
	}

	@RequirePermission(Permission.SUPPORT_USE)
	@GetMapping("/members/{memberId}/tickets")
	List<Tickets.Ticket> mine(@AuthenticationPrincipal CurrentUser user) {
		return tickets.of(user.code());
	}

	@RequirePermission(Permission.SUPPORT_USE)
	@PostMapping("/members/{memberId}/tickets")
	@ResponseStatus(HttpStatus.CREATED)
	Tickets.Ticket create(@AuthenticationPrincipal CurrentUser user, @RequestBody Tickets.TicketInput body) {
		return tickets.create(user.code(), body);
	}

	@RequirePermission(Permission.SUPPORT_MANAGE)
	@GetMapping("/admin/tickets")
	List<Tickets.Ticket> all(@RequestParam(required = false) String kind, @RequestParam(required = false) String status) {
		return tickets.all(kind, status);
	}

	@RequirePermission(Permission.SUPPORT_MANAGE)
	@PostMapping("/admin/tickets/{id}/reply")
	Tickets.Ticket reply(@AuthenticationPrincipal CurrentUser admin, @PathVariable String id, @RequestBody ReplyRequest body) {
		return tickets.reply(admin, id, body.reply());
	}

	@RequirePermission(Permission.ENQUIRIES_MANAGE)
	@GetMapping("/admin/enquiries")
	List<Enquiries.Enquiry> enquiries() {
		return enquiries.all();
	}

	@RequirePermission(Permission.ENQUIRIES_MANAGE)
	@PostMapping("/admin/enquiries/{id}/reply")
	Enquiries.Enquiry replyToEnquiry(@AuthenticationPrincipal CurrentUser admin, @PathVariable String id,
			@RequestBody(required = false) ReplyRequest body) {
		return enquiries.reply(admin, id, body == null ? null : body.reply());
	}

}
