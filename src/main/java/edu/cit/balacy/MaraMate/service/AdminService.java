package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.dto.AdminDtos.*;
import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/** Administrator tools: approve organizers, suspend accounts, create staff, see payments, SMS and audit logs (FR-006, FR-067 to FR-070). */
@Service
public class AdminService {

	private final UserRepository users;
	private final PaymentRepository payments;
	private final SmsNotificationRepository smsLogs;
	private final AuditLogRepository auditLogs;
	private final PasswordEncoder encoder;
	private final AuditService audit;

	public AdminService(UserRepository users, PaymentRepository payments, SmsNotificationRepository smsLogs,
						AuditLogRepository auditLogs, PasswordEncoder encoder, AuditService audit) {
		this.users = users;
		this.payments = payments;
		this.smsLogs = smsLogs;
		this.auditLogs = auditLogs;
		this.encoder = encoder;
		this.audit = audit;
	}

	@Transactional(readOnly = true)
	public List<AdminUserView> users(String status, String role) {
		AccountStatus wantedStatus = parse(AccountStatus.class, status, "account status");
		Role wantedRole = parse(Role.class, role, "role");
		return users.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream()
				.filter(u -> wantedStatus == null || u.getStatus() == wantedStatus)
				.filter(u -> wantedRole == null || u.getRole() == wantedRole)
				.map(AdminService::view)
				.toList();
	}

	@Transactional
	public AdminUserView approve(Long actorId, Long userId) {
		User u = lock(userId);
		if (u.getRole() != Role.ORGANIZER || u.getStatus() != AccountStatus.PENDING) {
			throw new ApiException(HttpStatus.CONFLICT, "Only an organizer waiting for approval can be approved.");
		}
		u.setStatus(AccountStatus.ACTIVE);
		users.save(u);
		audit.record(actorId, "APPROVE", "User", u.getId(), u.getEmail());
		return view(u);
	}

	@Transactional
	public AdminUserView reject(Long actorId, Long userId) {
		User u = lock(userId);
		if (u.getRole() != Role.ORGANIZER || u.getStatus() != AccountStatus.PENDING) {
			throw new ApiException(HttpStatus.CONFLICT, "Only an organizer waiting for approval can be rejected.");
		}
		u.setStatus(AccountStatus.REJECTED);
		users.save(u);
		audit.record(actorId, "REJECT", "User", u.getId(), u.getEmail());
		return view(u);
	}

	@Transactional
	public AdminUserView suspend(Long actorId, Long userId) {
		User u = lock(userId);
		if (u.getId().equals(actorId)) {
			throw new ApiException(HttpStatus.CONFLICT, "You cannot suspend your own account.");
		}
		if (u.getRole() == Role.ADMIN) {
			throw new ApiException(HttpStatus.CONFLICT, "Administrator accounts cannot be suspended.");
		}
		if (u.getStatus() != AccountStatus.ACTIVE) {
			throw new ApiException(HttpStatus.CONFLICT, "Only an active account can be suspended.");
		}
		u.setStatus(AccountStatus.SUSPENDED);
		users.save(u);
		audit.record(actorId, "SUSPEND", "User", u.getId(), u.getEmail());
		return view(u);
	}

	@Transactional
	public AdminUserView reactivate(Long actorId, Long userId) {
		User u = lock(userId);
		if (u.getStatus() != AccountStatus.SUSPENDED) {
			throw new ApiException(HttpStatus.CONFLICT, "Only a suspended account can be reactivated.");
		}
		u.setStatus(AccountStatus.ACTIVE);
		users.save(u);
		audit.record(actorId, "REACTIVATE", "User", u.getId(), u.getEmail());
		return view(u);
	}

	/** Staff cannot sign themselves up; an administrator creates them (FR-006). */
	@Transactional // Hardening: the account and its audit entry are saved together or not at all
	public AdminUserView createStaff(Long actorId, StaffRequest req) {
		String email = req.email().trim().toLowerCase(Locale.ROOT);
		if (users.existsByEmail(email)) {
			throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists.", "email");
		}
		User u = new User();
		u.setFullName(req.fullName().trim());
		u.setEmail(email);
		u.setMobileNumber(req.mobileNumber().trim());
		u.setPasswordHash(encoder.encode(req.password()));
		u.setRole(Role.CHECKIN_STAFF);
		u.setStatus(AccountStatus.ACTIVE);
		try {
			users.saveAndFlush(u);
		} catch (DataIntegrityViolationException e) {
			throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists.", "email");
		}
		audit.record(actorId, "CREATE_STAFF", "User", u.getId(), u.getEmail());
		return view(u);
	}

	@Transactional(readOnly = true)
	public List<AdminPaymentView> payments() {
		return payments.findTop500ByOrderByCreatedAtDesc().stream()
				.map(p -> new AdminPaymentView(p.getId(), p.getReservation().getReference(),
						p.getReservation().getEvent().getTitle(), p.getReservation().getUser().getFullName(),
						p.getAmount(), p.getMethod(), p.getStatus(), p.isNeedsReview(), p.getCreatedAt()))
				.toList();
	}

	@Transactional(readOnly = true)
	public List<SmsLogView> smsLogs() {
		return smsLogs.findTop500ByOrderByCreatedAtDesc().stream()
				.map(s -> new SmsLogView(s.getId(), s.getRecipient(), s.getType(), s.getStatus(), s.getAttempts(),
						s.getMessage(), s.getError(), s.getCreatedAt(), s.getSentAt()))
				.toList();
	}

	@Transactional(readOnly = true)
	public List<AuditView> auditLogs() {
		return auditLogs.findTop500ByOrderByCreatedAtDesc().stream()
				.map(a -> new AuditView(a.getId(), a.getActor() == null ? null : a.getActor().getEmail(), a.getAction(),
						a.getEntityType(), a.getEntityId(), a.getDetails(), a.getCreatedAt()))
				.toList();
	}

	private User lock(Long id) {
		return users.findByIdForUpdate(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found."));
	}

	private static AdminUserView view(User u) {
		return new AdminUserView(u.getId(), u.getFullName(), u.getEmail(), u.getMobileNumber(), u.getRole(),
				u.getStatus(), u.getCreatedAt());
	}

	private static <E extends Enum<E>> E parse(Class<E> type, String value, String what) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException ex) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown " + what + ".");
		}
	}
}
