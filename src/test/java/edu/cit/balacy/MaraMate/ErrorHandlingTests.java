package edu.cit.balacy.MaraMate;

import edu.cit.balacy.MaraMate.model.AccountStatus;
import edu.cit.balacy.MaraMate.model.Role;
import edu.cit.balacy.MaraMate.model.User;
import edu.cit.balacy.MaraMate.repository.UserRepository;
import edu.cit.balacy.MaraMate.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Hardening: every failure comes back as { "message": ... } with the right status and no internal details. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ErrorHandlingTests.FailingController.class)
class ErrorHandlingTests {

	/** Test-only endpoints that fail the way real bugs and database conflicts would. */
	@RestController
	static class FailingController {
		@GetMapping("/api/test-only/constraint")
		String constraint() {
			throw new DataIntegrityViolationException("duplicate key value violates unique constraint \"uk_users_email\"");
		}

		@GetMapping("/api/test-only/bug")
		String bug() {
			throw new IllegalStateException("SECRET-INTERNAL-DETAIL at edu.cit.balacy.MaraMate.Internal");
		}
	}

	@Autowired MockMvc mvc;
	@Autowired UserRepository users;
	@Autowired JwtService jwt;

	private String token;

	@BeforeEach
	void setUp() {
		User u = new User();
		u.setFullName("Error Tester");
		u.setEmail("errors" + System.nanoTime() + "@t.test");
		u.setMobileNumber("09171234567");
		u.setPasswordHash("x");
		u.setRole(Role.MOVIEGOER);
		u.setStatus(AccountStatus.ACTIVE);
		token = "Bearer " + jwt.issue(users.save(u));
	}

	@Test
	void unexpectedBug_returns500WithGenericMessage_andNoStackTraceOrInternals() throws Exception {
		mvc.perform(get("/api/test-only/bug").header("Authorization", token))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.message").value("Something went wrong on our side. Please try again in a moment."))
				.andExpect(jsonPath("$.trace").doesNotExist())
				.andExpect(content().string(not(containsString("SECRET-INTERNAL-DETAIL"))))
				.andExpect(content().string(not(containsString("Exception"))))
				.andExpect(content().string(not(containsString("edu.cit"))));
	}

	@Test
	void databaseConstraintViolation_returns409WithoutSql() throws Exception {
		mvc.perform(get("/api/test-only/constraint").header("Authorization", token))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").exists())
				.andExpect(content().string(not(containsString("uk_users_email"))))
				.andExpect(content().string(not(containsString("duplicate key"))));
	}

	@Test
	void unknownApiPath_returns404Json() throws Exception {
		mvc.perform(get("/api/this-does-not-exist").header("Authorization", token))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("That page or resource does not exist."));
	}

	@Test
	void missingRecord_returns404Json() throws Exception {
		mvc.perform(get("/api/events/987654321"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").exists());
	}

	@Test
	void wrongHttpMethod_returns405Json() throws Exception {
		mvc.perform(delete("/api/auth/me").header("Authorization", token))
				.andExpect(status().isMethodNotAllowed())
				.andExpect(jsonPath("$.message").exists());
	}

	@Test
	void nonJsonBody_returns415Json() throws Exception {
		mvc.perform(post("/api/auth/login").contentType(MediaType.TEXT_PLAIN).content("email=a&password=b"))
				.andExpect(status().isUnsupportedMediaType())
				.andExpect(jsonPath("$.message").value("Send the request as JSON."));
	}

	@Test
	void textWhereNumberExpected_returns400Json() throws Exception {
		mvc.perform(get("/api/events/not-a-number"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").exists());
	}
}
