package edu.cit.balacy.MaraMate.integration;

/** An SMS could not be delivered. The dispatcher records the message and retries (FR-057). */
public class SmsException extends Exception {

	public SmsException(String message) {
		super(message);
	}
}
