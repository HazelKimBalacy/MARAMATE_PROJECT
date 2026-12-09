package edu.cit.balacy.MaraMate.repository;

import edu.cit.balacy.MaraMate.model.Reservation;
import edu.cit.balacy.MaraMate.model.ReservationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

	/** Row lock: payment confirmation, expiry and cancellation of one reservation never overlap. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from Reservation r where r.id = :id")
	Optional<Reservation> findByIdForUpdate(@Param("id") Long id);

	List<Reservation> findByUserIdOrderByCreatedAtDesc(Long userId);

	/** Hardening: one page of a moviegoer's reservations; the Pageable carries the sort. */
	Page<Reservation> findByUserId(Long userId, Pageable pageable);

	List<Reservation> findByEventIdOrderByCreatedAtDesc(Long eventId);

	List<Reservation> findByEventIdAndStatusIn(Long eventId, Collection<ReservationStatus> statuses);

	/** Ids only, so the expiry job can lock and expire each reservation in its own transaction (FR-043). */
	@Query("select r.id from Reservation r where r.status = :status and r.expiresAt < :cutoff")
	List<Long> findIdsByStatusAndExpiresBefore(@Param("status") ReservationStatus status, @Param("cutoff") Instant cutoff);

	@Query("select r from Reservation r where r.status = :status and r.expiresAt > :from and r.expiresAt <= :to")
	List<Reservation> findByStatusAndExpiresBetween(@Param("status") ReservationStatus status,
													@Param("from") Instant from, @Param("to") Instant to);

	@Query("select r from Reservation r where r.status = :status and r.event.status = edu.cit.balacy.MaraMate.model.EventStatus.PUBLISHED "
			+ "and r.event.startTime > :now and r.event.startTime <= :limit")
	List<Reservation> findConfirmedStartingBetween(@Param("status") ReservationStatus status,
												   @Param("now") Instant now, @Param("limit") Instant limit);

	long countByEventIdAndStatus(Long eventId, ReservationStatus status);

	boolean existsByReference(String reference);

	boolean existsByRoomId(Long roomId);

	long countByEventIdAndStatusIn(Long eventId, Collection<ReservationStatus> statuses);

	/** Rooms currently held or booked at an event: [roomId, status] pairs. */
	@Query("select r.room.id, r.status from Reservation r where r.event.id = :eventId and r.activeRoomKey is not null")
	List<Object[]> findActiveRooms(@Param("eventId") Long eventId);

	@Query("select count(r) from Reservation r where r.room.id = :roomId and r.activeRoomKey is not null")
	long countActiveForRoom(@Param("roomId") Long roomId);

	@Query("select count(r) from Reservation r where r.event.id = :eventId and r.activeRoomKey is not null")
	long countActiveRooms(@Param("eventId") Long eventId);

	/** Guests (seat count or group size) across reservations of one status. */
	@Query("select coalesce(sum(r.groupSize), 0) from Reservation r where r.event.id = :eventId and r.status = :status")
	long sumGuests(@Param("eventId") Long eventId, @Param("status") ReservationStatus status);
}
