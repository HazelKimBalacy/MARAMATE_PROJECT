package edu.cit.balacy.MaraMate.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** An SMS to send or already sent, with its delivery history (FR-057). */
@Entity
@Table(name = "sms_notifications", indexes = {
		@Index(name = "idx_sms_status_next", columnList = "status, next_attempt_at"),
		@Index(name = "idx_sms_reservation_type", columnList = "reservation_id, type")})
@Getter
@Setter
@NoArgsConstructor
public class SmsNotification {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne
	@JoinColumn(name = "reservation_id")
	private Reservation reservation;

	@Column(nullable = false, length = 20)
	private String recipient;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private SmsType type;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private SmsStatus status = SmsStatus.QUEUED;

	@Column(nullable = false)
	private int attempts = 0;

	@Column(nullable = false, length = 600)
	private String message;

	@Column(length = 255)
	private String error;

	@Column(nullable = false, updatable = false)
	private Instant createdAt = Instant.now();

	private Instant sentAt;

	/** When the dispatcher may try again. Null once SENT or after the last failed attempt. */
	private Instant nextAttemptAt = Instant.now();
}
