package edu.cit.balacy.MaraMate.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** The e-ticket of a CONFIRMED reservation. The QR code holds only {@link #qrToken} (FR-047, NFR-012). */
@Entity
@Table(name = "tickets")
@Getter
@Setter
@NoArgsConstructor
public class Ticket {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@OneToOne(optional = false)
	@JoinColumn(name = "reservation_id", nullable = false, unique = true)
	private Reservation reservation;

	/** 256-bit random value, URL-safe Base64. Contains no personal data. */
	@Column(nullable = false, unique = true, length = 64)
	private String qrToken;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private TicketStatus status = TicketStatus.VALID;

	private Instant usedAt;

	@ManyToOne
	@JoinColumn(name = "used_by_id")
	private User usedBy;

	@Column(nullable = false, updatable = false)
	private Instant createdAt = Instant.now();
}
