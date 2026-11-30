package edu.cit.balacy.MaraMate.repository;

import edu.cit.balacy.MaraMate.model.Film;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FilmRepository extends JpaRepository<Film, Long> {

	List<Film> findByEventIdOrderByPlayOrderAsc(Long eventId);

	Optional<Film> findByIdAndEventId(Long id, Long eventId);

	long countByEventId(Long eventId);

	Optional<Film> findFirstByEventIdAndPosterUrlIsNotNullOrderByPlayOrderAsc(Long eventId);
}
