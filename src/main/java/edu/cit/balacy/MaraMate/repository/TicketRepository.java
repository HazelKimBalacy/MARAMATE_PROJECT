package edu.cit.balacy.MaraMate.repository;

import edu.cit.balacy.MaraMate.model.Ticket;
import edu.cit.balacy.MaraMate.model.TicketStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

	Optional<Ticket> findByReservationId(Long reservationId);

	/** Row lock so two simultaneous scans of one ticket cannot both be VALID (FR-050). */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select t from Ticket t where t.qrToken = :token")
	Optional<Ticket> findByQrTokenForUpdate(@Param("token") String token);

	/** Guests already admitted: group size of every USED ticket of the event. */
	@Query("select coalesce(sum(t.reservation.groupSize), 0) from Ticket t "
			+ "where t.reservation.event.id = :eventId and t.status = :status")
	long sumGuestsByStatus(@Param("eventId") Long eventId, @Param("status") TicketStatus status);
}
