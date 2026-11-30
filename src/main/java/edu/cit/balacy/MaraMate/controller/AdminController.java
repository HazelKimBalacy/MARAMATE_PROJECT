package edu.cit.balacy.MaraMate.controller;

import edu.cit.balacy.MaraMate.dto.AdminDtos.*;
import edu.cit.balacy.MaraMate.service.AdminService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Administrator only (FR-067 to FR-070). */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

	private final AdminService admin;

	public AdminController(AdminService admin) {
		this.admin = admin;
	}

	@GetMapping("/users")
	public List<AdminUserView> users(@RequestParam(required = false) String status,
									 @RequestParam(required = false) String role) {
		return admin.users(status, role);
	}

	@PostMapping("/users/{id}/approve")
	public AdminUserView approve(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return admin.approve(Principals.id(jwt), id);
	}

	@PostMapping("/users/{id}/reject")
	public AdminUserView reject(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return admin.reject(Principals.id(jwt), id);
	}

	@PostMapping("/users/{id}/suspend")
	public AdminUserView suspend(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return admin.suspend(Principals.id(jwt), id);
	}

	@PostMapping("/users/{id}/reactivate")
	public AdminUserView reactivate(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return admin.reactivate(Principals.id(jwt), id);
	}

	@PostMapping("/staff")
	@ResponseStatus(HttpStatus.CREATED)
	public AdminUserView createStaff(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody StaffRequest req) {
		return admin.createStaff(Principals.id(jwt), req);
	}

	@GetMapping("/payments")
	public List<AdminPaymentView> payments() {
		return admin.payments();
	}

	@GetMapping("/sms-logs")
	public List<SmsLogView> smsLogs() {
		return admin.smsLogs();
	}

	@GetMapping("/audit-logs")
	public List<AuditView> auditLogs() {
		return admin.auditLogs();
	}
}
