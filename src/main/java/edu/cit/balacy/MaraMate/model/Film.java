package edu.cit.balacy.MaraMate.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** One film in a marathon lineup (FR-016, FR-017). Start and end times are computed (FR-018). */
@Entity
@Table(name = "films", indexes = @Index(name = "idx_films_event", columnList = "event_id, play_order"))
@Getter
@Setter
@NoArgsConstructor
public class Film {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "event_id", nullable = false)
	private MarathonEvent event;

	@Column(name = "play_order", nullable = false)
	private int playOrder;

	/** TMDB movie id when the film came from TMDB; null for manual entries (FR-019). */
	private Long tmdbId;

	@Column(nullable = false, length = 200)
	private String title;

	@Column(length = 4000)
	private String synopsis;

	@Column(length = 500)
	private String posterUrl;

	@Column(nullable = false)
	private int runtimeMinutes;

	@Column(length = 500)
	private String trailerUrl;

	@Column(nullable = false)
	private int breakMinutes = 0;

	@Column(nullable = false)
	private Instant startTime;

	@Column(nullable = false)
	private Instant endTime;
}
