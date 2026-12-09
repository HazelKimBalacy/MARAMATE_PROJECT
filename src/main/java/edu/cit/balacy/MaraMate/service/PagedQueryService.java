package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.dto.AdminDtos.AdminPaymentView;
import edu.cit.balacy.MaraMate.dto.AdminDtos.AdminUserView;
import edu.cit.balacy.MaraMate.dto.AdminDtos.AuditView;
import edu.cit.balacy.MaraMate.dto.AdminDtos.SmsLogView;
import edu.cit.balacy.MaraMate.dto.EventDtos.EventSummary;
import edu.cit.balacy.MaraMate.dto.EventDtos.OrganizerEventSummary;
import edu.cit.balacy.MaraMate.dto.PageResponse;
import edu.cit.balacy.MaraMate.dto.ReservationDtos.ReservationView;
import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.model.AccountStatus;
import edu.cit.balacy.MaraMate.model.Role;
import edu.cit.balacy.MaraMate.repository.AuditLogRepository;
import edu.cit.balacy.MaraMate.repository.PaymentRepository;
import edu.cit.balacy.MaraMate.repository.ReservationRepository;
import edu.cit.balacy.MaraMate.repository.SmsNotificationRepository;
import edu.cit.balacy.MaraMate.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Hardening: paged versions of the list endpoints whose data grows over time. Lists the database can page are paged
 * there (reservations, users, payments, SMS and audit logs); the public and organizer marathon lists are already
 * filtered to a bounded set, so those are paged after filtering. The original list endpoints are unchanged.
 */
@Service
@Transactional(readOnly = true)
public class PagedQueryService {

	public static final int DEFAULT_SIZE = 20;
	public static final int MAX_SIZE = 100;

	private final ReservationRepository reservations;
	private final UserRepository users;
	private final PaymentRepository payments;
	private final SmsNotificationRepository smsLogs;
	private final AuditLogRepository auditLogs;
	private final ReservationService reservationService;
	private final PublicEventService publicEvents;
	private final EventService organizerEvents;

	public PagedQueryService(ReservationRepository reservations, UserRepository users, PaymentRepository payments,
							 SmsNotificationRepository smsLogs, AuditLogRepository auditLogs,
							 ReservationService reservationService, PublicEventService publicEvents,
							 EventService organizerEvents) {
		this.reservations = reservations;
		this.users = users;
		this.payments = payments;
		this.smsLogs = smsLogs;
		this.auditLogs = auditLogs;
		this.reservationService = reservationService;
		this.publicEvents = publicEvents;
		this.organizerEvents = organizerEvents;
	}

	/** Checks page and size and returns a newest-first request. page is 0-based; size is 1 to 100. */
	public static Pageable newestFirst(int page, int size) {
		check(page, size);
		return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
	}

	static void check(int page, int size) {
		if (page < 0) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Page must be 0 or more.", "page");
		}
		if (size < 1 || size > MAX_SIZE) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Page size must be between 1 and " + MAX_SIZE + ".", "size");
		}
	}

	/** Only the caller's own reservations: the user id comes from the token, never from the request. */
	public PageResponse<ReservationView> myReservations(Long userId, int page, int size) {
		return PageResponse.of(reservations.findByUserId(userId, newestFirst(page, size)), reservationService::view);
	}

	public PageResponse<EventSummary> publicEvents(String q, String theme, String venue, String date, int page, int size) {
		check(page, size);
		return PageResponse.slice(publicEvents.list(q, theme, venue, date), page, size);
	}

	public PageResponse<OrganizerEventSummary> organizerEvents(Long ownerId, int page, int size) {
		check(page, size);
		return PageResponse.slice(organizerEvents.list(ownerId), page, size);
	}

	public PageResponse<AdminUserView> users(String status, String role, int page, int size) {
		return PageResponse.of(users.search(parse(AccountStatus.class, status, "account status"),
						parse(Role.class, role, "role"), newestFirst(page, size)),
				u -> new AdminUserView(u.getId(), u.getFullName(), u.getEmail(), u.getMobileNumber(), u.getRole(),
						u.getStatus(), u.getCreatedAt()));
	}

	public PageResponse<AdminPaymentView> payments(int page, int size) {
		return PageResponse.of(payments.findAll(newestFirst(page, size)),
				p -> new AdminPaymentView(p.getId(), p.getReservation().getReference(),
						p.getReservation().getEvent().getTitle(), p.getReservation().getUser().getFullName(),
						p.getAmount(), p.getMethod(), p.getStatus(), p.isNeedsReview(), p.getCreatedAt()));
	}

	public PageResponse<SmsLogView> smsLogs(int page, int size) {
		return PageResponse.of(smsLogs.findAll(newestFirst(page, size)),
				s -> new SmsLogView(s.getId(), s.getRecipient(), s.getType(), s.getStatus(), s.getAttempts(),
						s.getMessage(), s.getError(), s.getCreatedAt(), s.getSentAt()));
	}

	public PageResponse<AuditView> auditLogs(int page, int size) {
		return PageResponse.of(auditLogs.findAll(newestFirst(page, size)),
				a -> new AuditView(a.getId(), a.getActor() == null ? null : a.getActor().getEmail(), a.getAction(),
						a.getEntityType(), a.getEntityId(), a.getDetails(), a.getCreatedAt()));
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
