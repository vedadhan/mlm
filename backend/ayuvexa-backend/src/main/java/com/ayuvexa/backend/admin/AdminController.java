package com.ayuvexa.backend.admin;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Permission;
import com.ayuvexa.backend.auth.RequirePermission;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Dashboard, master lists, plan settings and the audit log. */
@RestController
@RequestMapping("/admin")
class AdminController {

	private final AdminDashboard dashboard;
	private final Masters masters;
	private final SettingsAdmin settings;
	private final AuditReport audit;

	AdminController(AdminDashboard dashboard, Masters masters, SettingsAdmin settings, AuditReport audit) {
		this.dashboard = dashboard;
		this.masters = masters;
		this.settings = settings;
		this.audit = audit;
	}

	@RequirePermission(Permission.ADMIN_DASHBOARD)
	@GetMapping("/dashboard")
	AdminDashboard.Dashboard dashboard() {
		return dashboard.load();
	}

	@RequirePermission(Permission.MASTERS_MANAGE)
	@GetMapping("/masters")
	Masters.All masters() {
		return masters.all();
	}

	@RequirePermission(Permission.MASTERS_MANAGE)
	@PostMapping("/masters/{kind}")
	@ResponseStatus(HttpStatus.CREATED)
	Record create(@AuthenticationPrincipal CurrentUser admin, @PathVariable String kind, @RequestBody Masters.Input body) {
		return masters.save(admin, Masters.Kind.parse(kind), null, body);
	}

	@RequirePermission(Permission.MASTERS_MANAGE)
	@PutMapping("/masters/{kind}/{id}")
	Record update(@AuthenticationPrincipal CurrentUser admin, @PathVariable String kind, @PathVariable String id,
			@RequestBody Masters.Input body) {
		return masters.save(admin, Masters.Kind.parse(kind), id, body);
	}

	@RequirePermission(Permission.MASTERS_MANAGE)
	@PostMapping("/masters/{kind}/{id}/toggle")
	Record toggle(@AuthenticationPrincipal CurrentUser admin, @PathVariable String kind, @PathVariable String id) {
		return masters.toggle(admin, Masters.Kind.parse(kind), id);
	}

	@RequirePermission(Permission.MASTERS_MANAGE)
	@GetMapping("/settings")
	Map<String, Object> settings() {
		return settings.all();
	}

	@RequirePermission(Permission.MASTERS_MANAGE)
	@PutMapping("/settings")
	Map<String, Object> changeSettings(@AuthenticationPrincipal CurrentUser admin, @RequestBody Map<String, Object> body) {
		return settings.change(admin, body);
	}

	@RequirePermission(Permission.MASTERS_MANAGE)
	@GetMapping("/audit-log")
	List<AuditReport.Entry> auditLog(@RequestParam(required = false) String entity,
			@RequestParam(required = false) String user, @RequestParam(required = false) LocalDate from,
			@RequestParam(required = false) LocalDate to) {
		return audit.find(entity, user, from, to);
	}

}
