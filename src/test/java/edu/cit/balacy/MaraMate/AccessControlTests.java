package edu.cit.balacy.MaraMate;

import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.UserRepository;
import edu.cit.balacy.MaraMate.security.JwtService;
import edu.cit.balacy.MaraMate.util.Signatures;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Who may call what (SRS Appendix B), over real HTTP-style requests with real tokens. */
@SpringBootTest
@AutoConfigureMockMvc
class AccessControlTests {

	@Autowired MockMvc mvc;
	@Autowired UserRepository users;
	@Autowired JwtService jwt;

	private String token(Role role, AccountStatus status) {
		User u = new User();
		u.setFullName("Tester");
		u.setEmail(role + "-" + status + "-" + System.nanoTime() + "@t.test");
		u.setMobileNumber("09171234567");
		u.setPasswordHash("x");
		u.setRole(role);
		u.setStatus(status);
		return "Bearer " + jwt.issue(users.save(u));
	}

	@Test
	void publicBrowsingNeedsNoLogin() throws Exception {
		mvc.perform(get("/api/events")).andExpect(status().isOk());
		mvc.perform(get("/api/config")).andExpect(status().isOk());
	}

	@Test
	void protectedRoutesRejectAnonymousWith401() throws Exception {
		mvc.perform(get("/api/reservations")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/organizer/venues")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/checkin/scan")).andExpect(status().isUnauthorized());
	}

	@Test
	void rolesAreSeparated() throws Exception {
		String goer = token(Role.MOVIEGOER, AccountStatus.ACTIVE);
		String org = token(Role.ORGANIZER, AccountStatus.ACTIVE);
		String staff = token(Role.CHECKIN_STAFF, AccountStatus.ACTIVE);
		String admin = token(Role.ADMIN, AccountStatus.ACTIVE);

		mvc.perform(get("/api/organizer/venues").header("Authorization", goer)).andExpect(status().isForbidden());
		mvc.perform(get("/api/admin/users").header("Authorization", org)).andExpect(status().isForbidden());
		mvc.perform(get("/api/reservations").header("Authorization", org)).andExpect(status().isForbidden());
		mvc.perform(get("/api/checkin/events").header("Authorization", goer)).andExpect(status().isForbidden());

		mvc.perform(get("/api/reservations").header("Authorization", goer)).andExpect(status().isOk());
		mvc.perform(get("/api/organizer/venues").header("Authorization", org)).andExpect(status().isOk());
		mvc.perform(get("/api/checkin/events").header("Authorization", staff)).andExpect(status().isOk());
		mvc.perform(get("/api/admin/users").header("Authorization", admin)).andExpect(status().isOk());
	}

	@Test
	void suspendedAccountTokenStopsWorking() throws Exception {
		String suspended = token(Role.MOVIEGOER, AccountStatus.SUSPENDED);
		mvc.perform(get("/api/reservations").header("Authorization", suspended)).andExpect(status().isUnauthorized());
	}

	@Test
	void invalidBodyReturns400WithFieldErrors() throws Exception {
		String goer = token(Role.MOVIEGOER, AccountStatus.ACTIVE);
		mvc.perform(post("/api/reservations").header("Authorization", goer)
				.contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
		mvc.perform(post("/api/reservations").header("Authorization", goer)
				.contentType(MediaType.APPLICATION_JSON).content("not json")).andExpect(status().isBadRequest());
	}

	@Test
	void webhookWithBadSignatureIsRejectedAndGoodOneAccepted() throws Exception {
		String body = "{\"data\":{\"attributes\":{\"type\":\"other.event\",\"data\":{}}}}";
		mvc.perform(post("/api/webhooks/paymongo").contentType(MediaType.APPLICATION_JSON).content(body)
				.header("Paymongo-Signature", "t=1,te=bad,li=")).andExpect(status().is4xxClientError());
		String t = "1700000000";
		String sig = Signatures.hmacSha256Hex("whsec_test_secret", t + "." + body);
		mvc.perform(post("/api/webhooks/paymongo").contentType(MediaType.APPLICATION_JSON).content(body)
				.header("Paymongo-Signature", "t=" + t + ",te=" + sig + ",li=")).andExpect(status().isOk());
	}
}
