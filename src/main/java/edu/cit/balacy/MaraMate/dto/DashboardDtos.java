package edu.cit.balacy.MaraMate.dto;

import edu.cit.balacy.MaraMate.model.EventStatus;
import edu.cit.balacy.MaraMate.model.PaymentStatus;
import edu.cit.balacy.MaraMate.model.ReservationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Organizer dashboard (FR-061 to FR-065). */
public final class DashboardDtos {

	private DashboardDtos() {
	}

	public record EventInfo(Long id, String title, Instant startTime, EventStatus status) {
	}

	public record Capacity(long seatsTotal, long seatsReserved, long roomsTotal, long roomsReserved) {
	}

	public record PaymentRow(Long id, String reference, String guestName, BigDecimal amount, String method,
							 PaymentStatus status, boolean needsReview, Instant createdAt, Instant paidAt) {
	}

	public record ReservationRow(Long id, String reference, String guestName, String guestEmail, String guestMobile,
								 ReservationStatus status, List<String> seats, String room, int groupSize,
								 BigDecimal amount, Instant createdAt) {
	}

	public record Dashboard(EventInfo event, Capacity capacity, Map<ReservationStatus, Long> reservationsByStatus,
							BigDecimal revenue, long checkedIn, long confirmedGuests, long noShows,
							List<PaymentRow> payments, List<ReservationRow> reservations) {
	}
}
