package edu.cit.balacy.MaraMate.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** A themed movie marathon with a film lineup (FR-015). */
@Entity
@Table(name = "marathon_events", indexes = {
		@Index(name = "idx_events_status_start", columnList = "status, start_time"),
		@Index(name = "idx_events_owner", columnList = "owner_id")})
@Getter
@Setter
@NoArgsConstructor
public class MarathonEvent {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "owner_id", nullable = false)
	private User owner;

	@ManyToOne(optional = false)
	@JoinColumn(name = "venue_id", nullable = false)
	private Venue venue;

	@Column(nullable = false, length = 160)
	private String title;

	@Column(length = 120)
	private String theme;

	@Column(length = 4000)
	private String description;

	@Column(nullable = false)
	private Instant startTime;

	/** End of the last film. Equals startTime until films are added. Recomputed on every lineup change (FR-018). */
	@Column(nullable = false)
	private Instant endTime;

	/** Minutes from the start of the first film to the end of the last, breaks included (FR-018). */
	@Column(nullable = false)
	private int totalRunningMinutes = 0;

	@Column(nullable = false, precision = 10, scale = 2)
	private BigDecimal seatPrice = BigDecimal.ZERO;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private ReservationType reservationType = ReservationType.SEATS;

	@Column(nullable = false)
	private int maxSeatsPerReservation = 10;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private EventStatus status = EventStatus.DRAFT;

	@Column(nullable = false, updatable = false)
	private Instant createdAt = Instant.now();
}
