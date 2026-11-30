package edu.cit.balacy.MaraMate.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One payment attempt for a reservation (FR-041). A reservation may have several attempts when a payment fails
 * and the moviegoer retries (FR-045). No card or wallet details are stored (NFR-014).
 */
@Entity
@Table(name = "payments", indexes = {
		@Index(name = "idx_pay_reservation", columnList = "reservation_id"),
		@Index(name = "idx_pay_provider_ref", columnList = "provider_ref")})
@Getter
@Setter
@NoArgsConstructor
public class Payment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "reservation_id", nullable = false)
	private Reservation reservation;

	/** PayMongo checkout session id (or "SIM-..." in simulated mode). */
	@Column(name = "provider_ref", length = 80)
	private String providerRef;

	@Column(length = 1000)
	private String checkoutUrl;

	@Column(nullable = false, precision = 10, scale = 2)
	private BigDecimal amount;

	/** gcash, paymaya, card, ... as reported by PayMongo. */
	@Column(length = 40)
	private String method;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private PaymentStatus status = PaymentStatus.PENDING;

	/** True when the money arrived but the reservation could not be confirmed, so the organizer must review a refund (FR-044). */
	@Column(nullable = false)
	private boolean needsReview = false;

	@Column(nullable = false, updatable = false)
	private Instant createdAt = Instant.now();

	private Instant paidAt;
}
