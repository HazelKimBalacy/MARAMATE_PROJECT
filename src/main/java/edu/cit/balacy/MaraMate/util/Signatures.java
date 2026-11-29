package edu.cit.balacy.MaraMate.util;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/** PayMongo webhook signature check (FR-041, NFR-011). */
public final class Signatures {

	private Signatures() {
	}

	/**
	 * Header format: {@code t=<unix time>,te=<test signature>,li=<live signature>}. The signed text is
	 * {@code <t>.<raw body>} and the signature is its HMAC-SHA256 (hex) under the webhook secret.
	 * Returns false for a missing, malformed or wrong signature.
	 */
	public static boolean validPaymongoSignature(String header, String rawBody, String webhookSecret) {
		if (header == null || header.isBlank() || rawBody == null || webhookSecret == null || webhookSecret.isBlank()) {
			return false;
		}
		String timestamp = null;
		String test = null;
		String live = null;
		for (String part : header.split(",")) {
			int eq = part.indexOf('=');
			if (eq <= 0) {
				continue;
			}
			String key = part.substring(0, eq).trim();
			String value = part.substring(eq + 1).trim();
			switch (key) {
				case "t" -> timestamp = value;
				case "te" -> test = value;
				case "li" -> live = value;
				default -> {
				}
			}
		}
		if (timestamp == null || timestamp.isEmpty()) {
			return false;
		}
		String expected = hmacSha256Hex(webhookSecret, timestamp + "." + rawBody);
		return constantTimeEquals(expected, test) || constantTimeEquals(expected, live);
	}

	public static String hmacSha256Hex(String secret, String text) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
		} catch (Exception e) {
			throw new IllegalStateException("HmacSHA256 is required to verify webhooks.", e);
		}
	}

	private static boolean constantTimeEquals(String expected, String actual) {
		if (actual == null || actual.isEmpty()) {
			return false;
		}
		return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
	}
}
