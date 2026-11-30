package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.PaymentRepository;
import edu.cit.balacy.MaraMate.repository.ReservationRepository;
import edu.cit.balacy.MaraMate.repository.ReservationSeatRepository;
import edu.cit.balacy.MaraMate.repository.TicketRepository;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * State changes of a reservation: confirm, release (expire or cancel) and reactivate.
 *
 * <p>Every method here must run inside a transaction that already holds the reservation row lock
 * (ReservationRepository.findByIdForUpdate). That makes payment confirmation, the expiry job and cancellation
 * strictly one-at-a-time per reservation (NFR-007).
 */
@Component
public class ReservationLifecycle {

	private final ReservationRepository reservations;
	private final ReservationSeatRepository reservationSeats;
	private final PaymentRepository payments;
	private final TicketRepository tickets;
	private final TicketService ticketService;
	private final SmsService sms;

	public ReservationLifecycle(ReservationRepository reservations, ReservationSeatRepository reservationSeats,
								PaymentRepository payments, TicketRepository tickets,
								TicketService ticketService, SmsService sms) {
		this.reservations = reservations;
		this.reservationSeats = reservationSeats;
		this.payments = payments;
		this.tickets = tickets;
		this.ticketService = ticketService;
		this.sms = sms;
	}

	/** PENDING_PAYMENT or EXPIRED to CONFIRMED: issue the e-ticket and queue the confirmation SMS (FR-042, FR-047, FR-055). */
	public void confirm(Reservation r) {
		r.setStatus(ReservationStatus.CONFIRMED);
		r.setExpiresAt(null);
		reservations.save(r);
		ticketService.issue(r);
		sms.queueConfirmation(r);
	}

	/**
	 * Frees the seats or room and moves the reservation to EXPIRED or CANCELLED (FR-036, FR-043).
	 * Pending payment attempts are closed, and a ticket (if any) is voided.
	 */
	public void release(Reservation r, ReservationStatus target) {
		List<ReservationSeat> held = reservationSeats.findByReservationId(r.getId());
		for (ReservationSeat rs : held) {
			rs.setActiveKey(null);
		}
		reservationSeats.saveAll(held);
		r.setActiveRoomKey(null);
		r.setStatus(target);
		reservations.save(r);

		for (Payment p : payments.findByReservationIdOrderByCreatedAtDesc(r.getId())) {
			if (p.getStatus() == PaymentStatus.PENDING) {
				p.setStatus(PaymentStatus.EXPIRED);
				payments.save(p);
			}
		}
		tickets.findByReservationId(r.getId()).ifPresent(t -> {
			if (t.getStatus() == TicketStatus.VALID) {
				t.setStatus(TicketStatus.VOID);
				tickets.save(t);
			}
		});
	}

	/**
	 * A payment arrived after the hold expired (FR-044): take the seats or room back if nobody else has them.
	 * Returns false when something is already taken. The unique keys still protect against a race: if another
	 * reservation wins the seat at the same instant, the flush fails and the caller flags the payment for review.
	 */
	public boolean reactivate(Reservation r) {
		List<ReservationSeat> held = reservationSeats.findByReservationId(r.getId());
		List<Long> seatIds = held.stream().map(rs -> rs.getSeat().getId()).toList();
		if (!seatIds.isEmpty() && !reservationSeats.findActiveSeatIds(r.getEvent().getId(), seatIds).isEmpty()) {
			return false;
		}
		if (r.getRoom() != null) {
			String key = r.getEvent().getId() + ":" + r.getRoom().getId();
			boolean taken = reservations.findActiveRooms(r.getEvent().getId()).stream()
					.anyMatch(row -> r.getRoom().getId().equals(row[0]));
			if (taken) {
				return false;
			}
			r.setActiveRoomKey(key);
			reservations.saveAndFlush(r);
		}
		for (ReservationSeat rs : held) {
			rs.setActiveKey(ReservationSeat.keyFor(r.getEvent().getId(), rs.getSeat().getId()));
		}
		reservationSeats.saveAllAndFlush(held);
		return true;
	}

	/** Marks every paid payment of the reservation for a manual refund review (FR-021, FR-044). */
	public void flagPaidPaymentsForReview(Long reservationId) {
		for (Payment p : payments.findByReservationIdOrderByCreatedAtDesc(reservationId)) {
			if (p.getStatus() == PaymentStatus.PAID && !p.isNeedsReview()) {
				p.setNeedsReview(true);
				payments.save(p);
			}
		}
	}
}
