package edu.cit.balacy.MaraMate.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Links a reservation to one seat. {@link #activeKey} is "eventId:seatId" while the reservation holds the seat and
 * NULL after it is released. The UNIQUE constraint on that column makes double-booking impossible even when
 * many requests arrive at the same instant (FR-032, NFR-006). Released rows are kept as history.
 */
@Entity
@Table(name = "reservation_seats", indexes = {
		@Index(name = "idx_rs_reservation", columnList = "reservation_id"),
		@Index(name = "idx_rs_event", columnList = "event_id"),
		@Index(name = "idx_rs_seat", columnList = "seat_id")})
@Getter
@Setter
@NoArgsConstructor
public class ReservationSeat {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "reservation_id", nullable = false)
	private Reservation reservation;

	@ManyToOne(optional = false)
	@JoinColumn(name = "seat_id", nullable = false)
	private Seat seat;

	@ManyToOne(optional = false)
	@JoinColumn(name = "event_id", nullable = false)
	private MarathonEvent event;

	@Column(unique = true, length = 40)
	private String activeKey;

	public static String keyFor(Long eventId, Long seatId) {
		return eventId + ":" + seatId;
	}
}
