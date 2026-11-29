package edu.cit.balacy.MaraMate.dto;

import edu.cit.balacy.MaraMate.model.EventStatus;
import edu.cit.balacy.MaraMate.model.ReservationType;
import edu.cit.balacy.MaraMate.model.SeatType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Event, lineup and seat-map shapes for the public pages and the organizer editor (docs/API-INCREMENT-3.md). */
public final class EventDtos {

	private EventDtos() {
	}

	public record FilmView(Long id, int position, String title, String synopsis, String posterUrl,
						   int runtimeMinutes, String trailerUrl, Instant startTime, Instant endTime, int breakMinutes) {
	}

	public record RoomView(Long id, String name, int maxGroupSize, BigDecimal price) {
	}

	public record EventSummary(Long id, String title, String theme, String posterUrl, Instant startTime, Instant endTime,
							   String venueName, String venueAddress, BigDecimal seatPrice, ReservationType reservationType,
							   int seatsRemaining, int roomsRemaining, int filmCount, int totalRunningMinutes) {
	}

	public record EventDetail(Long id, String title, String theme, String posterUrl, Instant startTime, Instant endTime,
							  String venueName, String venueAddress, BigDecimal seatPrice, ReservationType reservationType,
							  int seatsRemaining, int roomsRemaining, int filmCount, int totalRunningMinutes,
							  String description, EventStatus status, int maxSeatsPerReservation,
							  List<FilmView> films, List<RoomView> rooms) {
	}

	/** EventDetail plus organizer-only fields. */
	public record OrganizerEvent(Long id, String title, String theme, String posterUrl, Instant startTime, Instant endTime,
								 String venueName, String venueAddress, BigDecimal seatPrice, ReservationType reservationType,
								 int seatsRemaining, int roomsRemaining, int filmCount, int totalRunningMinutes,
								 String description, EventStatus status, int maxSeatsPerReservation,
								 List<FilmView> films, List<RoomView> rooms, Long venueId, long refundFlaggedCount) {
	}

	public record OrganizerEventSummary(Long id, String title, EventStatus status, Instant startTime, String venueName,
										ReservationType reservationType, BigDecimal seatPrice, int filmCount,
										int totalRunningMinutes) {
	}

	public record EventRequest(
			@NotNull(message = "Choose a venue.")
			Long venueId,

			@NotBlank(message = "Enter a title for the marathon.")
			@Size(max = 160, message = "Title must be 160 characters or fewer.")
			String title,

			@Size(max = 120, message = "Theme must be 120 characters or fewer.")
			String theme,

			@Size(max = 4000, message = "Description must be 4000 characters or fewer.")
			String description,

			@NotNull(message = "Choose the start date and time.")
			Instant startTime,

			@NotNull(message = "Enter the price per seat in pesos.")
			@DecimalMin(value = "0.00", message = "Price cannot be negative.")
			@Digits(integer = 8, fraction = 2, message = "Use a price like 250 or 250.50.")
			BigDecimal seatPrice,

			@NotNull(message = "Choose seats, private rooms, or both.")
			ReservationType reservationType,

			@Min(value = 1, message = "Allow at least 1 seat per reservation.")
			@Max(value = 50, message = "Allow at most 50 seats per reservation.")
			Integer maxSeatsPerReservation
	) {
	}

	/** Add a film (either tmdbId, or the manual fields) or edit one (every field optional). */
	public record FilmRequest(
			Long tmdbId,

			@Size(max = 200, message = "Title must be 200 characters or fewer.")
			String title,

			@Size(max = 4000, message = "Synopsis must be 4000 characters or fewer.")
			String synopsis,

			@Size(max = 500, message = "Poster link must be 500 characters or fewer.")
			String posterUrl,

			@Min(value = 1, message = "Runtime must be at least 1 minute.")
			@Max(value = 1440, message = "Runtime must be 1440 minutes or fewer.")
			Integer runtimeMinutes,

			@Size(max = 500, message = "Trailer link must be 500 characters or fewer.")
			String trailerUrl,

			@Min(value = 0, message = "Break cannot be negative.")
			@Max(value = 600, message = "Break must be 600 minutes or fewer.")
			Integer breakMinutes
	) {
	}

	public record ReorderRequest(
			@NotEmpty(message = "Send the film ids in their new order.")
			List<Long> filmIds
	) {
	}

	public record TmdbResult(Long tmdbId, String title, String year, String posterUrl, String overview) {
	}

	public record SeatCell(Long id, String label, int number, SeatType type, String state) {
	}

	public record SeatRow(String label, List<SeatCell> seats) {
	}

	public record RoomCell(Long id, String name, int maxGroupSize, BigDecimal price, String state) {
	}

	public record SeatMapView(Long eventId, BigDecimal seatPrice, int maxSeatsPerReservation,
							  ReservationType reservationType, List<SeatRow> rows, List<RoomCell> rooms) {
	}

	public record ConfigView(String paymentProvider, boolean tmdbEnabled) {
	}
}
