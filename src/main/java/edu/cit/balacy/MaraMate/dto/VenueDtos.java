package edu.cit.balacy.MaraMate.dto;

import edu.cit.balacy.MaraMate.model.SeatType;
import edu.cit.balacy.MaraMate.model.VenueType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

/** Venue, seat layout and private room shapes (FR-009 to FR-012). */
public final class VenueDtos {

	private VenueDtos() {
	}

	public record VenueRequest(
			@NotBlank(message = "Enter the venue name.")
			@Size(max = 120, message = "Name must be 120 characters or fewer.")
			String name,

			@NotBlank(message = "Enter the venue address.")
			@Size(max = 255, message = "Address must be 255 characters or fewer.")
			String address,

			@NotNull(message = "Choose a venue type.")
			VenueType type,

			@NotNull(message = "Enter the total capacity, like 60.")
			@Min(value = 1, message = "Capacity must be at least 1.")
			@Max(value = 100000, message = "Capacity must be 100000 or fewer.")
			Integer capacity
	) {
	}

	public record LayoutRequest(
			@NotNull(message = "Use 1 to 26 rows.")
			@Min(value = 1, message = "Use 1 to 26 rows.")
			@Max(value = 26, message = "Use 1 to 26 rows.")
			Integer rows,

			@NotNull(message = "Use 1 to 30 seats per row.")
			@Min(value = 1, message = "Use 1 to 30 seats per row.")
			@Max(value = 30, message = "Use 1 to 30 seats per row.")
			Integer seatsPerRow,

			SeatType defaultType
	) {
	}

	public record SeatUpdateRequest(
			@NotNull(message = "Choose a seat type.")
			SeatType type,

			@NotNull(message = "Say whether the seat can be reserved.")
			Boolean available
	) {
	}

	public record RoomRequest(
			@NotBlank(message = "Enter the room name.")
			@Size(max = 80, message = "Room name must be 80 characters or fewer.")
			String name,

			@NotNull(message = "Enter the maximum group size.")
			@Min(value = 1, message = "Group size must be at least 1.")
			@Max(value = 500, message = "Group size must be 500 or fewer.")
			Integer maxGroupSize,

			@NotNull(message = "Enter the room price in pesos.")
			@DecimalMin(value = "0.00", message = "Price cannot be negative.")
			@Digits(integer = 8, fraction = 2, message = "Use a price like 1500 or 1500.50.")
			BigDecimal price
	) {
	}

	public record SeatView(Long id, String label, int number, SeatType type, boolean available) {
	}

	public record GridRow(String label, List<SeatView> seats) {
	}

	public record RoomAdminView(Long id, String name, int maxGroupSize, BigDecimal price, boolean active) {
	}

	public record VenueView(Long id, String name, String address, VenueType type, int capacity, boolean active,
							int rows, int seatsPerRow, int seatCount, int roomCount) {
	}

	public record VenueDetail(Long id, String name, String address, VenueType type, int capacity, boolean active,
							  int rows, int seatsPerRow, int seatCount, int roomCount,
							  List<RoomAdminView> rooms, List<GridRow> grid) {
	}
}
