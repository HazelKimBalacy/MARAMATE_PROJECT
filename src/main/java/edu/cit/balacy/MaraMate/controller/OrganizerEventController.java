package edu.cit.balacy.MaraMate.controller;

import edu.cit.balacy.MaraMate.dto.DashboardDtos.Dashboard;
import edu.cit.balacy.MaraMate.dto.EventDtos.*;
import edu.cit.balacy.MaraMate.service.DashboardService;
import edu.cit.balacy.MaraMate.service.EventService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** Organizer: marathons, film lineup, publishing, dashboard (FR-015 to FR-023, FR-061 to FR-065). */
@RestController
@RequestMapping("/api/organizer")
public class OrganizerEventController {

	private final EventService events;
	private final DashboardService dashboards;

	public OrganizerEventController(EventService events, DashboardService dashboards) {
		this.events = events;
		this.dashboards = dashboards;
	}

	@GetMapping("/tmdb/search")
	public List<TmdbResult> searchTmdb(@RequestParam String q) {
		return events.searchTmdb(q);
	}

	@GetMapping("/events")
	public List<OrganizerEventSummary> list(@AuthenticationPrincipal Jwt jwt) {
		return events.list(Principals.id(jwt));
	}

	@PostMapping("/events")
	@ResponseStatus(HttpStatus.CREATED)
	public OrganizerEvent create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody EventRequest req) {
		return events.create(Principals.id(jwt), req);
	}

	@GetMapping("/events/{id}")
	public OrganizerEvent get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return events.get(Principals.id(jwt), id);
	}

	@PutMapping("/events/{id}")
	public OrganizerEvent update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody EventRequest req) {
		return events.update(Principals.id(jwt), id, req);
	}

	@PostMapping("/events/{id}/films")
	@ResponseStatus(HttpStatus.CREATED)
	public OrganizerEvent addFilm(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody FilmRequest req) {
		return events.addFilm(Principals.id(jwt), id, req);
	}

	@PutMapping("/events/{id}/films/order")
	public OrganizerEvent reorder(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody ReorderRequest req) {
		return events.reorder(Principals.id(jwt), id, req);
	}

	@PutMapping("/events/{id}/films/{filmId}")
	public OrganizerEvent updateFilm(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable Long filmId,
									 @Valid @RequestBody FilmRequest req) {
		return events.updateFilm(Principals.id(jwt), id, filmId, req);
	}

	@DeleteMapping("/events/{id}/films/{filmId}")
	public OrganizerEvent deleteFilm(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable Long filmId) {
		return events.deleteFilm(Principals.id(jwt), id, filmId);
	}

	@PostMapping("/events/{id}/publish")
	public OrganizerEvent publish(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return events.publish(Principals.id(jwt), id);
	}

	@PostMapping("/events/{id}/unpublish")
	public OrganizerEvent unpublish(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return events.unpublish(Principals.id(jwt), id);
	}

	@PostMapping("/events/{id}/cancel")
	public OrganizerEvent cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return events.cancel(Principals.id(jwt), id);
	}

	@GetMapping("/events/{id}/dashboard")
	public Dashboard dashboard(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
							   @RequestParam(required = false) String status,
							   @RequestParam(required = false) String q) {
		return dashboards.dashboard(Principals.id(jwt), id, status, q);
	}

	@GetMapping("/events/{id}/export")
	public ResponseEntity<byte[]> export(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		String csv = dashboards.exportCsv(Principals.id(jwt), id);
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"maramate-event-" + id + "-reservations.csv\"")
				.contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
				.body(csv.getBytes(StandardCharsets.UTF_8));
	}
}
