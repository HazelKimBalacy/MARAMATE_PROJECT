package edu.cit.balacy.MaraMate.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** One scan at the door: who scanned, which event, what the result was (FR-050). */
@Entity
@Table(name = "check_ins", indexes = @Index(name = "idx_checkin_event", columnList = "event_id"))
@Getter
@Setter
@NoArgsConstructor
public class CheckIn {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "event_id", nullable = false)
	private MarathonEvent event;

	/** Null when the scanned code matched no ticket. */
	@ManyToOne
	@JoinColumn(name = "ticket_id")
	private Ticket ticket;

	@ManyToOne(optional = false)
	@JoinColumn(name = "staff_id", nullable = false)
	private User staff;

	/** VALID, ALREADY_USED or INVALID. */
	@Column(nullable = false, length = 20)
	private String result;

	@Column(nullable = false)
	private Instant scannedAt = Instant.now();
}
