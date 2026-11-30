package edu.cit.balacy.MaraMate.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A physical place that hosts marathons (FR-009). Owned by one organizer. */
@Entity
@Table(name = "venues", indexes = @Index(name = "idx_venues_owner", columnList = "owner_id"))
@Getter
@Setter
@NoArgsConstructor
public class Venue {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "owner_id", nullable = false)
	private User owner;

	@Column(nullable = false, length = 120)
	private String name;

	@Column(nullable = false, length = 255)
	private String address;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private VenueType type;

	@Column(nullable = false)
	private int capacity;

	@Column(nullable = false)
	private boolean active = true;

	/** Seat layout size (FR-010). 0 means no layout generated yet. */
	@Column(nullable = false)
	private int layoutRows = 0;

	@Column(nullable = false)
	private int layoutSeatsPerRow = 0;

	@Column(nullable = false, updatable = false)
	private Instant createdAt = Instant.now();
}
