package edu.cit.balacy.MaraMate.integration;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Development stand-in used when no PayMongo key is configured. The "checkout" is an in-app page
 * (/pay/simulated/{id}) where the tester presses a button. No money moves. Never use in production:
 * set PAYMONGO_SECRET_KEY so the real provider is chosen (the simulate endpoint then answers 404).
 */
public class SimulatedPaymentProvider implements PaymentProvider {

	private static final AtomicLong COUNTER = new AtomicLong();

	@Override
	public String name() {
		return "simulated";
	}

	@Override
	public Checkout createCheckout(CheckoutRequest request) {
		String ref = "SIM-" + request.reference() + "-" + COUNTER.incrementAndGet();
		return new Checkout(ref, "/pay/simulated/" + request.reservationId());
	}

	@Override
	public Optional<PaidInfo> lookupPaid(String providerRef) {
		return Optional.empty();
	}
}
