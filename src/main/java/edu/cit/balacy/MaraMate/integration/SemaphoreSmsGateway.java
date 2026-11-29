package edu.cit.balacy.MaraMate.integration;

import edu.cit.balacy.MaraMate.util.HttpCalls;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Semaphore SMS API (https://semaphore.co/docs): POST /api/v4/messages with apikey, number, message, sendername. */
public class SemaphoreSmsGateway implements SmsGateway {

	private final String apiKey;
	private final String senderName;
	private final String baseUrl;

	public SemaphoreSmsGateway(String apiKey, String senderName, String baseUrl) {
		this.apiKey = apiKey;
		this.senderName = senderName == null ? "" : senderName.trim();
		this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
	}

	@Override
	public String name() {
		return "semaphore";
	}

	@Override
	public void send(String mobileNumber, String message) throws SmsException {
		Map<String, String> form = new LinkedHashMap<>();
		form.put("apikey", apiKey);
		form.put("number", mobileNumber);
		form.put("message", message);
		if (!senderName.isEmpty()) {
			form.put("sendername", senderName);
		}
		try {
			HttpCalls.Reply reply = HttpCalls.postForm(baseUrl + "/api/v4/messages", form);
			if (!reply.ok()) {
				throw new SmsException("Semaphore answered HTTP " + reply.status() + ": " + shorten(reply.body()));
			}
		} catch (IOException e) {
			throw new SmsException("Could not reach Semaphore: " + shorten(e.getMessage()));
		}
	}

	private static String shorten(String text) {
		if (text == null) {
			return "";
		}
		String flat = text.replaceAll("\\s+", " ").trim();
		return flat.length() > 180 ? flat.substring(0, 180) + "..." : flat;
	}
}
