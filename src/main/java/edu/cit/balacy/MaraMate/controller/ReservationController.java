package edu.cit.balacy.MaraMate.controller;

import edu.cit.balacy.MaraMate.dto.ReservationDtos.*;
import edu.cit.balacy.MaraMate.service.PaymentService;
import edu.cit.balacy.MaraMate.service.ReservationService;
import edu.cit.balacy.MaraMate.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** The signed-in moviegoer's own reservations, payments and tickets (FR-031 to FR-048). */
@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

	private final ReservationService reservations;
	private final PaymentService payments;
	private final TicketService tickets;

	public ReservationController(ReservationService reservations, PaymentService payments, TicketService tickets) {
		this.reservations = reservations;
		this.payments = payments;
		this.tickets = tickets;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ReservationView create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateReservationRequest req) {
		return reservations.create(Principals.id(jwt), req);
	}

	@GetMapping
	public List<ReservationView> mine(@AuthenticationPrincipal Jwt jwt) {
		return reservations.mine(Principals.id(jwt));
	}

	@GetMapping("/{id}")
	public ReservationView get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return reservations.get(Principals.id(jwt), id);
	}

	@PostMapping("/{id}/cancel")
	public ReservationView cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return reservations.cancel(Principals.id(jwt), id);
	}

	@PostMapping("/{id}/pay")
	public PayResponse pay(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return payments.startPayment(Principals.id(jwt), id);
	}

	@PostMapping("/{id}/sync-payment")
	public ReservationView sync(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return payments.syncPayment(Principals.id(jwt), id);
	}

	@PostMapping("/{id}/simulate-payment")
	public ReservationView simulate(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return payments.simulatePayment(Principals.id(jwt), id);
	}

	@GetMapping("/{id}/ticket")
	public TicketView ticket(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return tickets.forOwner(Principals.id(jwt), id);
	}
}
