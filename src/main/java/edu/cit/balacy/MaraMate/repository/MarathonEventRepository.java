package edu.cit.balacy.MaraMate.repository;

import edu.cit.balacy.MaraMate.model.EventStatus;
import edu.cit.balacy.MaraMate.model.MarathonEvent;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MarathonEventRepository extends JpaRepository<MarathonEvent, Long> {

	/** Public list: PUBLISHED events that have not started yet, soonest first (FR-024). */
	List<MarathonEvent> findByStatusAndStartTimeAfterOrderByStartTimeAsc(EventStatus status, Instant after);

	List<MarathonEvent> findByOwnerIdOrderByStartTimeDesc(Long ownerId);

	Optional<MarathonEvent> findByIdAndOwnerId(Long id, Long ownerId);

	/** Check-in list: published events that are not over yet. */
	List<MarathonEvent> findByStatusAndEndTimeAfterOrderByStartTimeAsc(EventStatus status, Instant after);

	List<MarathonEvent> findByStatusAndEndTimeBefore(EventStatus status, Instant before);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select e from MarathonEvent e where e.id = :id")
	Optional<MarathonEvent> findByIdForUpdate(@Param("id") Long id);

	@Query("select count(e) from MarathonEvent e where e.venue.id = :venueId and e.status in :statuses and e.endTime > :now")
	long countUpcomingForVenue(@Param("venueId") Long venueId,
							   @Param("statuses") Collection<EventStatus> statuses,
							   @Param("now") Instant now);
}
