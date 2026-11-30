package edu.cit.balacy.MaraMate.repository;

import edu.cit.balacy.MaraMate.model.SmsNotification;
import edu.cit.balacy.MaraMate.model.SmsType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface SmsNotificationRepository extends JpaRepository<SmsNotification, Long> {

	/** Messages waiting for a first or repeat attempt (nextAttemptAt is null once sent or out of retries). */
	List<SmsNotification> findTop50ByNextAttemptAtLessThanEqualOrderByCreatedAtAsc(Instant now);

	boolean existsByReservationIdAndType(Long reservationId, SmsType type);

	List<SmsNotification> findTop500ByOrderByCreatedAtDesc();
}
