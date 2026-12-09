package edu.cit.balacy.MaraMate;

import edu.cit.balacy.MaraMate.dto.ReservationDtos.CreateReservationRequest;
import edu.cit.balacy.MaraMate.integration.PayMongoProvider;
import edu.cit.balacy.MaraMate.integration.PaymentProvider;
import edu.cit.balacy.MaraMate.integration.TmdbClient;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.*;
import edu.cit.balacy.MaraMate.security.JwtService;
import edu.cit.balacy.MaraMate.service.ReservationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * External system failure, end to end through the app's own endpoints: PayMongo and TMDB are configured but
 * unreachable (port 1 refuses connections). The app must answer 503 with a clear message, not crash, not leak the
 * provider address, and not save a half-finished payment.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ExternalIntegrationFailureTests {

	@TestConfiguration
	static class UnreachableProviders {
		@Bean
		@Primary
		PaymentProvider unreachablePayMongo() {
			return new PayMongoProvider("sk_test_fake", "http://127.0.0.1:1", "gcash,card");
		}

		@Bean
		@Primary
		TmdbClient unreachableTmdb() {
			return new TmdbClient("fake-v3-key", "http://127.0.0.1:1");
		}
	}

	@Autowired MockMvc mvc;
	@Autowired UserRepository users;
	@Autowired VenueRepository venues;
	@Autowired SeatRepository seats;
	@Autowired MarathonEventRepository events;
	@Autowired ReservationRepository reservations;
	@Autowired PaymentRepository payments;
	@Autowired ReservationService reservationService;
	@Autowired JwtService jwt;

	private User goer;
	private User organizer;
	private Long reservationId;

	private User user(String prefix, Role role) {
		User u = new User();
		u.setFullName("Integration " + role);
		u.setEmail(prefix + System.nanoTime() + "@t.test");
		u.setMobileNumber("09171234567");
		u.setPasswordHash("x");
		u.setRole(role);
		u.setStatus(AccountStatus.ACTIVE);
		return users.save(u);
	}

	@BeforeEach
	void setUp() {
		organizer = user("x-org", Role.ORGANIZER);
		goer = user("x-goer", Role.MOVIEGOER);
		Venue v = new Venue();
		v.setOwner(organizer);
		v.setName("Integration Hall " + System.nanoTime());
		v.setAddress("Cebu");
		v.setType(VenueType.CINEMA);
		v.setCapacity(1);
		v = venues.save(v);
		Seat s = new Seat();
		s.setVenue(v);
		s.setRowLabel("A");
		s.setSeatNumber(1);
		Long seatId = seats.save(s).getId();
		MarathonEvent e = new MarathonEvent();
		e.setOwner(organizer);
		e.setVenue(v);
		e.setTitle("Integration Marathon " + System.nanoTime());
		e.setStartTime(Instant.now().plus(10, ChronoUnit.DAYS));
		e.setEndTime(Instant.now().plus(10, ChronoUnit.DAYS).plus(4, ChronoUnit.HOURS));
		e.setSeatPrice(new BigDecimal("150.00"));
		e.setReservationType(ReservationType.SEATS);
		e.setStatus(EventStatus.PUBLISHED);
		Long eventId = events.save(e).getId();
		reservationId = reservationService.create(goer.getId(),
				new CreateReservationRequest(eventId, List.of(seatId), null, null)).id();
	}

	@Test
	void payMongoDown_payEndpointReturns503_andSavesNoPaymentAndKeepsTheHold() throws Exception {
		mvc.perform(post("/api/reservations/" + reservationId + "/pay").header("Authorization", "Bearer " + jwt.issue(goer)))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.message").value("We could not reach the payment service. Please try again in a moment."))
				.andExpect(content().string(not(containsString("127.0.0.1"))))
				.andExpect(content().string(not(containsString("Exception"))));

		assertTrue(payments.findByReservationIdOrderByCreatedAtDesc(reservationId).isEmpty(),
				"no half-finished payment record may be saved");
		assertEquals(ReservationStatus.PENDING_PAYMENT, reservations.findById(reservationId).orElseThrow().getStatus(),
				"the seat hold stays so the moviegoer can retry");
	}

	@Test
	void tmdbDown_movieSearchReturns503WithManualEntryFallbackMessage() throws Exception {
		mvc.perform(get("/api/organizer/tmdb/search").param("q", "Moana")
						.header("Authorization", "Bearer " + jwt.issue(organizer)))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.message").value(containsString("unavailable")))
				.andExpect(content().string(not(containsString("api_key"))))
				.andExpect(content().string(not(containsString("fake-v3-key"))));
	}

	@Test
	void appKeepsServingOtherRequestsWhileProvidersAreDown() throws Exception {
		mvc.perform(post("/api/reservations/" + reservationId + "/pay").header("Authorization", "Bearer " + jwt.issue(goer)))
				.andExpect(status().isServiceUnavailable());
		mvc.perform(get("/api/events")).andExpect(status().isOk());
		mvc.perform(get("/api/reservations/" + reservationId).header("Authorization", "Bearer " + jwt.issue(goer)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));
	}
}
