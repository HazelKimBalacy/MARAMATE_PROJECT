package edu.cit.balacy.MaraMate.integration;

import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.util.HttpCalls;
import edu.cit.balacy.MaraMate.util.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * PayMongo Checkout Sessions (https://developers.paymongo.com): the moviegoer pays on PayMongo's hosted page, so card and
 * wallet details never reach MaraMate (NFR-014). Payment results arrive by webhook and by the sync endpoint.
 */
public class PayMongoProvider implements PaymentProvider {

	private static final Logger log = LoggerFactory.getLogger(PayMongoProvider.class);
	private static final String UNAVAILABLE = "We could not reach the payment service. Please try again in a moment.";

	private final String authHeader;
	private final String baseUrl;
	private final List<String> methods;

	public PayMongoProvider(String secretKey, String baseUrl, String paymentMethodsCsv) {
		this.authHeader = "Basic " + Base64.getEncoder().encodeToString((secretKey + ":").getBytes(StandardCharsets.UTF_8));
		this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
		List<String> parsed = new ArrayList<>();
		for (String m : paymentMethodsCsv.split(",")) {
			if (!m.isBlank()) {
				parsed.add(m.trim());
			}
		}
		this.methods = parsed.isEmpty() ? List.of("gcash", "paymaya", "card") : parsed;
	}

	@Override
	public String name() {
		return "paymongo";
	}

	@Override
	public Checkout createCheckout(CheckoutRequest r) {
		long centavos = r.amount().movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();

		Map<String, Object> lineItem = new LinkedHashMap<>();
		lineItem.put("currency", "PHP");
		lineItem.put("amount", centavos);
		lineItem.put("name", clip(r.itemName(), 100));
		lineItem.put("quantity", 1);
		lineItem.put("description", clip(r.description(), 200));

		Map<String, Object> attributes = new LinkedHashMap<>();
		attributes.put("line_items", List.of(lineItem));
		attributes.put("payment_method_types", methods);
		attributes.put("description", "MaraMate reservation " + r.reference());
		attributes.put("reference_number", r.reference());
		attributes.put("metadata", Map.of("reservation_id", String.valueOf(r.reservationId())));
		attributes.put("success_url", r.successUrl());
		attributes.put("cancel_url", r.cancelUrl());
		attributes.put("send_email_receipt", false);
		attributes.put("show_description", true);
		attributes.put("show_line_items", true);

		String body = Json.write(Map.of("data", Map.of("attributes", attributes)));
		try {
			HttpCalls.Reply reply = HttpCalls.postJson(baseUrl + "/v1/checkout_sessions", body, Map.of(
					"Authorization", authHeader, "Accept", "application/json"));
			if (!reply.ok()) {
				log.error("PayMongo rejected the checkout (HTTP {}): {}", reply.status(), clip(reply.body(), 500));
				throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE);
			}
			Object root = Json.parse(reply.body());
			String id = Json.str(root, "data", "id");
			String url = Json.str(root, "data", "attributes", "checkout_url");
			if (id == null || url == null) {
				log.error("PayMongo checkout reply had no id or checkout_url.");
				throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE);
			}
			return new Checkout(id, url);
		} catch (IOException | IllegalArgumentException e) {
			log.error("PayMongo checkout request failed: {}", e.getMessage());
			throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE);
		}
	}

	@Override
	public Optional<PaidInfo> lookupPaid(String providerRef) {
		try {
			HttpCalls.Reply reply = HttpCalls.get(baseUrl + "/v1/checkout_sessions/" + HttpCalls.urlEncode(providerRef),
					Map.of("Authorization", authHeader, "Accept", "application/json"));
			if (!reply.ok()) {
				log.warn("PayMongo session lookup answered HTTP {}", reply.status());
				throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE);
			}
			return paidInfoFromSession(Json.parse(reply.body()));
		} catch (IOException | IllegalArgumentException e) {
			log.warn("PayMongo session lookup failed: {}", e.getMessage());
			throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE);
		}
	}

	/** Reads a checkout session (API reply or webhook payload) and returns the paid payment, if any. */
	public static Optional<PaidInfo> paidInfoFromSession(Object sessionRoot) {
		for (Object payment : Json.list(sessionRoot, "data", "attributes", "payments")) {
			if ("paid".equals(Json.str(payment, "attributes", "status"))) {
				return Optional.of(paymentInfo(payment));
			}
		}
		return Optional.empty();
	}

	/** Reads one PayMongo payment resource: {id, attributes:{amount (centavos), source:{type}}}. */
	public static PaidInfo paymentInfo(Object payment) {
		Long cents = Json.lng(payment, "attributes", "amount");
		BigDecimal pesos = cents == null ? null : BigDecimal.valueOf(cents).movePointLeft(2);
		return new PaidInfo(Json.str(payment, "id"), Json.str(payment, "attributes", "source", "type"), pesos);
	}

	private static String clip(String text, int max) {
		if (text == null) {
			return "";
		}
		return text.length() <= max ? text : text.substring(0, max);
	}
}
