package edu.cit.balacy.MaraMate.integration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Chooses the real or the development implementation of each external service from configuration. */
@Configuration
public class IntegrationConfig {

	private static final Logger log = LoggerFactory.getLogger(IntegrationConfig.class);

	/**
	 * maramate.payment.provider = auto (default), paymongo, or simulated.
	 * auto picks PayMongo when PAYMONGO_SECRET_KEY is set, otherwise the simulated test-mode provider.
	 */
	@Bean
	PaymentProvider paymentProvider(@Value("${maramate.payment.provider:auto}") String mode,
									@Value("${maramate.paymongo.secret-key:}") String secretKey,
									@Value("${maramate.paymongo.base-url:https://api.paymongo.com}") String baseUrl,
									@Value("${maramate.paymongo.payment-methods:gcash,paymaya,card}") String methods) {
		boolean hasKey = secretKey != null && !secretKey.isBlank();
		String choice = mode == null ? "auto" : mode.trim().toLowerCase();
		if ("paymongo".equals(choice) && !hasKey) {
			throw new IllegalStateException("maramate.payment.provider=paymongo needs PAYMONGO_SECRET_KEY.");
		}
		if ("paymongo".equals(choice) || ("auto".equals(choice) && hasKey)) {
			log.info("Payments: PayMongo checkout.");
			return new PayMongoProvider(secretKey.trim(), baseUrl, methods);
		}
		log.warn("Payments: SIMULATED test mode. No real money is collected. Set PAYMONGO_SECRET_KEY for real payments.");
		return new SimulatedPaymentProvider();
	}

	@Bean
	SmsGateway smsGateway(@Value("${maramate.sms.semaphore.api-key:}") String apiKey,
						  @Value("${maramate.sms.semaphore.sender-name:}") String senderName,
						  @Value("${maramate.sms.semaphore.base-url:https://api.semaphore.co}") String baseUrl) {
		if (apiKey != null && !apiKey.isBlank()) {
			log.info("SMS: Semaphore.");
			return new SemaphoreSmsGateway(apiKey.trim(), senderName, baseUrl);
		}
		log.warn("SMS: log-only gateway. Messages are written to the log, not sent. Set SEMAPHORE_API_KEY to send real SMS.");
		return new LoggingSmsGateway();
	}
}
