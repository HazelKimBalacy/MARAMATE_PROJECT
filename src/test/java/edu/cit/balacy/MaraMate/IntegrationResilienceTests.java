package edu.cit.balacy.MaraMate;

import com.sun.net.httpserver.HttpServer;
import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.integration.PayMongoProvider;
import edu.cit.balacy.MaraMate.integration.PaymentProvider;
import edu.cit.balacy.MaraMate.integration.SemaphoreSmsGateway;
import edu.cit.balacy.MaraMate.integration.SmsException;
import edu.cit.balacy.MaraMate.integration.TmdbClient;
import edu.cit.balacy.MaraMate.util.HttpCalls;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Hardening: each external system (PayMongo, TMDB, Semaphore) fails safely when it is down, slow, answers an error,
 * or answers garbage. Uses a local fake server, so no real provider or key is needed.
 */
class IntegrationResilienceTests {

	private HttpServer server;
	private final List<AutoCloseable> closeables = new ArrayList<>();

	@AfterEach
	void stop() throws Exception {
		if (server != null) {
			server.stop(0);
		}
		for (AutoCloseable c : closeables) {
			c.close();
		}
	}

	/** A fake provider that answers every request with the given status and body. */
	private String fakeProvider(int status, String body) throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(status, bytes.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(bytes);
			}
		});
		server.start();
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	/** A provider that accepts the connection and then never answers (a hung server). */
	private String hungProvider() throws IOException {
		ServerSocket socket = new ServerSocket(0);
		closeables.add(socket);
		Thread t = new Thread(() -> {
			try {
				while (!socket.isClosed()) {
					Socket s = socket.accept();
					closeables.add(s); // hold it open, send nothing
				}
			} catch (IOException ignored) {
				// closed by the test
			}
		});
		t.setDaemon(true);
		t.start();
		return "http://127.0.0.1:" + socket.getLocalPort();
	}

	private static PaymentProvider.CheckoutRequest checkout() {
		return new PaymentProvider.CheckoutRequest(1L, "MM-TEST01", new BigDecimal("150.00"), "Test Marathon", "A1",
				"http://localhost/ok", "http://localhost/no");
	}

	@Test
	void slowProvider_isCutOffByTheReadTimeout_andTheUserGets503() throws Exception {
		TmdbClient slow = new TmdbClient("fake-v3-key", hungProvider());
		Instant start = Instant.now();
		ApiException ex = assertThrows(ApiException.class, () -> slow.search("Moana"));
		Duration took = Duration.between(start, Instant.now());
		assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
		assertTrue(took.toSeconds() < 14, "the 10 s read timeout must stop the call, took " + took);
	}

	@Test
	void providerAnswers500_everyIntegrationReportsAFriendlyFailure() throws Exception {
		String url = fakeProvider(500, "{\"errors\":[{\"detail\":\"internal provider error\"}]}");

		ApiException pay = assertThrows(ApiException.class,
				() -> new PayMongoProvider("sk_test_fake", url, "gcash").createCheckout(checkout()));
		assertEquals(HttpStatus.SERVICE_UNAVAILABLE, pay.getStatus());
		assertFalse(pay.getMessage().contains("internal provider error"), "provider details stay in the log");

		ApiException tmdb = assertThrows(ApiException.class, () -> new TmdbClient("fake-v3-key", url).search("Moana"));
		assertEquals(HttpStatus.SERVICE_UNAVAILABLE, tmdb.getStatus());

		SmsException sms = assertThrows(SmsException.class,
				() -> new SemaphoreSmsGateway("fake-key", "MaraMate", url).send("09171234567", "hello"));
		assertTrue(sms.getMessage().contains("HTTP 500"), "SMS log records the reason so the retry job can try again");
	}

	@Test
	void providerAnswersGarbage_isTreatedAsUnavailable_notACrash() throws Exception {
		String url = fakeProvider(200, "<html>not json</html>");
		ApiException pay = assertThrows(ApiException.class,
				() -> new PayMongoProvider("sk_test_fake", url, "gcash").createCheckout(checkout()));
		assertEquals(HttpStatus.SERVICE_UNAVAILABLE, pay.getStatus());
		ApiException tmdb = assertThrows(ApiException.class, () -> new TmdbClient("fake-v3-key", url).search("Moana"));
		assertEquals(HttpStatus.SERVICE_UNAVAILABLE, tmdb.getStatus());
	}

	@Test
	void connectionFailure_isLoggedWithItsCause_butNeverWithTheApiKey() {
		IOException ex = assertThrows(IOException.class,
				() -> HttpCalls.get("http://127.0.0.1:1/3/search/movie?api_key=SECRET-KEY", Map.of()));
		assertTrue(ex.getMessage().startsWith("ConnectException"), ex.getMessage());
		assertTrue(ex.getMessage().contains("127.0.0.1:1/3/search/movie"), ex.getMessage());
		assertFalse(ex.getMessage().contains("SECRET-KEY"), "API keys must never reach the logs");
	}
}
