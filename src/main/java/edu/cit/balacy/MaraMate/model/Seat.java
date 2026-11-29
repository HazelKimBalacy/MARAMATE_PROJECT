package edu.cit.balacy.MaraMate.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One physical seat of a venue (FR-010). {@code available=false} means the organizer blocked it (FR-012). */
@Entity
@Table(name = "seats",
		uniqueConstraints = @UniqueConstraint(name = "uk_seat_position", columnNames = {"venue_id", "row_label", "seat_number"}),
		indexes = @Index(name = "idx_seats_venue", columnList = "venue_id"))
@Getter
@Setter
@NoArgsConstructor
public class Seat {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "venue_id", nullable = false)
	private Venue venue;

	@Column(name = "row_label", nullable = false, length = 3)
	private String rowLabel;

	@Column(name = "seat_number", nullable = false)
	private int seatNumber;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private SeatType type = SeatType.REGULAR;

	@Column(nullable = false)
	private boolean available = true;

	public String getLabel() {
		return rowLabel + seatNumber;
	}
}
