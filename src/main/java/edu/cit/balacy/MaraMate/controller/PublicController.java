package edu.cit.balacy.MaraMate.controller;

import edu.cit.balacy.MaraMate.dto.EventDtos.*;
import edu.cit.balacy.MaraMate.integration.TmdbClient;
import edu.cit.balacy.MaraMate.service.PaymentService;
import edu.cit.balacy.MaraMate.service.PublicEventService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** No login needed: configuration, the marathon list, one marathon, its seat map (FR-024 to FR-030). */
@RestController
@RequestMapping("/api")
public class PublicController {

	private final PublicEventService events;
	private final PaymentService payments;
	private final TmdbClient tmdb;

	public PublicController(PublicEventService events, PaymentService payments, TmdbClient tmdb) {
		this.events = events;
		this.payments = payments;
		this.tmdb = tmdb;
	}

	@GetMapping("/config")
	public ConfigView config() {
		return new ConfigView(payments.providerName(), tmdb.enabled());
	}

	@GetMapping("/events")
	public List<EventSummary> list(@RequestParam(required = false) String q,
								   @RequestParam(required = false) String theme,
								   @RequestParam(required = false) String venue,
								   @RequestParam(required = false) String date) {
		return events.list(q, theme, venue, date);
	}

	@GetMapping("/events/{id}")
	public EventDetail detail(@PathVariable Long id) {
		return events.detail(id);
	}

	@GetMapping("/events/{id}/seatmap")
	public SeatMapView seatMap(@PathVariable Long id) {
		return events.seatMap(id);
	}
}
