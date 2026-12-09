package edu.cit.balacy.MaraMate.controller;

import edu.cit.balacy.MaraMate.dto.AdminDtos.AdminPaymentView;
import edu.cit.balacy.MaraMate.dto.AdminDtos.AdminUserView;
import edu.cit.balacy.MaraMate.dto.AdminDtos.AuditView;
import edu.cit.balacy.MaraMate.dto.AdminDtos.SmsLogView;
import edu.cit.balacy.MaraMate.dto.EventDtos.EventSummary;
import edu.cit.balacy.MaraMate.dto.EventDtos.OrganizerEventSummary;
import edu.cit.balacy.MaraMate.dto.PageResponse;
import edu.cit.balacy.MaraMate.dto.ReservationDtos.ReservationView;
import edu.cit.balacy.MaraMate.service.PagedQueryService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Hardening: paginated list endpoints, ?page=0&size=20 (size at most 100). Each path sits under the same prefix as the
 * list it pages, so the role rules in SecurityConfig apply unchanged:
 * /api/events/paged is public, /api/reservations/paged is moviegoer only, /api/organizer/** organizer only, and
 * /api/admin/** administrator only.
 */
@RestController
@RequestMapping("/api")
public class PagedListController {

	private static final String PAGE = "0";
	private static final String SIZE = "20";

	private final PagedQueryService paged;

	public PagedListController(PagedQueryService paged) {
		this.paged = paged;
	}

	@GetMapping("/events/paged")
	public PageResponse<EventSummary> events(@RequestParam(required = false) String q,
											 @RequestParam(required = false) String theme,
											 @RequestParam(required = false) String venue,
											 @RequestParam(required = false) String date,
											 @RequestParam(defaultValue = PAGE) int page,
											 @RequestParam(defaultValue = SIZE) int size) {
		return paged.publicEvents(q, theme, venue, date, page, size);
	}

	@GetMapping("/reservations/paged")
	public PageResponse<ReservationView> myReservations(@AuthenticationPrincipal Jwt jwt,
														@RequestParam(defaultValue = PAGE) int page,
														@RequestParam(defaultValue = SIZE) int size) {
		return paged.myReservations(Principals.id(jwt), page, size);
	}

	@GetMapping("/organizer/events/paged")
	public PageResponse<OrganizerEventSummary> organizerEvents(@AuthenticationPrincipal Jwt jwt,
															   @RequestParam(defaultValue = PAGE) int page,
															   @RequestParam(defaultValue = SIZE) int size) {
		return paged.organizerEvents(Principals.id(jwt), page, size);
	}

	@GetMapping("/admin/users/paged")
	public PageResponse<AdminUserView> users(@RequestParam(required = false) String status,
											 @RequestParam(required = false) String role,
											 @RequestParam(defaultValue = PAGE) int page,
											 @RequestParam(defaultValue = SIZE) int size) {
		return paged.users(status, role, page, size);
	}

	@GetMapping("/admin/payments/paged")
	public PageResponse<AdminPaymentView> payments(@RequestParam(defaultValue = PAGE) int page,
												   @RequestParam(defaultValue = SIZE) int size) {
		return paged.payments(page, size);
	}

	@GetMapping("/admin/sms-logs/paged")
	public PageResponse<SmsLogView> smsLogs(@RequestParam(defaultValue = PAGE) int page,
											@RequestParam(defaultValue = SIZE) int size) {
		return paged.smsLogs(page, size);
	}

	@GetMapping("/admin/audit-logs/paged")
	public PageResponse<AuditView> auditLogs(@RequestParam(defaultValue = PAGE) int page,
											 @RequestParam(defaultValue = SIZE) int size) {
		return paged.auditLogs(page, size);
	}
}
