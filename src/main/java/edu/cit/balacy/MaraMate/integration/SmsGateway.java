package edu.cit.balacy.MaraMate.integration;

/** Sends one text message. Implementations: Semaphore (production) and a log-only gateway (development). */
public interface SmsGateway {

	String name();

	void send(String mobileNumber, String message) throws SmsException;
}
