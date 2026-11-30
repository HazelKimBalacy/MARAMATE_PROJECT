package edu.cit.balacy.MaraMate.integration;

import java.math.BigDecimal;
import java.util.Optional;

/** Starts a hosted checkout and answers whether it was paid. PayMongo in production, a test-mode stand-in in development. */
public interface PaymentProvider {

	/** "paymongo" or "simulated" (shown by GET /api/config). */
	String name();

	default boolean simulated() {
		return "simulated".equals(name());
	}

	Checkout createCheckout(CheckoutRequest request);

	/** Asks the provider whether the checkout was paid. Empty when not paid (yet). */
	Optional<PaidInfo> lookupPaid(String providerRef);

	record CheckoutRequest(Long reservationId, String reference, BigDecimal amount, String itemName,
						   String description, String successUrl, String cancelUrl) {
	}

	record Checkout(String providerRef, String url) {
	}

	/** amount is in pesos and may be null if the provider did not report it. */
	record PaidInfo(String paymentId, String method, BigDecimal amount) {
	}
}
