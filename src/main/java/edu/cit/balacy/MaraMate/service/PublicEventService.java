package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.dto.EventDtos.*;
import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.*;

/** What anyone can see without logging in: published marathons and their live seat map (FR-024 to FR-030). */
@Service
@Transactional(readOnly = true)
public class PublicEventService {

	private static final ZoneId MANILA = ZoneId.of("Asia/Manila");

	private final MarathonEventRepository events;
	private final SeatRepository seats;
	private final RoomRepository rooms;
	private final ReservationSeatRepository reservationSeats;
	private final ReservationRepository reservations;
	private final EventViews views;

	public PublicEventService(MarathonEventRepository events, SeatRepository seats, RoomRepository rooms,
							  ReservationSeatRepository reservationSeats, ReservationRepository reservations,
							  EventViews views) {
		this.events = events;
		this.seats = seats;
		this.rooms = rooms;
		this.reservationSeats = reservationSeats;
		this.reservations = reservations;
		this.views = views;
	}

	/** Upcoming published marathons, soonest first. Every filter is optional and they combine (FR-027). */
	public List<EventSummary> list(String q, String theme, String venue, String date) {
		LocalDate day = null;
		if (date != null && !date.isBlank()) {
			try {
				day = LocalDate.parse(date.trim());
			} catch (DateTimeParseException e) {
				throw new ApiException(HttpStatus.BAD_REQUEST, "Use a date like 2026-12-05.");
			}
		}
		final LocalDate wantedDay = day;
		List<EventSummary> out = new ArrayList<>();
		for (MarathonEvent e : events.findByStatusAndStartTimeAfterOrderByStartTimeAsc(EventStatus.PUBLISHED, Instant.now())) {
			if (!contains(e.getTitle(), q) || !contains(e.getTheme(), theme) || !contains(e.getVenue().getName(), venue)) {
				continue;
			}
			if (wantedDay != null && !e.getStartTime().atZone(MANILA).toLocalDate().equals(wantedDay)) {
				continue;
			}
			out.add(views.summary(e));
		}
		return out;
	}

	public EventDetail detail(Long id) {
		return views.detail(published(id));
	}

	/** Seat states: AVAILABLE, HELD (someone is paying), BOOKED, UNAVAILABLE (blocked by the organizer) (FR-029, FR-030). */
	public SeatMapView seatMap(Long id) {
		MarathonEvent e = published(id);

		Map<Long, String> taken = new HashMap<>();
		for (Object[] row : reservationSeats.findActiveSeatStates(e.getId())) {
			taken.put((Long) row[0], stateOf((ReservationStatus) row[1]));
		}
		List<SeatRow> rows = new ArrayList<>();
		if (e.getReservationType() != ReservationType.ROOMS) {
			Map<String, List<SeatCell>> byRow = new LinkedHashMap<>();
			for (Seat s : seats.findByVenueIdOrderByRowLabelAscSeatNumberAsc(e.getVenue().getId())) {
				String state = !s.isAvailable() ? "UNAVAILABLE" : taken.getOrDefault(s.getId(), "AVAILABLE");
				byRow.computeIfAbsent(s.getRowLabel(), k -> new ArrayList<>())
						.add(new SeatCell(s.getId(), s.getLabel(), s.getSeatNumber(), s.getType(), state));
			}
			byRow.forEach((label, cells) -> rows.add(new SeatRow(label, cells)));
		}

		List<RoomCell> roomCells = new ArrayList<>();
		if (e.getReservationType() != ReservationType.SEATS) {
			Map<Long, String> roomStates = new HashMap<>();
			for (Object[] row : reservations.findActiveRooms(e.getId())) {
				roomStates.put((Long) row[0], stateOf((ReservationStatus) row[1]));
			}
			for (Room r : rooms.findByVenueIdAndActiveTrueOrderByIdAsc(e.getVenue().getId())) {
				roomCells.add(new RoomCell(r.getId(), r.getName(), r.getMaxGroupSize(), r.getPrice(),
						roomStates.getOrDefault(r.getId(), "AVAILABLE")));
			}
		}
		return new SeatMapView(e.getId(), e.getSeatPrice(), e.getMaxSeatsPerReservation(), e.getReservationType(), rows, roomCells);
	}

	private MarathonEvent published(Long id) {
		return events.findById(id)
				.filter(e -> e.getStatus() == EventStatus.PUBLISHED)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "That marathon was not found."));
	}

	private static String stateOf(ReservationStatus s) {
		return s == ReservationStatus.CONFIRMED ? "BOOKED" : "HELD";
	}

	private static boolean contains(String value, String needle) {
		if (needle == null || needle.isBlank()) {
			return true;
		}
		return value != null && value.toLowerCase(Locale.ROOT).contains(needle.trim().toLowerCase(Locale.ROOT));
	}
}
