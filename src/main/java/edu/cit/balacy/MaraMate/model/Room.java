package edu.cit.balacy.MaraMate.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** A private room that a group reserves as a whole (FR-011). */
@Entity
@Table(name = "rooms", indexes = @Index(name = "idx_rooms_venue", columnList = "venue_id"))
@Getter
@Setter
@NoArgsConstructor
public class Room {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "venue_id", nullable = false)
	private Venue venue;

	@Column(nullable = false, length = 80)
	private String name;

	@Column(nullable = false)
	private int maxGroupSize;

	@Column(nullable = false, precision = 10, scale = 2)
	private BigDecimal price;

	@Column(nullable = false)
	private boolean active = true;
}
