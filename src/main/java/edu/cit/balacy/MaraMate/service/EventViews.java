package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.dto.EventDtos.*;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.*;
import org.springframework.stereotype.Component;

import java.util.List;

/** Builds the event shapes shared by the public pages and the organizer editor, including live availability. */
@Component
public class EventViews {

	private final FilmRepository films;
	private final SeatRepository seats;
	private final RoomRepository rooms;
	private final ReservationSeatRepository reservationSeats;
	private final ReservationRepository reservations;
	private final PaymentRepository payments;

	public EventViews(FilmRepository films, SeatRepository seats, RoomRepository rooms,
					  ReservationSeatRepository reservationSeats, ReservationRepository reservations,
					  PaymentRepository payments) {
		this.films = films;
		this.seats = seats;
		this.rooms = rooms;
		this.reservationSeats = reservationSeats;
		this.reservations = reservations;
		this.payments = payments;
	}

	public int seatsRemaining(MarathonEvent e) {
		if (e.getReservationType() == ReservationType.ROOMS) {
			return 0;
		}
		long total = seats.countByVenueIdAndAvailableTrue(e.getVenue().getId());
		long held = reservationSeats.countByEventIdAndActiveKeyIsNotNull(e.getId());
		return (int) Math.max(0, total - held);
	}

	public int roomsRemaining(MarathonEvent e) {
		if (e.getReservationType() == ReservationType.SEATS) {
			return 0;
		}
		long total = rooms.countByVenueIdAndActiveTrue(e.getVenue().getId());
		long held = reservations.countActiveRooms(e.getId());
		return (int) Math.max(0, total - held);
	}

	public List<FilmView> filmViews(Long eventId) {
		return films.findByEventIdOrderByPlayOrderAsc(eventId).stream()
				.map(f -> new FilmView(f.getId(), f.getPlayOrder(), f.getTitle(), f.getSynopsis(), f.getPosterUrl(),
						f.getRuntimeMinutes(), f.getTrailerUrl(), f.getStartTime(), f.getEndTime(), f.getBreakMinutes()))
				.toList();
	}

	public List<RoomView> roomViews(MarathonEvent e) {
		if (e.getReservationType() == ReservationType.SEATS) {
			return List.of();
		}
		return rooms.findByVenueIdAndActiveTrueOrderByIdAsc(e.getVenue().getId()).stream()
				.map(r -> new RoomView(r.getId(), r.getName(), r.getMaxGroupSize(), r.getPrice()))
				.toList();
	}

	private String poster(Long eventId) {
		return films.findFirstByEventIdAndPosterUrlIsNotNullOrderByPlayOrderAsc(eventId).map(Film::getPosterUrl).orElse(null);
	}

	public EventSummary summary(MarathonEvent e) {
		return new EventSummary(e.getId(), e.getTitle(), e.getTheme(), poster(e.getId()), e.getStartTime(), e.getEndTime(),
				e.getVenue().getName(), e.getVenue().getAddress(), e.getSeatPrice(), e.getReservationType(),
				seatsRemaining(e), roomsRemaining(e), (int) films.countByEventId(e.getId()), e.getTotalRunningMinutes());
	}

	public EventDetail detail(MarathonEvent e) {
		List<FilmView> filmList = filmViews(e.getId());
		String poster = filmList.stream().map(FilmView::posterUrl).filter(u -> u != null).findFirst().orElse(null);
		return new EventDetail(e.getId(), e.getTitle(), e.getTheme(), poster, e.getStartTime(), e.getEndTime(),
				e.getVenue().getName(), e.getVenue().getAddress(), e.getSeatPrice(), e.getReservationType(),
				seatsRemaining(e), roomsRemaining(e), filmList.size(), e.getTotalRunningMinutes(),
				e.getDescription(), e.getStatus(), e.getMaxSeatsPerReservation(), filmList, roomViews(e));
	}

	public OrganizerEvent organizer(MarathonEvent e) {
		EventDetail d = detail(e);
		return new OrganizerEvent(d.id(), d.title(), d.theme(), d.posterUrl(), d.startTime(), d.endTime(),
				d.venueName(), d.venueAddress(), d.seatPrice(), d.reservationType(), d.seatsRemaining(),
				d.roomsRemaining(), d.filmCount(), d.totalRunningMinutes(), d.description(), d.status(),
				d.maxSeatsPerReservation(), d.films(), d.rooms(), e.getVenue().getId(),
				payments.countByReservationEventIdAndNeedsReviewTrue(e.getId()));
	}

	public OrganizerEventSummary organizerSummary(MarathonEvent e) {
		return new OrganizerEventSummary(e.getId(), e.getTitle(), e.getStatus(), e.getStartTime(), e.getVenue().getName(),
				e.getReservationType(), e.getSeatPrice(), (int) films.countByEventId(e.getId()), e.getTotalRunningMinutes());
	}
}
