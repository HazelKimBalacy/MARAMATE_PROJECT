package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.dto.DashboardDtos.*;
import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.*;
import edu.cit.balacy.MaraMate.util.Csv;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** The organizer's live view of one marathon: capacity, reservations, revenue, attendance (FR-061 to FR-065). */
@Service
@Transactional(readOnly = true)
public class DashboardService {

	private final MarathonEventRepository events;
	private final SeatRepository seats;
	private final RoomRepository rooms;
	private final ReservationRepository reservations;
	private final ReservationSeatRepository reservationSeats;
	private final PaymentRepository payments;
	private final TicketRepository tickets;

	public DashboardService(MarathonEventRepository events, SeatRepository seats, RoomRepository rooms,
							ReservationRepository reservations, ReservationSeatRepository reservationSeats,
							PaymentRepository payments, TicketRepository tickets) {
		this.events = events;
		this.seats = seats;
		this.rooms = rooms;
		this.reservations = reservations;
		this.reservationSeats = reservationSeats;
		this.payments = payments;
		this.tickets = tickets;
	}

	/** status and q filter the reservation list only (FR-064); the totals always cover the whole event. */
	public Dashboard dashboard(Long ownerId, Long eventId, String status, String q) {
		MarathonEvent e = owned(ownerId, eventId);
		ReservationStatus wanted = parseStatus(status);
		String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);

		Map<ReservationStatus, Long> byStatus = new EnumMap<>(ReservationStatus.class);
		for (ReservationStatus s : ReservationStatus.values()) {
			byStatus.put(s, reservations.countByEventIdAndStatus(e.getId(), s));
		}
		Capacity capacity = new Capacity(
				e.getReservationType() == ReservationType.ROOMS ? 0 : seats.countByVenueIdAndAvailableTrue(e.getVenue().getId()),
				reservationSeats.countByEventIdAndActiveKeyIsNotNull(e.getId()),
				e.getReservationType() == ReservationType.SEATS ? 0 : rooms.countByVenueIdAndActiveTrue(e.getVenue().getId()),
				reservations.countActiveRooms(e.getId()));

		long confirmed = reservations.sumGuests(e.getId(), ReservationStatus.CONFIRMED);
		long in = tickets.sumGuestsByStatus(e.getId(), TicketStatus.USED);

		List<PaymentRow> paymentRows = payments.findByReservationEventIdOrderByCreatedAtDesc(e.getId()).stream()
				.map(p -> new PaymentRow(p.getId(), p.getReservation().getReference(), p.getReservation().getUser().getFullName(),
						p.getAmount(), p.getMethod(), p.getStatus(), p.isNeedsReview(), p.getCreatedAt(), p.getPaidAt()))
				.toList();

		return new Dashboard(new EventInfo(e.getId(), e.getTitle(), e.getStartTime(), e.getStatus()), capacity, byStatus,
				payments.sumAmount(e.getId(), PaymentStatus.PAID), in, confirmed, Math.max(0, confirmed - in),
				paymentRows, reservationRows(e, wanted, needle));
	}

	/** CSV of every reservation with its payment status (FR-065). */
	public String exportCsv(Long ownerId, Long eventId) {
		MarathonEvent e = owned(ownerId, eventId);
		Map<Long, Payment> latest = new HashMap<>();
		for (Payment p : payments.findByReservationEventIdOrderByCreatedAtDesc(e.getId())) {
			latest.putIfAbsent(p.getReservation().getId(), p); // newest first, so the first one wins
		}
		StringBuilder csv = new StringBuilder();
		csv.append(Csv.row("Reference", "Guest", "Email", "Mobile", "Seats or room", "Guests", "Amount (PHP)",
				"Reservation status", "Payment status", "Payment method", "Needs refund review", "Reserved at"));
		for (ReservationRow r : reservationRows(e, null, "")) {
			Payment p = latest.get(r.id());
			csv.append(Csv.row(r.reference(), r.guestName(), r.guestEmail(), r.guestMobile(),
					r.room() != null ? r.room() : String.join(" ", r.seats()), r.groupSize(), r.amount(), r.status(),
					p == null ? "" : p.getStatus(), p == null ? "" : p.getMethod(),
					p != null && p.isNeedsReview() ? "YES" : "", r.createdAt()));
		}
		return csv.toString();
	}

	private List<ReservationRow> reservationRows(MarathonEvent e, ReservationStatus wanted, String needle) {
		Map<Long, List<Seat>> seatsByReservation = new HashMap<>();
		for (ReservationSeat rs : reservationSeats.findByEventId(e.getId())) {
			seatsByReservation.computeIfAbsent(rs.getReservation().getId(), k -> new ArrayList<>()).add(rs.getSeat());
		}
		List<ReservationRow> rows = new ArrayList<>();
		for (Reservation r : reservations.findByEventIdOrderByCreatedAtDesc(e.getId())) {
			if (wanted != null && r.getStatus() != wanted) {
				continue;
			}
			User u = r.getUser();
			if (!needle.isEmpty() && !u.getFullName().toLowerCase(Locale.ROOT).contains(needle)
					&& !r.getReference().toLowerCase(Locale.ROOT).contains(needle)) {
				continue;
			}
			List<String> labels = seatsByReservation.getOrDefault(r.getId(), List.of()).stream()
					.sorted(Comparator.comparing(Seat::getRowLabel).thenComparingInt(Seat::getSeatNumber))
					.map(Seat::getLabel).toList();
			rows.add(new ReservationRow(r.getId(), r.getReference(), u.getFullName(), u.getEmail(), u.getMobileNumber(),
					r.getStatus(), labels, r.getRoom() == null ? null : r.getRoom().getName(), r.getGroupSize(),
					r.getAmount(), r.getCreatedAt()));
		}
		return rows;
	}

	private MarathonEvent owned(Long ownerId, Long eventId) {
		return events.findByIdAndOwnerId(eventId, ownerId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Marathon not found."));
	}

	private static ReservationStatus parseStatus(String status) {
		if (status == null || status.isBlank()) {
			return null;
		}
		try {
			return ReservationStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException ex) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown reservation status.");
		}
	}
}
