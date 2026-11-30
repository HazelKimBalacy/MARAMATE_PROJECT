package edu.cit.balacy.MaraMate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

/** Door check-in (FR-049 to FR-052). */
public final class CheckInDtos {

	private CheckInDtos() {
	}

	public record CheckInEvent(Long id, String title, Instant startTime, String venueName,
							   long confirmedGuests, long checkedIn) {
	}

	public record ScanRequest(
			@NotNull(message = "Choose an event first.")
			Long eventId,

			@NotBlank(message = "Scan or type a ticket code.")
			@Size(max = 200, message = "That ticket code is too long.")
			String token
	) {
	}

	/** result is VALID, ALREADY_USED or INVALID (FR-050). */
	public record ScanResponse(String result, String message, String guestName, List<String> seats,
							   ReservationDtos.RoomRef room, Integer groupSize, Instant usedAt,
							   long checkedIn, long confirmedGuests) {
	}

	public record Stats(long checkedIn, long confirmedGuests) {
	}
}
