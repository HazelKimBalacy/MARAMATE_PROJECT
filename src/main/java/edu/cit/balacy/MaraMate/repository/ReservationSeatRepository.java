package edu.cit.balacy.MaraMate.repository;

import edu.cit.balacy.MaraMate.model.ReservationSeat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ReservationSeatRepository extends JpaRepository<ReservationSeat, Long> {

	List<ReservationSeat> findByReservationId(Long reservationId);

	List<ReservationSeat> findByEventId(Long eventId);

	/** Which of these seats are currently held or booked at the event? (friendly pre-check before the unique key decides) */
	@Query("select rs.seat.id from ReservationSeat rs where rs.event.id = :eventId and rs.activeKey is not null and rs.seat.id in :seatIds")
	List<Long> findActiveSeatIds(@Param("eventId") Long eventId, @Param("seatIds") Collection<Long> seatIds);

	/** Seat map input: [seatId, reservationStatus] for every held or booked seat of the event. */
	@Query("select rs.seat.id, rs.reservation.status from ReservationSeat rs where rs.event.id = :eventId and rs.activeKey is not null")
	List<Object[]> findActiveSeatStates(@Param("eventId") Long eventId);

	long countByEventIdAndActiveKeyIsNotNull(Long eventId);

	/** Has any reservation (past or present) ever used a seat of this venue? Blocks layout regeneration. */
	@Query("select count(rs) > 0 from ReservationSeat rs where rs.seat.venue.id = :venueId")
	boolean existsAnyForVenue(@Param("venueId") Long venueId);

	boolean existsBySeatIdAndActiveKeyIsNotNull(Long seatId);
}
