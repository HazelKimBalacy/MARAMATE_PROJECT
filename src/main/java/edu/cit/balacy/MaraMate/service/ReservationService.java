package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.dto.ReservationDtos.CreateReservationRequest;
import edu.cit.balacy.MaraMate.dto.ReservationDtos.EventRef;
import edu.cit.balacy.MaraMate.dto.ReservationDtos.ReservationView;
import edu.cit.balacy.MaraMate.dto.ReservationDtos.RoomRef;
import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Seat and private-room reservations (FR-031 to FR-037).
 *
 * <p>Double-booking is stopped by the database, not by this code: every held seat has a row whose UNIQUE
 * "activeKey" is eventId:seatId (rooms: Reservation.activeRoomKey). When two moviegoers submit the same seat at the
 * same instant, both inserts reach the database and exactly one is accepted; the other fails with a constraint
 * violation that is turned into a friendly 409 here (FR-032, NFR-006).
 */
@Service
public class ReservationService {

	private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // no 0/O/1/I
	private static final SecureRandom RANDOM = new SecureRandom();

	private final UserRepository users;
	private final MarathonEventRepository events;
	private final SeatRepository seats;
	private final RoomRepository rooms;
	private final ReservationRepository reservations;
	private final ReservationSeatRepository reservationSeats;
	private final PaymentRepository payments;
	private final ReservationLifecycle lifecycle;
	private final TicketService ticketService;
	private final TransactionTemplate tx;
	private final int holdMinutes;

	public ReservationService(UserRepository users, MarathonEventRepository events, SeatRepository seats,
							  RoomRepository rooms, ReservationRepository reservations,
							  ReservationSeatRepository reservationSeats, PaymentRepository payments,
							  ReservationLifecycle lifecycle, TicketService ticketService,
							  PlatformTransactionManager txManager,
							  @Value("${maramate.reservation.hold-minutes:30}") int holdMinutes) {
		this.users = users;
		this.events = events;
		this.seats = seats;
		this.rooms = rooms;
		this.reservations = reservations;
		this.reservationSeats = reservationSeats;
		this.payments = payments;
		this.lifecycle = lifecycle;
		this.ticketService = ticketService;
		this.tx = new TransactionTemplate(txManager);
		this.holdMinutes = holdMinutes;
	}

	// ---------- create ----------

	/** Not @Transactional on purpose: the constraint violation must be caught after the transaction has rolled back. */
	public ReservationView create(Long userId, CreateReservationRequest req) {
		try {
			return tx.execute(status -> createInTransaction(userId, req));
		} catch (DataIntegrityViolationException e) {
			throw taken(req);
		}
	}

	private ReservationView createInTransaction(Long userId, CreateReservationRequest req) {
		MarathonEvent event = events.findById(req.eventId())
				.filter(e -> e.getStatus() == EventStatus.PUBLISHED)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "That marathon was not found."));
		if (!event.getStartTime().isAfter(Instant.now())) {
			throw new ApiException(HttpStatus.CONFLICT, "This marathon has already started, so it can no longer be reserved.");
		}
		User user = users.getReferenceById(userId);

		boolean wantsSeats = req.seatIds() != null && !req.seatIds().isEmpty();
		boolean wantsRoom = req.roomId() != null;
		if (wantsSeats == wantsRoom) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Choose seats or one private room, not both.");
		}

		Reservation r = new Reservation();
		r.setReference(newReference());
		r.setUser(user);
		r.setEvent(event);
		r.setStatus(ReservationStatus.PENDING_PAYMENT);
		r.setExpiresAt(Instant.now().plus(Duration.ofMinutes(holdMinutes)));

		List<ReservationSeat> held = new ArrayList<>();
		if (wantsSeats) {
			if (event.getReservationType() == ReservationType.ROOMS) {
				throw new ApiException(HttpStatus.BAD_REQUEST, "This marathon only takes private room reservations.");
			}
			Set<Long> ids = new LinkedHashSet<>(req.seatIds());
			if (ids.size() != req.seatIds().size()) {
				throw new ApiException(HttpStatus.BAD_REQUEST, "The same seat was chosen twice.");
			}
			if (ids.size() > event.getMaxSeatsPerReservation()) {
				throw new ApiException(HttpStatus.BAD_REQUEST,
						"You can reserve up to " + event.getMaxSeatsPerReservation() + " seats at a time.");
			}
			List<Seat> chosen = seats.findByIdIn(ids);
			if (chosen.size() != ids.size()) {
				throw new ApiException(HttpStatus.BAD_REQUEST, "One of the chosen seats does not exist.");
			}
			for (Seat s : chosen) {
				if (!s.getVenue().getId().equals(event.getVenue().getId())) {
					throw new ApiException(HttpStatus.BAD_REQUEST, "One of the chosen seats is not in this venue.");
				}
				if (!s.isAvailable()) {
					throw new ApiException(HttpStatus.CONFLICT, "Seat " + s.getLabel() + " is not available for reservation.");
				}
			}
			List<Long> already = reservationSeats.findActiveSeatIds(event.getId(), ids);
			if (!already.isEmpty()) {
				throw new ApiException(HttpStatus.CONFLICT, takenMessage(labelsOf(chosen, already)));
			}
			r.setGroupSize(chosen.size());
			r.setAmount(event.getSeatPrice().multiply(BigDecimal.valueOf(chosen.size())));
			reservations.save(r);
			for (Seat s : chosen) {
				ReservationSeat rs = new ReservationSeat();
				rs.setReservation(r);
				rs.setSeat(s);
				rs.setEvent(event);
				rs.setActiveKey(ReservationSeat.keyFor(event.getId(), s.getId()));
				held.add(rs);
			}
			// Flush now so a unique-key clash surfaces inside this method, before anything else is written.
			reservationSeats.saveAllAndFlush(held);
		} else {
			if (event.getReservationType() == ReservationType.SEATS) {
				throw new ApiException(HttpStatus.BAD_REQUEST, "This marathon only takes seat reservations.");
			}
			Room room = rooms.findById(req.roomId())
					.orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "That private room does not exist."));
			if (!room.isActive() || !room.getVenue().getId().equals(event.getVenue().getId())) {
				throw new ApiException(HttpStatus.BAD_REQUEST, "That private room is not available at this venue.");
			}
			if (req.groupSize() == null) {
				throw new ApiException(HttpStatus.BAD_REQUEST, "Enter your group size, like 6.", "groupSize");
			}
			if (req.groupSize() > room.getMaxGroupSize()) {
				throw new ApiException(HttpStatus.BAD_REQUEST,
						room.getName() + " fits up to " + room.getMaxGroupSize() + " guests.", "groupSize");
			}
			boolean taken = reservations.findActiveRooms(event.getId()).stream()
					.anyMatch(row -> room.getId().equals(row[0]));
			if (taken) {
				throw new ApiException(HttpStatus.CONFLICT, room.getName() + " was just reserved by someone else. Please choose another room.");
			}
			r.setRoom(room);
			r.setActiveRoomKey(event.getId() + ":" + room.getId());
			r.setGroupSize(req.groupSize());
			r.setAmount(room.getPrice());
			reservations.saveAndFlush(r);
		}
		return view(r);
	}

	private ApiException taken(CreateReservationRequest req) {
		// The transaction rolled back, so read fresh state to name what was lost.
		if (req.seatIds() != null && !req.seatIds().isEmpty()) {
			List<Seat> chosen = seats.findByIdIn(req.seatIds());
			List<Long> now = reservationSeats.findActiveSeatIds(req.eventId(), req.seatIds());
			return new ApiException(HttpStatus.CONFLICT, takenMessage(labelsOf(chosen, now)));
		}
		return new ApiException(HttpStatus.CONFLICT, "That private room was just reserved by someone else. Please choose another room.");
	}

	private static List<String> labelsOf(List<Seat> chosen, List<Long> ids) {
		Set<Long> wanted = new HashSet<>(ids);
		return chosen.stream()
				.filter(s -> wanted.contains(s.getId()))
				.sorted(Comparator.comparing(Seat::getRowLabel).thenComparingInt(Seat::getSeatNumber))
				.map(Seat::getLabel)
				.toList();
	}

	private static String takenMessage(List<String> labels) {
		if (labels.isEmpty()) {
			return "One of those seats was just reserved by someone else. Please pick different seats.";
		}
		String list = String.join(", ", labels);
		return (labels.size() == 1 ? "Seat " : "Seats ") + list + (labels.size() == 1 ? " was" : " were")
				+ " just reserved by someone else. Please pick different seats.";
	}

	private String newReference() {
		for (int attempt = 0; attempt < 10; attempt++) {
			StringBuilder sb = new StringBuilder("MM-");
			for (int i = 0; i < 6; i++) {
				sb.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
			}
			if (!reservations.existsByReference(sb.toString())) {
				return sb.toString();
			}
		}
		throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Could not create a reservation code. Please try again.");
	}

	// ---------- read / cancel ----------

	@Transactional(readOnly = true)
	public List<ReservationView> mine(Long userId) {
		return reservations.findByUserIdOrderByCreatedAtDesc(userId).stream().map(this::view).toList();
	}

	@Transactional(readOnly = true)
	public ReservationView get(Long userId, Long id) {
		return view(owned(userId, id));
	}

	/** Cancelling is allowed only while payment is pending; it frees the seats at once (FR-036). */
	@Transactional
	public ReservationView cancel(Long userId, Long id) {
		owned(userId, id); // 404 when it is not theirs
		Reservation r = reservations.findByIdForUpdate(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Reservation not found."));
		if (r.getStatus() != ReservationStatus.PENDING_PAYMENT) {
			throw new ApiException(HttpStatus.CONFLICT, "Only a reservation that is waiting for payment can be cancelled.");
		}
		lifecycle.release(r, ReservationStatus.CANCELLED);
		return view(r);
	}

	Reservation owned(Long userId, Long id) {
		return reservations.findById(id)
				.filter(r -> r.getUser().getId().equals(userId))
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Reservation not found."));
	}

	/** Builds the API view. Call inside a transaction or on freshly loaded entities. */
	public ReservationView view(Reservation r) {
		MarathonEvent e = r.getEvent();
		int seconds = 0;
		if (r.getStatus() == ReservationStatus.PENDING_PAYMENT && r.getExpiresAt() != null) {
			seconds = (int) Math.max(0, Duration.between(Instant.now(), r.getExpiresAt()).toSeconds());
		}
		PaymentStatus paymentStatus = payments.findFirstByReservationIdOrderByCreatedAtDesc(r.getId())
				.map(Payment::getStatus).orElse(null);
		return new ReservationView(r.getId(), r.getReference(), r.getStatus(),
				new EventRef(e.getId(), e.getTitle(), e.getStartTime(), e.getVenue().getName()),
				ticketService.seatLabels(r),
				r.getRoom() == null ? null : new RoomRef(r.getRoom().getId(), r.getRoom().getName()),
				r.getGroupSize(), r.getAmount(), r.getExpiresAt(), seconds, r.getCreatedAt(), paymentStatus);
	}
}
