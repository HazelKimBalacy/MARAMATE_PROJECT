package edu.cit.balacy.MaraMate.controller;

import edu.cit.balacy.MaraMate.dto.CheckInDtos.*;
import edu.cit.balacy.MaraMate.service.CheckInService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Door staff: pick an event, scan tickets, watch the count (FR-049 to FR-052). */
@RestController
@RequestMapping("/api/checkin")
public class CheckInController {

	private final CheckInService checkIn;

	public CheckInController(CheckInService checkIn) {
		this.checkIn = checkIn;
	}

	@GetMapping("/events")
	public List<CheckInEvent> events(@AuthenticationPrincipal Jwt jwt) {
		return checkIn.events(Principals.id(jwt), Principals.role(jwt));
	}

	@PostMapping("/scan")
	public ScanResponse scan(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ScanRequest req) {
		return checkIn.scan(Principals.id(jwt), Principals.role(jwt), req);
	}

	@GetMapping("/events/{id}/stats")
	public Stats stats(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return checkIn.stats(Principals.id(jwt), Principals.role(jwt), id);
	}
}
