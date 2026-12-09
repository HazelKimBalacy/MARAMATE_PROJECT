package edu.cit.balacy.MaraMate;

import edu.cit.balacy.MaraMate.dto.ReservationDtos.CreateReservationRequest;
import edu.cit.balacy.MaraMate.dto.ReservationDtos.ReservationView;
import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.integration.PayMongoProvider;
import edu.cit.balacy.MaraMate.integration.PaymentProvider;
import edu.cit.balacy.MaraMate.integration.SemaphoreSmsGateway;
import edu.cit.balacy.MaraMate.integration.SmsException;
import edu.cit.balacy.MaraMate.integration.TmdbClient;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.*;
import edu.cit.balacy.MaraMate.security.JwtService;
import edu.cit.balacy.MaraMate.service.ReservationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Hardening activity tests (added only; no existing test or source file was changed).
 * Covers: valid request, invalid request (400), unauthenticated (401), another user's record (404),
 * wrong role (403), no password hash in responses, and external system failures (PayMongo, TMDB, Semaphore).
 */
@SpringBootTest
@AutoConfigureMockMvc
class HardeningTests {

	@Autowired MockMvc mvc;
	@Autowired UserRepository users;
	@Autowired VenueRepository venues;
	@Autowired SeatRepository seats;
	@Autowired MarathonEventRepository events;
	@Autowired ReservationService reservationService;
	@Autowired JwtService jwt;

	private User owner;
	private User other;
	private Long ownerReservationId;

	private User user(String email, Role role) {
		User u = new User();
		u.setFullName("Hardening " + role);
		u.setEmail(email);
		u.setMobileNumber("09171234567");
		u.setPasswordHash("$2a$10$not-a-real-hash-for-tests-only");
		u.setRole(role);
		u.setStatus(AccountStatus.ACTIVE);
		return users.save(u);
	}

	private String bearer(User u) {
		return "Bearer " + jwt.issue(u);
	}

	@BeforeEach
	void setUp() {
		String tag = String.valueOf(System.nanoTime());
		User organizer = user("h-org" + tag + "@t.test", Role.ORGANIZER);
		owner = user("h-owner" + tag + "@t.test", Role.MOVIEGOER);
		other = user("h-other" + tag + "@t.test", Role.MOVIEGOER);

		Venue v = new Venue();
		v.setOwner(organizer);
		v.setName("Hardening Hall " + tag);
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
		e.setTitle("Hardening Marathon " + tag);
		e.setStartTime(Instant.now().plus(10, ChronoUnit.DAYS));
		e.setEndTime(Instant.now().plus(10, ChronoUnit.DAYS).plus(4, ChronoUnit.HOURS));
		e.setSeatPrice(new BigDecimal("150.00"));
		e.setReservationType(ReservationType.SEATS);
		e.setStatus(EventStatus.PUBLISHED);
		Long eventId = events.save(e).getId();

		ReservationView r = reservationService.create(owner.getId(),
				new CreateReservationRequest(eventId, List.of(seatId), null, null));
		ownerReservationId = r.id();
	}

	// ---- valid request ----

	@Test
	void register_validRequest_returns201_andHidesPasswordHash() throws Exception {
		String body = "{\"fullName\":\"Hazel Test\",\"email\":\"valid" + System.nanoTime()
				+ "@t.test\",\"mobileNumber\":\"09171234567\",\"password\":\"Passw0rd!\",\"role\":\"MOVIEGOER\"}";
		mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.passwordHash").doesNotExist())
				.andExpect(jsonPath("$.password").doesNotExist());
	}

	// ---- invalid request (400) ----

	@Test
	void register_invalidEmailAndShortPassword_returns400WithFieldErrors() throws Exception {
		String body = "{\"fullName\":\"X\",\"email\":\"not-an-email\",\"mobileNumber\":\"123\",\"password\":\"short\"}";
		mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").exists())
				.andExpect(jsonPath("$.fieldErrors.email").exists())
				.andExpect(jsonPath("$.fieldErrors.mobileNumber").exists())
				.andExpect(jsonPath("$.fieldErrors.password").exists());
	}

	@Test
	void login_wrongPassword_returns401WithClearMessage() throws Exception {
		String body = "{\"email\":\"nobody" + System.nanoTime() + "@t.test\",\"password\":\"wrong-password\"}";
		mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value("Incorrect email or password."));
	}

	// ---- unauthenticated (401) ----

	@Test
	void getReservations_noToken_returns401JsonWithoutInternalDetails() throws Exception {
		mvc.perform(get("/api/reservations"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value("Please log in to continue."))
				.andExpect(content().string(not(containsString("Exception"))));
	}

	@Test
	void getReservations_garbageToken_returns401() throws Exception {
		mvc.perform(get("/api/reservations").header("Authorization", "Bearer not.a.real.token"))
				.andExpect(status().isUnauthorized());
	}

	// ---- another user's record (403 / 404) ----

	@Test
	void getReservation_otherUser_returns404() throws Exception {
		mvc.perform(get("/api/reservations/" + ownerReservationId).header("Authorization", bearer(other)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Reservation not found."));
		mvc.perform(get("/api/reservations/" + ownerReservationId).header("Authorization", bearer(owner)))
				.andExpect(status().isOk());
	}

	@Test
	void cancelReservation_otherUser_returns404_andOwnerReservationStaysPending() throws Exception {
		mvc.perform(post("/api/reservations/" + ownerReservationId + "/cancel").header("Authorization", bearer(other)))
				.andExpect(status().isNotFound());
		assertEquals(ReservationStatus.PENDING_PAYMENT, reservationService.get(owner.getId(), ownerReservationId).status());
	}

	// ---- wrong role (403) ----

	@Test
	void moviegoer_callingOrganizerEndpoint_returns403() throws Exception {
		mvc.perform(get("/api/organizer/venues").header("Authorization", bearer(owner)))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").exists());
	}

	// ---- external system failures ----

	@Test
	void payMongo_unreachable_createCheckoutReturnsFriendly503NotACrash() {
		// Port 1 refuses connections, which behaves like the provider being down.
		PayMongoProvider down = new PayMongoProvider("sk_test_fake", "http://127.0.0.1:1", "gcash,card");
		PaymentProvider.CheckoutRequest req = new PaymentProvider.CheckoutRequest(1L, "MM-TEST01",
				new BigDecimal("150.00"), "Test Marathon", "A1", "http://localhost/ok", "http://localhost/no");
		ApiException ex = assertThrows(ApiException.class, () -> down.createCheckout(req));
		assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
		assertTrue(ex.getMessage().contains("payment service"));
		assertFalse(ex.getMessage().contains("127.0.0.1"), "internal host must not leak to the user");
	}

	@Test
	void payMongo_unreachable_lookupPaidReturnsFriendly503() {
		PayMongoProvider down = new PayMongoProvider("sk_test_fake", "http://127.0.0.1:1", "gcash,card");
		ApiException ex = assertThrows(ApiException.class, () -> down.lookupPaid("cs_123"));
		assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
	}

	@Test
	void tmdb_noKeyOrUnreachable_returns503WithManualEntryFallback() {
		TmdbClient noKey = new TmdbClient("", "http://127.0.0.1:1");
		ApiException a = assertThrows(ApiException.class, () -> noKey.search("Moana"));
		assertEquals(HttpStatus.SERVICE_UNAVAILABLE, a.getStatus());

		TmdbClient down = new TmdbClient("fake-v3-key", "http://127.0.0.1:1");
		ApiException b = assertThrows(ApiException.class, () -> down.search("Moana"));
		assertEquals(HttpStatus.SERVICE_UNAVAILABLE, b.getStatus());
		assertTrue(b.getMessage().contains("unavailable"));
	}

	@Test
	void semaphore_unreachable_throwsSmsExceptionSoTheDispatcherCanRetry() {
		SemaphoreSmsGateway down = new SemaphoreSmsGateway("fake-key", "MaraMate", "http://127.0.0.1:1");
		SmsException ex = assertThrows(SmsException.class, () -> down.send("09171234567", "hello"));
		assertTrue(ex.getMessage().startsWith("Could not reach Semaphore"));
	}
}
