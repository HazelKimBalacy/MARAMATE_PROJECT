package edu.cit.balacy.MaraMate.dto;

import edu.cit.balacy.MaraMate.model.PaymentStatus;
import edu.cit.balacy.MaraMate.model.ReservationStatus;
import edu.cit.balacy.MaraMate.model.TicketStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Moviegoer-facing reservation, payment and ticket shapes (FR-031 to FR-048). */
public final class ReservationDtos {

	private ReservationDtos() {
	}

	/** Seats: send seatIds. Private room: send roomId and groupSize. */
	public record CreateReservationRequest(
			@NotNull(message = "Choose a marathon.")
			Long eventId,

			List<Long> seatIds,

			Long roomId,

			@Min(value = 1, message = "Enter your group size, like 6.")
			Integer groupSize
	) {
	}

	public record EventRef(Long id, String title, Instant startTime, String venueName) {
	}

	public record RoomRef(Long id, String name) {
	}

	public record ReservationView(Long id, String reference, ReservationStatus status, EventRef event,
								  List<String> seats, RoomRef room, int groupSize, BigDecimal amount,
								  Instant expiresAt, int secondsRemaining, Instant createdAt,
								  PaymentStatus paymentStatus) {
	}

	public record PayResponse(String checkoutUrl, boolean simulated) {
	}

	public record TicketEvent(Long id, String title, Instant startTime, String venueName, String venueAddress) {
	}

	public record TicketView(Long ticketId, String qrToken, TicketStatus status, String reference, String guestName,
							 TicketEvent event, List<String> seats, RoomRef room, int groupSize) {
	}
}
