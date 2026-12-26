package com.ayuvexa.backend.network;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.RequirePermission;
import com.ayuvexa.backend.common.DateRange;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.compensation.BvSummaries;
import com.ayuvexa.backend.compensation.BvSummaries.BvSummary;
import com.ayuvexa.backend.network.TeamReports.DownlineMember;
import com.ayuvexa.backend.network.TeamReports.Level;
import com.ayuvexa.backend.network.TeamReports.Root;
import com.ayuvexa.backend.network.TeamReports.TreeNode;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Genealogy for members (their own downline) and administrators (anyone's). */
@RestController
class TeamController {

	private final BinaryTree tree;
	private final TeamReports reports;
	private final BvSummaries bv;

	TeamController(BinaryTree tree, TeamReports reports, BvSummaries bv) {
		this.tree = tree;
		this.reports = reports;
		this.bv = bv;
	}

	record MemberName(String id, String name) {
	}

	record LevelReport(MemberName member, List<Level> levels) {
	}

	@RequirePermission(Permission.TEAM_VIEW)
	@GetMapping("/team/tree/{rootId}")
	TreeNode tree(@AuthenticationPrincipal CurrentUser user, @PathVariable String rootId,
			@RequestParam(defaultValue = "3") int depth) {
		String root = code(rootId);
		if (!tree.isInDownline(user.code(), root)) {
			throw ApiException.forbidden("This member is not in your downline");
		}
		return reports.tree(root, depth);
	}

	@RequirePermission(Permission.TEAM_VIEW)
	@GetMapping("/members/{memberId}/downline")
	List<DownlineMember> downline(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(defaultValue = "all") String side) {
		return reports.downline(user.code(), side);
	}

	@RequirePermission(Permission.TEAM_VIEW)
	@GetMapping("/members/{memberId}/direct")
	List<MemberSummary> direct(@AuthenticationPrincipal CurrentUser user, @RequestParam(required = false) String status,
			@RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
		return reports.direct(user.code(), status, new DateRange(from, to));
	}

	@RequirePermission(Permission.TEAM_VIEW)
	@GetMapping("/members/{memberId}/levels")
	List<Level> levels(@AuthenticationPrincipal CurrentUser user, @RequestParam(required = false) LocalDate from,
			@RequestParam(required = false) LocalDate to) {
		return reports.levels(user.code(), new DateRange(from, to));
	}

	@RequirePermission(Permission.TEAM_VIEW)
	@GetMapping("/members/{memberId}/bv-summary")
	BvSummary bvSummary(@AuthenticationPrincipal CurrentUser user) {
		return bv.of(user.code(), !user.restrictions().payout());
	}

	@RequirePermission(Permission.GENEALOGY_VIEW)
	@GetMapping("/admin/genealogy/roots")
	List<Root> roots() {
		return reports.roots();
	}

	@RequirePermission(Permission.GENEALOGY_VIEW)
	@GetMapping("/admin/genealogy/{memberId}")
	TreeNode anyTree(@PathVariable String memberId, @RequestParam(defaultValue = "3") int depth) {
		return reports.tree(code(memberId), depth);
	}

	@RequirePermission(Permission.GENEALOGY_VIEW)
	@GetMapping("/admin/genealogy/{memberId}/levels")
	LevelReport anyLevels(@PathVariable String memberId, @RequestParam(required = false) LocalDate from,
			@RequestParam(required = false) LocalDate to) {
		MemberSummary member = reports.tree(code(memberId), 0).member();
		return new LevelReport(new MemberName(member.id(), member.name()), reports.levels(member.id(), new DateRange(from, to)));
	}

	@RequirePermission(Permission.GENEALOGY_VIEW)
	@GetMapping("/admin/genealogy/{memberId}/bv-summary")
	BvSummary anyBvSummary(@PathVariable String memberId) {
		return bv.of(code(memberId), true);
	}

	private static String code(String memberId) {
		return memberId.trim().toUpperCase(Locale.ROOT);
	}

}
