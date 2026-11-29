package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.dto.ReservationDtos.RoomRef;
import edu.cit.balacy.MaraMate.dto.ReservationDtos.TicketEvent;
import edu.cit.balacy.MaraMate.dto.ReservationDtos.TicketView;
import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.ReservationRepository;
import edu.cit.balacy.MaraMate.repository.ReservationSeatRepository;
import edu.cit.balacy.MaraMate.repository.TicketRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;

/** QR e-tickets (FR-047, FR-048). The QR holds a 256-bit random token and nothing personal (NFR-012). */
@Service
public class TicketService {

	private static final SecureRandom RANDOM = new SecureRandom();

	private final TicketRepository tickets;
	private final ReservationRepository reservations;
	private final ReservationSeatRepository reservationSeats;

	public TicketService(TicketRepository tickets, ReservationRepository reservations,
						 ReservationSeatRepository reservationSeats) {
		this.tickets = tickets;
		this.reservations = reservations;
		this.reservationSeats = reservationSeats;
	}

	/** Creates the ticket of a confirmed reservation. Safe to call twice. Runs inside the confirming transaction. */
	public Ticket issue(Reservation reservation) {
		return tickets.findByReservationId(reservation.getId()).orElseGet(() -> {
			Ticket t = new Ticket();
			t.setReservation(reservation);
			t.setQrToken(newToken());
			t.setStatus(TicketStatus.VALID);
			return tickets.save(t);
		});
	}

	@Transactional(readOnly = true)
	public TicketView forOwner(Long userId, Long reservationId) {
		Reservation r = reservations.findById(reservationId)
				.filter(x -> x.getUser().getId().equals(userId))
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Reservation not found."));
		if (r.getStatus() != ReservationStatus.CONFIRMED) {
			throw new ApiException(HttpStatus.CONFLICT, "Your e-ticket is available once the reservation is confirmed.");
		}
		Ticket t = tickets.findByReservationId(r.getId())
				.orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "Your e-ticket is being prepared. Please try again in a moment."));
		MarathonEvent e = r.getEvent();
		return new TicketView(t.getId(), t.getQrToken(), t.getStatus(), r.getReference(), r.getUser().getFullName(),
				new TicketEvent(e.getId(), e.getTitle(), e.getStartTime(), e.getVenue().getName(), e.getVenue().getAddress()),
				seatLabels(r), r.getRoom() == null ? null : new RoomRef(r.getRoom().getId(), r.getRoom().getName()),
				r.getGroupSize());
	}

	List<String> seatLabels(Reservation r) {
		return reservationSeats.findByReservationId(r.getId()).stream()
				.map(ReservationSeat::getSeat)
				.sorted(Comparator.comparing(Seat::getRowLabel).thenComparingInt(Seat::getSeatNumber))
				.map(Seat::getLabel)
				.toList();
	}

	static String newToken() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}
}
