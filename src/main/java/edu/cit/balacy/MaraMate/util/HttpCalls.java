package edu.cit.balacy.MaraMate.util;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/** Tiny wrapper over the JDK HTTP client with timeouts, used by the PayMongo, TMDB and Semaphore clients. */
public final class HttpCalls {

	public record Reply(int status, String body) {
		public boolean ok() {
			return status >= 200 && status < 300;
		}
	}

	private static final HttpClient CLIENT = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(5))
			.build();

	private HttpCalls() {
	}

	public static Reply get(String url, Map<String, String> headers) throws IOException {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).GET();
		headers.forEach(b::header);
		return send(b.build());
	}

	public static Reply postJson(String url, String json, Map<String, String> headers) throws IOException {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
		headers.forEach(b::header);
		return send(b.build());
	}

	public static Reply postForm(String url, Map<String, String> form) throws IOException {
		HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
				.header("Content-Type", "application/x-www-form-urlencoded")
				.POST(HttpRequest.BodyPublishers.ofString(formEncode(form), StandardCharsets.UTF_8))
				.build();
		return send(request);
	}

	public static String formEncode(Map<String, String> form) {
		Map<String, String> ordered = new LinkedHashMap<>(form);
		StringBuilder sb = new StringBuilder();
		ordered.forEach((k, v) -> {
			if (sb.length() > 0) {
				sb.append('&');
			}
			sb.append(urlEncode(k)).append('=').append(urlEncode(v));
		});
		return sb.toString();
	}

	public static String urlEncode(String value) {
		return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
	}

	private static Reply send(HttpRequest request) throws IOException {
		try {
			HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
			return new Reply(response.statusCode(), response.body());
		} catch (IOException e) {
			// Hardening: the JDK's ConnectException/HttpTimeoutException often has a null message, so the provider logs
			// said "failed: null". Name the error and the host/path (never the query, which can hold an API key).
			throw new IOException(describe(e, request), e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException("The request was interrupted.", e);
		}
	}

	/** For server logs only: "HttpTimeoutException: request timed out (GET api.example.com/v1/path)". */
	static String describe(IOException e, HttpRequest request) {
		String detail = e.getMessage() == null || e.getMessage().isBlank() ? "" : ": " + e.getMessage();
		URI uri = request.uri();
		return e.getClass().getSimpleName() + detail + " (" + request.method() + " " + uri.getHost()
				+ (uri.getPort() > 0 ? ":" + uri.getPort() : "") + uri.getRawPath() + ")";
	}
}
