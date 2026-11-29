package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.dto.CheckInDtos.*;
import edu.cit.balacy.MaraMate.dto.ReservationDtos.RoomRef;
import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Door check-in (FR-049 to FR-054). Check-in staff and administrators can work any event; an organizer only their own.
 * A scan locks the ticket row, so two phones scanning the same code at once cannot both be admitted (FR-050).
 */
@Service
@Transactional
public class CheckInService {

	private final MarathonEventRepository events;
	private final TicketRepository tickets;
	private final CheckInRepository checkIns;
	private final ReservationRepository reservations;
	private final UserRepository users;
	private final TicketService ticketService;

	public CheckInService(MarathonEventRepository events, TicketRepository tickets, CheckInRepository checkIns,
						  ReservationRepository reservations, UserRepository users, TicketService ticketService) {
		this.events = events;
		this.tickets = tickets;
		this.checkIns = checkIns;
		this.reservations = reservations;
		this.users = users;
		this.ticketService = ticketService;
	}

	@Transactional(readOnly = true)
	public List<CheckInEvent> events(Long userId, Role role) {
		return events.findByStatusAndEndTimeAfterOrderByStartTimeAsc(EventStatus.PUBLISHED, Instant.now()).stream()
				.filter(e -> role != Role.ORGANIZER || e.getOwner().getId().equals(userId))
				.map(e -> new CheckInEvent(e.getId(), e.getTitle(), e.getStartTime(), e.getVenue().getName(),
						confirmedGuests(e.getId()), checkedIn(e.getId())))
				.toList();
	}

	@Transactional(readOnly = true)
	public Stats stats(Long userId, Role role, Long eventId) {
		MarathonEvent e = accessible(userId, role, eventId);
		return new Stats(checkedIn(e.getId()), confirmedGuests(e.getId()));
	}

	public ScanResponse scan(Long staffId, Role role, ScanRequest req) {
		MarathonEvent event = accessible(staffId, role, req.eventId());
		User staff = users.getReferenceById(staffId);
		String token = req.token().trim();

		Optional<Ticket> found = tickets.findByQrTokenForUpdate(token);
		if (found.isEmpty()) {
			return log(event, null, staff, "INVALID", "This code is not a MaraMate ticket.", null);
		}
		Ticket ticket = found.get();
		Reservation r = ticket.getReservation();

		if (!r.getEvent().getId().equals(event.getId())) {
			return log(event, ticket, staff, "INVALID",
					"This ticket is for a different marathon (" + r.getEvent().getTitle() + ").", null);
		}
		if (r.getStatus() != ReservationStatus.CONFIRMED || ticket.getStatus() == TicketStatus.VOID) {
			return log(event, ticket, staff, "INVALID",
					"This reservation is not valid any more (it was cancelled).", null);
		}
		if (ticket.getStatus() == TicketStatus.USED) {
			return log(event, ticket, staff, "ALREADY_USED",
					"This ticket was already scanned.", ticket);
		}
		ticket.setStatus(TicketStatus.USED);
		ticket.setUsedAt(Instant.now());
		ticket.setUsedBy(staff);
		tickets.save(ticket);
		return log(event, ticket, staff, "VALID", "Welcome! Let them in.", ticket);
	}

	private ScanResponse log(MarathonEvent event, Ticket ticket, User staff, String result, String message, Ticket shown) {
		CheckIn row = new CheckIn();
		row.setEvent(event);
		row.setTicket(ticket);
		row.setStaff(staff);
		row.setResult(result);
		checkIns.save(row);

		long in = checkedIn(event.getId());
		long total = confirmedGuests(event.getId());
		if (shown == null) {
			return new ScanResponse(result, message, null, List.of(), null, null, null, in, total);
		}
		Reservation r = shown.getReservation();
		return new ScanResponse(result, message, r.getUser().getFullName(), ticketService.seatLabels(r),
				r.getRoom() == null ? null : new RoomRef(r.getRoom().getId(), r.getRoom().getName()),
				r.getGroupSize(), shown.getUsedAt(), in, total);
	}

	private MarathonEvent accessible(Long userId, Role role, Long eventId) {
		MarathonEvent e = events.findById(eventId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Marathon not found."));
		if (role == Role.ORGANIZER && !e.getOwner().getId().equals(userId)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "You can only check in guests for your own marathons.");
		}
		return e;
	}

	private long checkedIn(Long eventId) {
		return tickets.sumGuestsByStatus(eventId, TicketStatus.USED);
	}

	private long confirmedGuests(Long eventId) {
		return reservations.sumGuests(eventId, ReservationStatus.CONFIRMED);
	}
}
