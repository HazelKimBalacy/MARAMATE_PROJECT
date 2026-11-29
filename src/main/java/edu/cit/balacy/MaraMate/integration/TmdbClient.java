package edu.cit.balacy.MaraMate.integration;

import edu.cit.balacy.MaraMate.dto.EventDtos.TmdbResult;
import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.util.HttpCalls;
import edu.cit.balacy.MaraMate.util.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Read-only client for The Movie Database (FR-016). Disabled until TMDB_API_KEY is set; manual entry still works (FR-019). */
@Service
public class TmdbClient {

	/** Film details used to auto-fill a lineup entry. runtime may be null when TMDB has none. */
	public record TmdbFilm(long id, String title, String overview, String posterUrl, Integer runtimeMinutes, String trailerUrl) {
	}

	private static final Logger log = LoggerFactory.getLogger(TmdbClient.class);
	private static final String IMAGE_BASE = "https://image.tmdb.org/t/p/w500";
	private static final String UNAVAILABLE = "Movie search is unavailable right now.";

	private final String apiKey;
	private final String baseUrl;

	public TmdbClient(@Value("${maramate.tmdb.api-key:}") String apiKey,
					  @Value("${maramate.tmdb.base-url:https://api.themoviedb.org}") String baseUrl) {
		this.apiKey = apiKey == null ? "" : apiKey.trim();
		this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
	}

	public boolean enabled() {
		return !apiKey.isEmpty();
	}

	public List<TmdbResult> search(String query) {
		String q = query == null ? "" : query.trim();
		if (q.isEmpty()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Type a film title to search.");
		}
		Object root = fetch("/3/search/movie", "include_adult=false&language=en-US&page=1&query=" + HttpCalls.urlEncode(q));
		List<TmdbResult> out = new ArrayList<>();
		for (Object item : Json.list(root, "results")) {
			Long id = Json.lng(item, "id");
			String title = Json.str(item, "title");
			if (id == null || title == null) {
				continue;
			}
			String date = Json.str(item, "release_date");
			String year = date != null && date.length() >= 4 ? date.substring(0, 4) : null;
			out.add(new TmdbResult(id, title, year, poster(Json.str(item, "poster_path")), Json.str(item, "overview")));
			if (out.size() == 10) {
				break;
			}
		}
		return out;
	}

	public TmdbFilm details(long tmdbId) {
		Object root = fetch("/3/movie/" + tmdbId, "language=en-US&append_to_response=videos");
		String title = Json.str(root, "title");
		if (title == null) {
			throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE + " Add the film manually instead.");
		}
		Long runtime = Json.lng(root, "runtime");
		Integer minutes = runtime != null && runtime > 0 ? Integer.valueOf(runtime.intValue()) : null;
		return new TmdbFilm(tmdbId, title, Json.str(root, "overview"), poster(Json.str(root, "poster_path")),
				minutes, trailer(root));
	}

	private static String poster(String path) {
		return path == null || path.isBlank() ? null : IMAGE_BASE + path;
	}

	/** Prefers an official YouTube trailer, then any YouTube trailer, then a teaser. */
	private static String trailer(Object root) {
		String best = null;
		int bestScore = -1;
		for (Object video : Json.list(root, "videos", "results")) {
			if (!"YouTube".equals(Json.str(video, "site")) || Json.str(video, "key") == null) {
				continue;
			}
			String type = Json.str(video, "type");
			int score = "Trailer".equals(type) ? 2 : "Teaser".equals(type) ? 1 : 0;
			if (Boolean.TRUE.equals(Json.get(video, "official"))) {
				score += 3;
			}
			if (score > bestScore) {
				bestScore = score;
				best = Json.str(video, "key");
			}
		}
		return best == null ? null : "https://www.youtube.com/watch?v=" + best;
	}

	private Object fetch(String path, String query) {
		if (!enabled()) {
			throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE + " TMDB is not configured on this server.");
		}
		Map<String, String> headers = new LinkedHashMap<>();
		headers.put("Accept", "application/json");
		String url = baseUrl + path + "?" + query;
		if (apiKey.startsWith("eyJ")) {
			headers.put("Authorization", "Bearer " + apiKey); // v4 read-access token
		} else {
			url += "&api_key=" + HttpCalls.urlEncode(apiKey); // v3 API key
		}
		try {
			HttpCalls.Reply reply = HttpCalls.get(url, headers);
			if (reply.status() == 404) {
				throw new ApiException(HttpStatus.NOT_FOUND, "TMDB has no film with that id.");
			}
			if (!reply.ok()) {
				log.warn("TMDB answered HTTP {} for {}", reply.status(), path);
				throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE);
			}
			return Json.parse(reply.body());
		} catch (IOException | IllegalArgumentException e) {
			log.warn("TMDB request failed for {}: {}", path, e.getMessage());
			throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE);
		}
	}
}
