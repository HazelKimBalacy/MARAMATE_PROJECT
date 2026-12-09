package edu.cit.balacy.MaraMate;

import edu.cit.balacy.MaraMate.dto.ReservationDtos.CreateReservationRequest;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.*;
import edu.cit.balacy.MaraMate.security.JwtService;
import edu.cit.balacy.MaraMate.service.ReservationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Hardening: paginated lists, ownership on paged data, and all-or-nothing staff creation. */
@SpringBootTest
@AutoConfigureMockMvc
class PaginationAndIntegrityTests {

	@Autowired MockMvc mvc;
	@Autowired UserRepository users;
	@Autowired VenueRepository venues;
	@Autowired SeatRepository seats;
	@Autowired MarathonEventRepository events;
	@Autowired ReservationService reservationService;
	@Autowired JwtService jwt;

	private User owner;
	private User other;
	private User admin;

	private User user(String prefix, Role role) {
		User u = new User();
		u.setFullName("Paging " + role);
		u.setEmail(prefix + System.nanoTime() + "@t.test");
		u.setMobileNumber("09171234567");
		u.setPasswordHash("x");
		u.setRole(role);
		u.setStatus(AccountStatus.ACTIVE);
		return users.save(u);
	}

	private String bearer(User u) {
		return "Bearer " + jwt.issue(u);
	}

	@BeforeEach
	void setUp() {
		User organizer = user("p-org", Role.ORGANIZER);
		owner = user("p-owner", Role.MOVIEGOER);
		other = user("p-other", Role.MOVIEGOER);
		admin = user("p-admin", Role.ADMIN);

		Venue v = new Venue();
		v.setOwner(organizer);
		v.setName("Paging Hall " + System.nanoTime());
		v.setAddress("Cebu");
		v.setType(VenueType.CINEMA);
		v.setCapacity(3);
		v = venues.save(v);
		Long[] seatIds = new Long[3];
		for (int k = 0; k < 3; k++) {
			Seat s = new Seat();
			s.setVenue(v);
			s.setRowLabel("A");
			s.setSeatNumber(k + 1);
			seatIds[k] = seats.save(s).getId();
		}
		MarathonEvent e = new MarathonEvent();
		e.setOwner(organizer);
		e.setVenue(v);
		e.setTitle("Paging Marathon " + System.nanoTime());
		e.setStartTime(Instant.now().plus(10, ChronoUnit.DAYS));
		e.setEndTime(Instant.now().plus(10, ChronoUnit.DAYS).plus(4, ChronoUnit.HOURS));
		e.setSeatPrice(new BigDecimal("150.00"));
		e.setReservationType(ReservationType.SEATS);
		e.setStatus(EventStatus.PUBLISHED);
		Long eventId = events.save(e).getId();

		// The owner books three separate reservations; the other moviegoer books none.
		for (Long seatId : seatIds) {
			reservationService.create(owner.getId(), new CreateReservationRequest(eventId, List.of(seatId), null, null));
		}
	}

	@Test
	void myReservationsPaged_returnsOnlyMyRecords_inPages() throws Exception {
		mvc.perform(get("/api/reservations/paged?page=0&size=2").header("Authorization", bearer(owner)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(2))
				.andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.totalPages").value(2))
				.andExpect(jsonPath("$.last").value(false));
		mvc.perform(get("/api/reservations/paged?page=1&size=2").header("Authorization", bearer(owner)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.last").value(true));
		// Another moviegoer never sees the owner's reservations.
		mvc.perform(get("/api/reservations/paged").header("Authorization", bearer(other)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(0));
	}

	@Test
	void pageSizeOutOfRange_returns400WithFieldError() throws Exception {
		mvc.perform(get("/api/reservations/paged?size=500").header("Authorization", bearer(owner)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors.size").exists());
		mvc.perform(get("/api/events/paged?page=-1"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors.page").exists());
	}

	@Test
	void pagedEndpoints_keepTheSameRoleRules() throws Exception {
		mvc.perform(get("/api/events/paged")).andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray());
		mvc.perform(get("/api/reservations/paged")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/admin/payments/paged").header("Authorization", bearer(owner))).andExpect(status().isForbidden());
		mvc.perform(get("/api/organizer/events/paged").header("Authorization", bearer(owner))).andExpect(status().isForbidden());
		mvc.perform(get("/api/admin/audit-logs/paged").header("Authorization", bearer(admin))).andExpect(status().isOk());
		mvc.perform(get("/api/admin/users/paged?role=MOVIEGOER&size=5").header("Authorization", bearer(admin)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.size").value(5))
				.andExpect(jsonPath("$.content[0].role").value("MOVIEGOER"))
				.andExpect(jsonPath("$.content[0].passwordHash").doesNotExist());
	}

	@Test
	void duplicateStaffEmail_returns409_andCreatesNoSecondAccount() throws Exception {
		String email = "staff" + System.nanoTime() + "@t.test";
		String body = "{\"fullName\":\"Door Staff\",\"email\":\"" + email
				+ "\",\"mobileNumber\":\"09171234567\",\"password\":\"Passw0rd!\"}";
		mvc.perform(post("/api/admin/staff").header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.role").value("CHECKIN_STAFF"))
				.andExpect(jsonPath("$.passwordHash").doesNotExist());
		mvc.perform(post("/api/admin/staff").header("Authorization", bearer(admin))
						.contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.fieldErrors.email").exists());
		assertEquals(1, users.findAll().stream().filter(u -> u.getEmail().equals(email)).count());
	}
}
