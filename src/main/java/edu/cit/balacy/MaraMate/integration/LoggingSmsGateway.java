package edu.cit.balacy.MaraMate.integration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Used when no Semaphore API key is configured: writes the message to the log and reports success. */
public class LoggingSmsGateway implements SmsGateway {

	private static final Logger log = LoggerFactory.getLogger(LoggingSmsGateway.class);

	@Override
	public String name() {
		return "log";
	}

	@Override
	public void send(String mobileNumber, String message) {
		log.info("SMS (log-only gateway, nothing was sent) to {}: {}", mobileNumber, message);
	}
}
