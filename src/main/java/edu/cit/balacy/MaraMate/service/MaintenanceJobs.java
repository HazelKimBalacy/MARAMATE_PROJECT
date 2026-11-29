package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.MarathonEventRepository;
import edu.cit.balacy.MaraMate.repository.ReservationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Background work. The public methods can be called directly (the tests do); the scheduled wrappers only add the timing.
 * Set maramate.jobs.enabled=false to switch the timers off.
 */
@Component
public class MaintenanceJobs {

	private static final Logger log = LoggerFactory.getLogger(MaintenanceJobs.class);

	private final ReservationRepository reservations;
	private final MarathonEventRepository events;
	private final ReservationLifecycle lifecycle;
	private final SmsService sms;
	private final TransactionTemplate tx;
	private final boolean enabled;

	public MaintenanceJobs(ReservationRepository reservations, MarathonEventRepository events,
						   ReservationLifecycle lifecycle, SmsService sms, PlatformTransactionManager txManager,
						   @Value("${maramate.jobs.enabled:true}") boolean enabled) {
		this.reservations = reservations;
		this.events = events;
		this.lifecycle = lifecycle;
		this.sms = sms;
		this.tx = new TransactionTemplate(txManager);
		this.enabled = enabled;
	}

	@Scheduled(fixedDelayString = "${maramate.jobs.expiry-ms:30000}", initialDelayString = "${maramate.jobs.initial-delay-ms:10000}")
	void tickExpiry() {
		if (enabled) {
			safely("expire reservations", this::expireDueReservations);
		}
	}

	@Scheduled(fixedDelayString = "${maramate.jobs.sms-ms:10000}", initialDelayString = "${maramate.jobs.initial-delay-ms:10000}")
	void tickSms() {
		if (enabled) {
			safely("send SMS", sms::dispatchDue);
		}
	}

	@Scheduled(fixedDelayString = "${maramate.jobs.reminders-ms:300000}", initialDelayString = "${maramate.jobs.initial-delay-ms:10000}")
	void tickReminders() {
		if (enabled) {
			safely("queue reminders", () -> {
				queueReminders();
				queuePaymentDeadlineWarnings();
				completeFinishedEvents();
			});
		}
	}

	private void safely(String what, Runnable job) {
		try {
			job.run();
		} catch (RuntimeException e) {
			log.error("Background job failed ({}): {}", what, e.toString());
		}
	}

	/**
	 * Releases every unpaid reservation whose 30 minutes are up (FR-043). Each one is locked and rechecked in its own
	 * transaction, so a payment that lands at the same moment wins and the reservation is not expired by mistake.
	 */
	public int expireDueReservations() {
		int expired = 0;
		for (Long id : reservations.findIdsByStatusAndExpiresBefore(ReservationStatus.PENDING_PAYMENT, Instant.now())) {
			Boolean done = tx.execute(s -> reservations.findByIdForUpdate(id).map(r -> {
				if (r.getStatus() == ReservationStatus.PENDING_PAYMENT && r.getExpiresAt() != null
						&& r.getExpiresAt().isBefore(Instant.now())) {
					lifecycle.release(r, ReservationStatus.EXPIRED);
					return true;
				}
				return false;
			}).orElse(false));
			if (Boolean.TRUE.equals(done)) {
				expired++;
			}
		}
		if (expired > 0) {
			log.info("Expired {} unpaid reservation(s).", expired);
		}
		return expired;
	}

	/** One reminder per confirmed reservation, once the marathon is within 24 hours (FR-056). */
	public int queueReminders() {
		Instant now = Instant.now();
		List<Reservation> due = reservations.findConfirmedStartingBetween(ReservationStatus.CONFIRMED, now, now.plus(Duration.ofHours(24)));
		int queued = 0;
		for (Reservation r : due) {
			if (!sms.alreadyQueued(r.getId(), SmsType.REMINDER)) {
				tx.executeWithoutResult(s -> sms.queueReminder(r));
				queued++;
			}
		}
		return queued;
	}

	/** Warns the moviegoer 10 minutes before an unpaid hold is released (FR-059). */
	public int queuePaymentDeadlineWarnings() {
		Instant now = Instant.now();
		int queued = 0;
		for (Reservation r : reservations.findByStatusAndExpiresBetween(ReservationStatus.PENDING_PAYMENT, now, now.plus(Duration.ofMinutes(10)))) {
			if (!sms.alreadyQueued(r.getId(), SmsType.PAYMENT_DEADLINE)) {
				tx.executeWithoutResult(s -> sms.queuePaymentDeadline(r));
				queued++;
			}
		}
		return queued;
	}

	/** A published marathon whose last film has ended becomes COMPLETED (FR-020). */
	public int completeFinishedEvents() {
		List<MarathonEvent> finished = events.findByStatusAndEndTimeBefore(EventStatus.PUBLISHED, Instant.now());
		for (MarathonEvent e : finished) {
			e.setStatus(EventStatus.COMPLETED);
			tx.executeWithoutResult(s -> events.save(e));
		}
		return finished.size();
	}
}
