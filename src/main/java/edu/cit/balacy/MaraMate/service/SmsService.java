package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.integration.SmsException;
import edu.cit.balacy.MaraMate.integration.SmsGateway;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.SmsNotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * SMS queue and dispatcher (FR-055 to FR-059). A message is first written to the database as QUEUED, in the same
 * transaction as the event that caused it, so a failure never blocks a reservation (FR-057). The dispatcher sends
 * queued messages, logs the outcome, and retries a failed one up to 3 times.
 */
@Service
public class SmsService {

	public static final int MAX_ATTEMPTS = 3;
	private static final Logger log = LoggerFactory.getLogger(SmsService.class);
	private static final ZoneId MANILA = ZoneId.of("Asia/Manila");
	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE, MMM d 'at' h:mm a", Locale.ENGLISH).withZone(MANILA);

	private final SmsNotificationRepository repo;
	private final SmsGateway gateway;
	private final String frontendUrl;

	public SmsService(SmsNotificationRepository repo, SmsGateway gateway,
					  @Value("${maramate.frontend-url:http://localhost:5173}") String frontendUrl) {
		this.repo = repo;
		this.gateway = gateway;
		this.frontendUrl = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;
	}

	public SmsNotification enqueue(Reservation reservation, SmsType type, String message) {
		SmsNotification sms = new SmsNotification();
		sms.setReservation(reservation);
		sms.setRecipient(reservation.getUser().getMobileNumber());
		sms.setType(type);
		sms.setMessage(message.length() > 600 ? message.substring(0, 600) : message);
		sms.setStatus(SmsStatus.QUEUED);
		sms.setNextAttemptAt(Instant.now());
		return repo.save(sms);
	}

	// ---------- message texts ----------

	public void queueConfirmation(Reservation r) {
		enqueue(r, SmsType.CONFIRMATION, "MaraMate: You're confirmed for " + r.getEvent().getTitle() + " on "
				+ WHEN.format(r.getEvent().getStartTime()) + ". " + where(r)
				+ " E-ticket: " + frontendUrl + "/reservations/" + r.getId());
	}

	public void queueReminder(Reservation r) {
		enqueue(r, SmsType.REMINDER, "MaraMate reminder: " + r.getEvent().getTitle() + " starts "
				+ WHEN.format(r.getEvent().getStartTime()) + " at " + r.getEvent().getVenue().getName() + ". "
				+ where(r) + " Show your e-ticket: " + frontendUrl + "/reservations/" + r.getId());
	}

	public void queueEventCancelled(Reservation r) {
		enqueue(r, SmsType.EVENT_CANCELLED, "MaraMate: " + r.getEvent().getTitle() + " on "
				+ WHEN.format(r.getEvent().getStartTime()) + " was cancelled. Your reservation " + r.getReference()
				+ " is cancelled. The organizer will contact you about any refund.");
	}

	public void queueEventChanged(Reservation r) {
		enqueue(r, SmsType.EVENT_CHANGED, "MaraMate: The start time of " + r.getEvent().getTitle() + " changed. It now starts "
				+ WHEN.format(r.getEvent().getStartTime()) + ". Your reservation " + r.getReference() + " still stands.");
	}

	public void queuePaymentDeadline(Reservation r) {
		enqueue(r, SmsType.PAYMENT_DEADLINE, "MaraMate: Pay for " + r.getEvent().getTitle()
				+ " within 10 minutes or your " + (r.getRoom() != null ? "room" : "seats") + " will be released. "
				+ frontendUrl + "/reservations/" + r.getId());
	}

	public boolean alreadyQueued(Long reservationId, SmsType type) {
		return repo.existsByReservationIdAndType(reservationId, type);
	}

	private static String where(Reservation r) {
		return r.getRoom() != null ? "Room: " + r.getRoom().getName() + "." : "Reservation " + r.getReference() + ".";
	}

	// ---------- dispatcher ----------

	/** Sends every message that is due. Each message is saved on its own, so one failure cannot block the rest. */
	public int dispatchDue() {
		List<SmsNotification> due = repo.findTop50ByNextAttemptAtLessThanEqualOrderByCreatedAtAsc(Instant.now());
		int sent = 0;
		for (SmsNotification sms : due) {
			if (sms.getStatus() == SmsStatus.SENT) {
				continue;
			}
			if (attempt(sms)) {
				sent++;
			}
		}
		return sent;
	}

	private boolean attempt(SmsNotification sms) {
		sms.setAttempts(sms.getAttempts() + 1);
		try {
			gateway.send(sms.getRecipient(), sms.getMessage());
			sms.setStatus(SmsStatus.SENT);
			sms.setSentAt(Instant.now());
			sms.setError(null);
			sms.setNextAttemptAt(null);
			repo.save(sms);
			return true;
		} catch (SmsException | RuntimeException e) {
			String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
			sms.setError(reason.length() > 250 ? reason.substring(0, 250) : reason);
			if (sms.getAttempts() >= MAX_ATTEMPTS) {
				sms.setStatus(SmsStatus.FAILED);
				sms.setNextAttemptAt(null);
				log.warn("SMS {} to {} failed for good after {} attempts: {}", sms.getId(), sms.getRecipient(), sms.getAttempts(), reason);
			} else {
				sms.setStatus(SmsStatus.QUEUED);
				sms.setNextAttemptAt(Instant.now().plus(Duration.ofMinutes(sms.getAttempts())));
				log.info("SMS {} attempt {} failed, will retry: {}", sms.getId(), sms.getAttempts(), reason);
			}
			repo.save(sms);
			return false;
		}
	}
}
