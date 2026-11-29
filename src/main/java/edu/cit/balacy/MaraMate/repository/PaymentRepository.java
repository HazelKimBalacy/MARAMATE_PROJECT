package edu.cit.balacy.MaraMate.repository;

import edu.cit.balacy.MaraMate.model.Payment;
import edu.cit.balacy.MaraMate.model.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

	List<Payment> findByReservationIdOrderByCreatedAtDesc(Long reservationId);

	Optional<Payment> findFirstByReservationIdOrderByCreatedAtDesc(Long reservationId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Payment p where p.providerRef = :ref")
	Optional<Payment> findByProviderRefForUpdate(@Param("ref") String ref);

	List<Payment> findByReservationEventIdOrderByCreatedAtDesc(Long eventId);

	List<Payment> findTop500ByOrderByCreatedAtDesc();

	/** Revenue = money received for reservations that stay valid (flagged refunds excluded). */
	@Query("select coalesce(sum(p.amount), 0) from Payment p where p.reservation.event.id = :eventId "
			+ "and p.status = :status and p.needsReview = false")
	BigDecimal sumAmount(@Param("eventId") Long eventId, @Param("status") PaymentStatus status);

	long countByReservationEventIdAndNeedsReviewTrue(Long eventId);
}
