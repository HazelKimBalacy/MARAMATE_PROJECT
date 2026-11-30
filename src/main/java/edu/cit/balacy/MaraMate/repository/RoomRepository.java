package edu.cit.balacy.MaraMate.repository;

import edu.cit.balacy.MaraMate.model.Room;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RoomRepository extends JpaRepository<Room, Long> {

	List<Room> findByVenueIdOrderByIdAsc(Long venueId);

	List<Room> findByVenueIdAndActiveTrueOrderByIdAsc(Long venueId);

	long countByVenueIdAndActiveTrue(Long venueId);
}
