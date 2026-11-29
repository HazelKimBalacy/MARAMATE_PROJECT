package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.dto.ReservationDtos.PayResponse;
import edu.cit.balacy.MaraMate.dto.ReservationDtos.ReservationView;
import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.integration.PayMongoProvider;
import edu.cit.balacy.MaraMate.integration.PaymentProvider;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.PaymentRepository;
import edu.cit.balacy.MaraMate.repository.ReservationRepository;
import edu.cit.balacy.MaraMate.util.Json;
import edu.cit.balacy.MaraMate.util.Signatures;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * Payments (FR-040 to FR-046). The moviegoer pays on the provider's hosted page. The result reaches us by webhook
 * (the trusted path, signature-checked) or by the sync endpoint when the moviegoer returns to the site.
 * Both end in {@link #recordPaid}, which is idempotent, so a repeated webhook cannot confirm twice.
 */
@Service
public class PaymentService {

	private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

	private final PaymentProvider provider;
	private final PaymentRepository payments;
	private final ReservationRepository reservations;
	private final ReservationService reservationService;
	private final ReservationLifecycle lifecycle;
	private final TransactionTemplate tx;
	private final String webhookSecret;
	private final String frontendUrl;

	public PaymentService(PaymentProvider provider, PaymentRepository payments, ReservationRepository reservations,
						  ReservationService reservationService, ReservationLifecycle lifecycle,
						  PlatformTransactionManager txManager,
						  @Value("${maramate.paymongo.webhook-secret:}") String webhookSecret,
						  @Value("${maramate.frontend-url:http://localhost:5173}") String frontendUrl) {
		this.provider = provider;
		this.payments = payments;
		this.reservations = reservations;
		this.reservationService = reservationService;
		this.lifecycle = lifecycle;
		this.tx = new TransactionTemplate(txManager);
		this.webhookSecret = webhookSecret == null ? "" : webhookSecret.trim();
		this.frontendUrl = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;
	}

	public String providerName() {
		return provider.name();
	}

	// ---------- moviegoer actions ----------

	public PayResponse startPayment(Long userId, Long reservationId) {
		Reservation r = tx.execute(s -> reservationService.owned(userId, reservationId));
		requirePayable(r);

		if (!provider.simulated()) {
			Optional<Payment> latest = tx.execute(s -> payments.findFirstByReservationIdOrderByCreatedAtDesc(reservationId));
			if (latest.isPresent() && latest.get().getStatus() == PaymentStatus.PENDING && latest.get().getCheckoutUrl() != null) {
				return new PayResponse(latest.get().getCheckoutUrl(), false); // same session, so no double charge
			}
		}

		String description = tx.execute(s -> describe(r));
		PaymentProvider.Checkout checkout = provider.createCheckout(new PaymentProvider.CheckoutRequest(
				r.getId(), r.getReference(), r.getAmount(), r.getEvent().getTitle(), description,
				frontendUrl + "/reservations/" + r.getId() + "?payment=success",
				frontendUrl + "/reservations/" + r.getId() + "?payment=cancelled"));

		tx.executeWithoutResult(s -> {
			Payment p = new Payment();
			p.setReservation(reservations.getReferenceById(reservationId));
			p.setProviderRef(checkout.providerRef());
			p.setCheckoutUrl(checkout.url());
			p.setAmount(r.getAmount());
			p.setStatus(PaymentStatus.PENDING);
			payments.save(p);
		});
		return new PayResponse(checkout.url(), provider.simulated());
	}

	/** Called when the moviegoer returns from the provider: ask the provider directly instead of waiting for the webhook. */
	public ReservationView syncPayment(Long userId, Long reservationId) {
		Reservation r = tx.execute(s -> reservationService.owned(userId, reservationId));
		if (r.getStatus() == ReservationStatus.PENDING_PAYMENT && !provider.simulated()) {
			Optional<Payment> latest = tx.execute(s -> payments.findFirstByReservationIdOrderByCreatedAtDesc(reservationId));
			if (latest.isPresent() && latest.get().getProviderRef() != null) {
				Optional<PaymentProvider.PaidInfo> paid = provider.lookupPaid(latest.get().getProviderRef());
				if (paid.isPresent()) {
					recordPaid(latest.get().getProviderRef(), paid.get());
				}
			}
		}
		return tx.execute(s -> reservationService.view(reservationService.owned(userId, reservationId)));
	}

	/** Test-mode payment button. Only exists while the simulated provider is active; real deployments answer 404. */
	public ReservationView simulatePayment(Long userId, Long reservationId) {
		if (!provider.simulated()) {
			throw new ApiException(HttpStatus.NOT_FOUND, "Not found.");
		}
		Reservation r = tx.execute(s -> reservationService.owned(userId, reservationId));
		requirePayable(r);
		String ref = tx.execute(s -> {
			Optional<Payment> latest = payments.findFirstByReservationIdOrderByCreatedAtDesc(reservationId);
			if (latest.isPresent() && latest.get().getStatus() == PaymentStatus.PENDING && latest.get().getProviderRef() != null) {
				return latest.get().getProviderRef();
			}
			Payment p = new Payment();
			p.setReservation(reservations.getReferenceById(reservationId));
			p.setProviderRef("SIM-" + r.getReference() + "-" + System.nanoTime());
			p.setAmount(r.getAmount());
			p.setStatus(PaymentStatus.PENDING);
			return payments.save(p).getProviderRef();
		});
		recordPaid(ref, new PaymentProvider.PaidInfo("SIM", "simulated", r.getAmount()));
		return tx.execute(s -> reservationService.view(reservationService.owned(userId, reservationId)));
	}

	private void requirePayable(Reservation r) {
		if (r.getStatus() != ReservationStatus.PENDING_PAYMENT) {
			throw new ApiException(HttpStatus.CONFLICT, "This reservation can no longer be paid.");
		}
		if (r.getExpiresAt() != null && !r.getExpiresAt().isAfter(Instant.now())) {
			throw new ApiException(HttpStatus.CONFLICT, "The 30-minute payment window has ended. Please reserve again.");
		}
	}

	private String describe(Reservation r) {
		if (r.getRoom() != null) {
			return r.getRoom().getName() + " for " + r.getGroupSize() + " guests";
		}
		return String.join(", ", reservationService.view(r).seats());
	}

	// ---------- webhook ----------

	/** Verifies the signature, then handles the event. Throws 401 for a bad signature (NFR-011). */
	public void handleWebhook(String rawBody, String signatureHeader) {
		if (!Signatures.validPaymongoSignature(signatureHeader, rawBody, webhookSecret)) {
			throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid webhook signature.");
		}
		Object root;
		try {
			root = Json.parse(rawBody);
		} catch (IllegalArgumentException e) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "The webhook body is not valid JSON.");
		}
		String type = Json.str(root, "data", "attributes", "type");
		Object resource = Json.get(root, "data", "attributes", "data");
		if (type == null || resource == null) {
			return; // nothing we act on
		}
		switch (type) {
			case "checkout_session.payment.paid" -> {
				String sessionId = Json.str(resource, "id");
				Optional<PaymentProvider.PaidInfo> paid = PayMongoProvider.paidInfoFromSession(Map.of("data", resource));
				if (sessionId != null && paid.isPresent()) {
					recordPaid(sessionId, paid.get());
				}
			}
			case "payment.failed" -> {
				String reservationId = Json.str(resource, "attributes", "metadata", "reservation_id");
				if (reservationId != null) {
					markLatestPendingFailed(reservationId);
				}
			}
			default -> log.debug("Ignoring webhook event {}", type);
		}
	}

	private void markLatestPendingFailed(String reservationIdText) {
		try {
			Long id = Long.valueOf(reservationIdText);
			tx.executeWithoutResult(s -> payments.findFirstByReservationIdOrderByCreatedAtDesc(id).ifPresent(p -> {
				if (p.getStatus() == PaymentStatus.PENDING) {
					p.setStatus(PaymentStatus.FAILED); // the reservation stays PENDING_PAYMENT so the moviegoer can retry (FR-045)
					payments.save(p);
				}
			}));
		} catch (NumberFormatException e) {
			log.warn("Webhook carried a bad reservation id.");
		}
	}

	// ---------- paid ----------

	/**
	 * Step 1 (own transaction): mark the payment PAID. Step 2 (own transaction): confirm the reservation.
	 * They are separate so that a failure to confirm never loses the fact that money arrived.
	 */
	void recordPaid(String providerRef, PaymentProvider.PaidInfo info) {
		Long reservationId = tx.execute(s -> {
			Payment p = payments.findByProviderRefForUpdate(providerRef).orElse(null);
			if (p == null) {
				log.warn("Payment notification for an unknown reference {}", providerRef);
				return null;
			}
			if (p.getStatus() != PaymentStatus.PAID) {
				if (info.amount() != null && info.amount().compareTo(p.getAmount()) < 0) {
					p.setStatus(PaymentStatus.FAILED); // underpaid: never confirm, flag for the organizer
					p.setNeedsReview(true);
					payments.save(p);
					log.warn("Payment {} was underpaid ({} of {}).", p.getId(), info.amount(), p.getAmount());
					return null;
				}
				p.setStatus(PaymentStatus.PAID);
				p.setPaidAt(Instant.now());
				p.setMethod(info.method());
				payments.save(p);
			}
			return p.getReservation().getId();
		});
		if (reservationId == null) {
			return;
		}
		try {
			tx.executeWithoutResult(s -> confirmAfterPayment(reservationId));
		} catch (DataIntegrityViolationException e) {
			// Someone else took the seat in the instant between our check and our write.
			tx.executeWithoutResult(s -> lifecycle.flagPaidPaymentsForReview(reservationId));
		}
	}

	private void confirmAfterPayment(Long reservationId) {
		Reservation r = reservations.findByIdForUpdate(reservationId).orElse(null);
		if (r == null) {
			return;
		}
		switch (r.getStatus()) {
			case CONFIRMED -> { /* already done: a repeated webhook changes nothing */ }
			case PENDING_PAYMENT -> lifecycle.confirm(r);
			case EXPIRED -> {
				// Paid after the 30 minutes ran out (FR-044): confirm only if nobody else took the seats.
				if (lifecycle.reactivate(r)) {
					lifecycle.confirm(r);
				} else {
					lifecycle.flagPaidPaymentsForReview(reservationId);
				}
			}
			case CANCELLED -> lifecycle.flagPaidPaymentsForReview(reservationId);
		}
	}
}
