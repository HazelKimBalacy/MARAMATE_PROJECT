package edu.cit.balacy.MaraMate.util;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UtilTests {

	@Test
	void validPaymongoSignatureAccepted() {
		String body = "{\"data\":{}}";
		String t = "1700000000";
		String sig = Signatures.hmacSha256Hex("secret", t + "." + body);
		assertTrue(Signatures.validPaymongoSignature("t=" + t + ",te=" + sig + ",li=", body, "secret"));
	}

	@Test
	void wrongOrMissingSignatureRejected() {
		assertFalse(Signatures.validPaymongoSignature("t=1,te=deadbeef,li=", "{}", "secret"));
		assertFalse(Signatures.validPaymongoSignature(null, "{}", "secret"));
		assertFalse(Signatures.validPaymongoSignature("t=1,te=abc", "{}", ""));
	}

	@Test
	void csvEscapesCommasQuotesAndFormulas() {
		assertEquals("\"a,b\"", Csv.cell("a,b"));
		assertEquals("\"say \"\"hi\"\"\"", Csv.cell("say \"hi\""));
		assertTrue(Csv.cell("=SUM(A1)").startsWith("'") || Csv.cell("=SUM(A1)").startsWith("\"'"));
	}

	@Test
	void jsonRoundTrip() {
		Object parsed = Json.parse("{\"a\":[1,2,{\"b\":\"x\"}],\"n\":null}");
		assertNotNull(parsed);
		assertEquals("x", Json.str(parsed, "a", 2, "b"));
		assertNull(Json.get(parsed, "n"));
	}

	@Test
	void scheduleChainsFilmsWithBreaks() {
		Instant start = Instant.parse("2026-12-12T10:00:00Z");
		record S(int runtimeMinutes, int breakMinutes) implements Schedule.Slot {
			public void setTimes(Instant s, Instant e) { }
		}
		Schedule.Result r = Schedule.compute(start, List.of(new S(120, 15), new S(100, 0)));
		assertEquals(235, r.totalMinutes());
		assertEquals(start.plusSeconds(235 * 60L), r.endTime());
	}
}
