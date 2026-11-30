package edu.cit.balacy.MaraMate;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on the @Scheduled background jobs (reservation expiry, SMS dispatch, reminders). */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
