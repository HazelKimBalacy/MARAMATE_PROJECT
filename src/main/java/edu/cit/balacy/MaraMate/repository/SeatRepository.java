package edu.cit.balacy.MaraMate.repository;

import edu.cit.balacy.MaraMate.model.Seat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface SeatRepository extends JpaRepository<Seat, Long> {

	List<Seat> findByVenueIdOrderByRowLabelAscSeatNumberAsc(Long venueId);

	List<Seat> findByIdIn(Collection<Long> ids);

	long countByVenueId(Long venueId);

	long countByVenueIdAndAvailableTrue(Long venueId);

	@Modifying
	@Query("delete from Seat s where s.venue.id = :venueId")
	void deleteAllByVenueId(@Param("venueId") Long venueId);
}
