package edu.cit.balacy.MaraMate.controller;

import edu.cit.balacy.MaraMate.dto.VenueDtos.*;
import edu.cit.balacy.MaraMate.service.VenueService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Organizer: venues, seat layout, private rooms (FR-009 to FR-014). */
@RestController
@RequestMapping("/api/organizer/venues")
public class OrganizerVenueController {

	private final VenueService venues;

	public OrganizerVenueController(VenueService venues) {
		this.venues = venues;
	}

	@GetMapping
	public List<VenueView> list(@AuthenticationPrincipal Jwt jwt) {
		return venues.list(Principals.id(jwt));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public VenueDetail create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody VenueRequest req) {
		return venues.create(Principals.id(jwt), req);
	}

	@GetMapping("/{id}")
	public VenueDetail detail(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return venues.detail(Principals.id(jwt), id);
	}

	@PutMapping("/{id}")
	public VenueDetail update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody VenueRequest req) {
		return venues.update(Principals.id(jwt), id, req);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		venues.deactivate(Principals.id(jwt), id);
	}

	@PutMapping("/{id}/layout")
	public VenueDetail layout(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody LayoutRequest req) {
		return venues.layout(Principals.id(jwt), id, req);
	}

	@PutMapping("/{id}/seats/{seatId}")
	public SeatView updateSeat(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable Long seatId,
							   @Valid @RequestBody SeatUpdateRequest req) {
		return venues.updateSeat(Principals.id(jwt), id, seatId, req);
	}

	@PostMapping("/{id}/rooms")
	@ResponseStatus(HttpStatus.CREATED)
	public RoomAdminView addRoom(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @Valid @RequestBody RoomRequest req) {
		return venues.addRoom(Principals.id(jwt), id, req);
	}

	@PutMapping("/{id}/rooms/{roomId}")
	public RoomAdminView updateRoom(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable Long roomId,
									@Valid @RequestBody RoomRequest req) {
		return venues.updateRoom(Principals.id(jwt), id, roomId, req);
	}

	@DeleteMapping("/{id}/rooms/{roomId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteRoom(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @PathVariable Long roomId) {
		venues.deleteRoom(Principals.id(jwt), id, roomId);
	}
}
