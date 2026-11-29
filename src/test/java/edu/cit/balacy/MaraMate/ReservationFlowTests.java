package edu.cit.balacy.MaraMate;

import edu.cit.balacy.MaraMate.dto.ReservationDtos.CreateReservationRequest;
import edu.cit.balacy.MaraMate.dto.ReservationDtos.ReservationView;
import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.*;
import edu.cit.balacy.MaraMate.service.ReservationService;
import edu.cit.balacy.MaraMate.service.PaymentService;
import edu.cit.balacy.MaraMate.service.MaintenanceJobs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Real database (H2), real services. Covers the double-booking guarantee, payment, cancel and expiry. */
@SpringBootTest
class ReservationFlowTests {

	@Autowired UserRepository users;
	@Autowired VenueRepository venues;
	@Autowired SeatRepository seats;
	@Autowired MarathonEventRepository events;
	@Autowired ReservationRepository reservations;
	@Autowired ReservationSeatRepository reservationSeats;
	@Autowired TicketRepository tickets;
	@Autowired ReservationService reservationService;
	@Autowired PaymentService paymentService;
	@Autowired MaintenanceJobs jobs;

	private final List<Long> goers = new ArrayList<>();
	private Long eventId;
	private Long seatA;
	private Long seatB;

	private User user(String email, Role role) {
		User u = new User();
		u.setFullName("Test " + email);
		u.setEmail(email);
		u.setMobileNumber("09171234567");
		u.setPasswordHash("x");
		u.setRole(role);
		u.setStatus(AccountStatus.ACTIVE);
		return users.save(u);
	}

	@BeforeEach
	void setUp() {
		String tag = String.valueOf(System.nanoTime());
		User organizer = user("org" + tag + "@t.test", Role.ORGANIZER);
		goers.clear();
		for (int k = 0; k < 8; k++) {
			goers.add(user("goer" + k + "-" + tag + "@t.test", Role.MOVIEGOER).getId());
		}
		Venue v = new Venue();
		v.setOwner(organizer);
		v.setName("Hall " + tag);
		v.setAddress("Cebu");
		v.setType(VenueType.CINEMA);
		v.setCapacity(2);
		v = venues.save(v);
		Seat a = new Seat();
		a.setVenue(v); a.setRowLabel("A"); a.setSeatNumber(1);
		Seat b = new Seat();
		b.setVenue(v); b.setRowLabel("A"); b.setSeatNumber(2);
		seatA = seats.save(a).getId();
		seatB = seats.save(b).getId();
		MarathonEvent e = new MarathonEvent();
		e.setOwner(organizer);
		e.setVenue(v);
		e.setTitle("Test Marathon " + tag);
		e.setStartTime(Instant.now().plus(10, ChronoUnit.DAYS));
		e.setEndTime(Instant.now().plus(10, ChronoUnit.DAYS).plus(4, ChronoUnit.HOURS));
		e.setSeatPrice(new BigDecimal("150.00"));
		e.setReservationType(ReservationType.SEATS);
		e.setStatus(EventStatus.PUBLISHED);
		eventId = events.save(e).getId();
	}

	private ReservationView reserve(Long userId, Long... seatIds) {
		return reservationService.create(userId, new CreateReservationRequest(eventId, List.of(seatIds), null, null));
	}

	@Test
	void manyUsersRacingForOneSeatProduceExactlyOneReservation() throws Exception {
		int threads = goers.size();
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		CountDownLatch go = new CountDownLatch(1);
		AtomicInteger won = new AtomicInteger();
		AtomicInteger conflict = new AtomicInteger();
		List<Future<?>> done = new ArrayList<>();
		for (Long uid : goers) {
			done.add(pool.submit(() -> {
				go.await();
				try {
					reserve(uid, seatA);
					won.incrementAndGet();
				} catch (ApiException e) {
					if (e.getStatus().value() == 409) conflict.incrementAndGet();
				}
				return null;
			}));
		}
		go.countDown();
		for (Future<?> f : done) f.get(30, TimeUnit.SECONDS);
		pool.shutdown();
		assertEquals(1, won.get(), "exactly one booking may win the seat");
		assertEquals(threads - 1, conflict.get(), "everyone else gets a 409 conflict");
		assertEquals(1, reservationSeats.findActiveSeatIds(eventId, List.of(seatA, seatB)).size());
	}

	@Test
	void payingConfirmsAndIssuesOneTicket_confirmedReservationCannotBeCancelled() {
		ReservationView r = reserve(goers.get(0), seatA, seatB);
		assertEquals(ReservationStatus.PENDING_PAYMENT, r.status());
		assertEquals(new BigDecimal("300.00"), r.amount().setScale(2));

		paymentService.startPayment(goers.get(0), r.id());
		ReservationView paid = paymentService.simulatePayment(goers.get(0), r.id());
		assertEquals(ReservationStatus.CONFIRMED, paid.status());
		// Paying twice is refused and must not create a second ticket
		assertThrows(ApiException.class, () -> paymentService.simulatePayment(goers.get(0), r.id()));
		assertEquals(1, tickets.findAll().stream().filter(t -> t.getReservation().getId().equals(r.id())).count());

		assertThrows(ApiException.class, () -> reservationService.cancel(goers.get(0), r.id()));
		assertThrows(ApiException.class, () -> reserve(goers.get(1), seatA));
	}

	@Test
	void cancellingPendingReservationFreesTheSeat() {
		ReservationView r = reserve(goers.get(0), seatA);
		ReservationView cancelled = reservationService.cancel(goers.get(0), r.id());
		assertEquals(ReservationStatus.CANCELLED, cancelled.status());
		assertEquals(ReservationStatus.PENDING_PAYMENT, reserve(goers.get(1), seatA).status());
	}

	@Test
	void anotherUserCannotSeeOrCancelMyReservation() {
		ReservationView r = reserve(goers.get(0), seatA);
		assertThrows(ApiException.class, () -> reservationService.get(goers.get(1), r.id()));
		assertThrows(ApiException.class, () -> reservationService.cancel(goers.get(1), r.id()));
	}

	@Test
	void unpaidReservationExpiresAndReleasesTheSeat() {
		ReservationView r = reserve(goers.get(0), seatA);
		Reservation row = reservations.findById(r.id()).orElseThrow();
		row.setExpiresAt(Instant.now().minusSeconds(60));
		reservations.save(row);

		jobs.expireDueReservations();

		assertEquals(ReservationStatus.EXPIRED, reservations.findById(r.id()).orElseThrow().getStatus());
		assertEquals(ReservationStatus.PENDING_PAYMENT, reserve(goers.get(1), seatA).status());
	}

	@Test
	void rejectsBadInput() {
		assertThrows(ApiException.class, () -> reservationService.create(goers.get(0),
				new CreateReservationRequest(eventId, List.of(), null, null)));
		assertThrows(ApiException.class, () -> reservationService.create(goers.get(0),
				new CreateReservationRequest(eventId, List.of(999999L), null, null)));
		assertThrows(ApiException.class, () -> reservationService.create(goers.get(0),
				new CreateReservationRequest(987654L, List.of(seatA), null, null)));
	}
}
