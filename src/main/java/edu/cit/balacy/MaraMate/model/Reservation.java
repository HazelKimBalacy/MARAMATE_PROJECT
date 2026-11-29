package edu.cit.balacy.MaraMate.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A moviegoer's request for seats or a private room at one event (FR-031, FR-033).
 *
 * <p>Double-booking prevention (FR-032, NFR-006): a private room is guarded by {@link #activeRoomKey}, which holds
 * "eventId:roomId" while the reservation is active (PENDING_PAYMENT or CONFIRMED) and is NULL once it is released.
 * The column has a UNIQUE constraint, so the database itself rejects a second active reservation of the same room.
 * Seats use the same technique in {@link ReservationSeat#getActiveKey()}.
 */
@Entity
@Table(name = "reservations", indexes = {
		@Index(name = "idx_res_user", columnList = "user_id"),
		@Index(name = "idx_res_event_status", columnList = "event_id, status"),
		@Index(name = "idx_res_status_expiry", columnList = "status, expires_at")})
@Getter
@Setter
@NoArgsConstructor
public class Reservation {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true, length = 20)
	private String reference;

	@ManyToOne(optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	@ManyToOne(optional = false)
	@JoinColumn(name = "event_id", nullable = false)
	private MarathonEvent event;

	/** Set for private-room reservations, null for seat reservations. */
	@ManyToOne
	@JoinColumn(name = "room_id")
	private Room room;

	@Column(unique = true, length = 40)
	private String activeRoomKey;

	/** Number of guests: the seat count, or the stated group size for a room. */
	@Column(nullable = false)
	private int groupSize;

	@Column(nullable = false, precision = 10, scale = 2)
	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ReservationStatus status = ReservationStatus.PENDING_PAYMENT;

	/** createdAt + 30 minutes while PENDING_PAYMENT (FR-034). */
	private Instant expiresAt;

	@Column(nullable = false, updatable = false)
	private Instant createdAt = Instant.now();
}
