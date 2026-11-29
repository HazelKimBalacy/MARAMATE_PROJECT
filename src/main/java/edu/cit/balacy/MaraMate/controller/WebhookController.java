package edu.cit.balacy.MaraMate.controller;

import edu.cit.balacy.MaraMate.service.PaymentService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * PayMongo calls this when a payment succeeds or fails. It is public (PayMongo has no login), so the only protection is the
 * HMAC signature in the Paymongo-Signature header, checked against the raw body before anything is read (NFR-011).
 */
@RestController
@RequestMapping("/api/webhooks")
public class WebhookController {

	private final PaymentService payments;

	public WebhookController(PaymentService payments) {
		this.payments = payments;
	}

	@PostMapping("/paymongo")
	public ResponseEntity<Map<String, String>> paymongo(@RequestBody String rawBody,
														@RequestHeader(name = "Paymongo-Signature", required = false) String signature) {
		payments.handleWebhook(rawBody, signature);
		return ResponseEntity.ok(Map.of("status", "ok"));
	}
}
