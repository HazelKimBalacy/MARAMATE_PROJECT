package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.dto.EventDtos.*;
import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.integration.TmdbClient;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.*;
import edu.cit.balacy.MaraMate.util.Schedule;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * An organizer's marathons: create, edit, film lineup, publish, unpublish, cancel (FR-015 to FR-023).
 * Every method is limited to the caller's own events. Writes lock the event row so two edits never interleave.
 */
@Service
@Transactional
public class EventService {

	private static final int MAX_FILMS = 20;
	private static final List<ReservationStatus> LIVE = List.of(ReservationStatus.PENDING_PAYMENT, ReservationStatus.CONFIRMED);

	private final MarathonEventRepository events;
	private final VenueRepository venues;
	private final FilmRepository films;
	private final SeatRepository seats;
	private final RoomRepository rooms;
	private final ReservationRepository reservations;
	private final PaymentRepository payments;
	private final UserRepository users;
	private final EventViews views;
	private final TmdbClient tmdb;
	private final ReservationLifecycle lifecycle;
	private final SmsService sms;
	private final AuditService audit;

	public EventService(MarathonEventRepository events, VenueRepository venues, FilmRepository films,
						SeatRepository seats, RoomRepository rooms, ReservationRepository reservations,
						PaymentRepository payments, UserRepository users, EventViews views, TmdbClient tmdb,
						ReservationLifecycle lifecycle, SmsService sms, AuditService audit) {
		this.events = events;
		this.venues = venues;
		this.films = films;
		this.seats = seats;
		this.rooms = rooms;
		this.reservations = reservations;
		this.payments = payments;
		this.users = users;
		this.views = views;
		this.tmdb = tmdb;
		this.lifecycle = lifecycle;
		this.sms = sms;
		this.audit = audit;
	}

	// ---------- read ----------

	@Transactional(readOnly = true)
	public List<OrganizerEventSummary> list(Long ownerId) {
		return events.findByOwnerIdOrderByStartTimeDesc(ownerId).stream().map(views::organizerSummary).toList();
	}

	@Transactional(readOnly = true)
	public OrganizerEvent get(Long ownerId, Long id) {
		MarathonEvent e = events.findByIdAndOwnerId(id, ownerId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Marathon not found."));
		return views.organizer(e);
	}

	@Transactional(readOnly = true)
	public List<TmdbResult> searchTmdb(String q) {
		return tmdb.search(q);
	}

	// ---------- create / edit ----------

	public OrganizerEvent create(Long ownerId, EventRequest req) {
		Venue venue = usableVenue(ownerId, req.venueId());
		requireFuture(req.startTime());
		MarathonEvent e = new MarathonEvent();
		e.setOwner(users.getReferenceById(ownerId));
		e.setVenue(venue);
		apply(e, req);
		e.setEndTime(req.startTime());
		e.setStatus(EventStatus.DRAFT);
		events.save(e);
		audit.record(ownerId, "CREATE", "Event", e.getId(), e.getTitle());
		return views.organizer(e);
	}

	public OrganizerEvent update(Long ownerId, Long id, EventRequest req) {
		MarathonEvent e = lockedOwned(ownerId, id);
		requireEditable(e);

		boolean venueChanged = !e.getVenue().getId().equals(req.venueId());
		boolean typeChanged = e.getReservationType() != req.reservationType();
		if ((venueChanged || typeChanged) && reservations.countByEventIdAndStatusIn(e.getId(), LIVE) > 0) {
			throw new ApiException(HttpStatus.CONFLICT,
					"This marathon already has reservations, so its venue and reservation type can no longer change.");
		}
		if (venueChanged) {
			e.setVenue(usableVenue(ownerId, req.venueId()));
		}
		boolean startChanged = !e.getStartTime().equals(req.startTime());
		if (startChanged) {
			requireFuture(req.startTime());
		}
		apply(e, req);
		events.save(e);
		if (startChanged) {
			recompute(e);
			if (e.getStatus() == EventStatus.PUBLISHED) {
				for (Reservation r : reservations.findByEventIdAndStatusIn(e.getId(), List.of(ReservationStatus.CONFIRMED))) {
					sms.queueEventChanged(r); // FR-058
				}
			}
		}
		audit.record(ownerId, "UPDATE", "Event", e.getId(), e.getTitle());
		return views.organizer(e);
	}

	// ---------- lineup ----------

	public OrganizerEvent addFilm(Long ownerId, Long eventId, FilmRequest req) {
		MarathonEvent e = lockedOwned(ownerId, eventId);
		requireEditable(e);
		long count = films.countByEventId(e.getId());
		if (count >= MAX_FILMS) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "A marathon can have at most " + MAX_FILMS + " films.");
		}
		Film f = new Film();
		f.setEvent(e);
		f.setPlayOrder((int) count + 1);
		f.setBreakMinutes(req.breakMinutes() == null ? 0 : req.breakMinutes());
		f.setStartTime(e.getStartTime());
		f.setEndTime(e.getStartTime());

		if (req.tmdbId() != null) {
			TmdbClient.TmdbFilm t = tmdb.details(req.tmdbId());
			if (t.runtimeMinutes() == null) {
				throw new ApiException(HttpStatus.BAD_REQUEST,
						"TMDB has no running time for \"" + t.title() + "\". Add it manually with the runtime.");
			}
			f.setTmdbId(t.id());
			f.setTitle(clip(t.title(), 200));
			f.setSynopsis(clip(t.overview(), 4000));
			f.setPosterUrl(clip(t.posterUrl(), 500));
			f.setRuntimeMinutes(t.runtimeMinutes());
			f.setTrailerUrl(clip(t.trailerUrl(), 500));
		} else {
			if (req.title() == null || req.title().isBlank()) {
				throw new ApiException(HttpStatus.BAD_REQUEST, "Enter the film title.", "title");
			}
			if (req.runtimeMinutes() == null) {
				throw new ApiException(HttpStatus.BAD_REQUEST, "Enter the running time in minutes.", "runtimeMinutes");
			}
			f.setTitle(req.title().trim());
			f.setSynopsis(blankToNull(req.synopsis()));
			f.setPosterUrl(blankToNull(req.posterUrl()));
			f.setRuntimeMinutes(req.runtimeMinutes());
			f.setTrailerUrl(blankToNull(req.trailerUrl()));
		}
		films.save(f);
		recompute(e);
		audit.record(ownerId, "ADD_FILM", "Event", e.getId(), f.getTitle());
		return views.organizer(e);
	}

	public OrganizerEvent updateFilm(Long ownerId, Long eventId, Long filmId, FilmRequest req) {
		MarathonEvent e = lockedOwned(ownerId, eventId);
		requireEditable(e);
		Film f = films.findByIdAndEventId(filmId, e.getId())
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Film not found."));
		if (req.title() != null) {
			if (req.title().isBlank()) {
				throw new ApiException(HttpStatus.BAD_REQUEST, "The film title cannot be empty.", "title");
			}
			f.setTitle(req.title().trim());
		}
		if (req.synopsis() != null) {
			f.setSynopsis(blankToNull(req.synopsis()));
		}
		if (req.posterUrl() != null) {
			f.setPosterUrl(blankToNull(req.posterUrl()));
		}
		if (req.trailerUrl() != null) {
			f.setTrailerUrl(blankToNull(req.trailerUrl()));
		}
		if (req.runtimeMinutes() != null) {
			f.setRuntimeMinutes(req.runtimeMinutes());
		}
		if (req.breakMinutes() != null) {
			f.setBreakMinutes(req.breakMinutes());
		}
		films.save(f);
		recompute(e);
		return views.organizer(e);
	}

	public OrganizerEvent deleteFilm(Long ownerId, Long eventId, Long filmId) {
		MarathonEvent e = lockedOwned(ownerId, eventId);
		requireEditable(e);
		Film f = films.findByIdAndEventId(filmId, e.getId())
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Film not found."));
		if (e.getStatus() == EventStatus.PUBLISHED && films.countByEventId(e.getId()) <= 1) {
			throw new ApiException(HttpStatus.CONFLICT, "A published marathon needs at least one film. Unpublish it first.");
		}
		films.delete(f);
		films.flush();
		List<Film> rest = films.findByEventIdOrderByPlayOrderAsc(e.getId());
		for (int i = 0; i < rest.size(); i++) {
			rest.get(i).setPlayOrder(i + 1);
		}
		films.saveAll(rest);
		recompute(e);
		audit.record(ownerId, "REMOVE_FILM", "Event", e.getId(), f.getTitle());
		return views.organizer(e);
	}

	public OrganizerEvent reorder(Long ownerId, Long eventId, ReorderRequest req) {
		MarathonEvent e = lockedOwned(ownerId, eventId);
		requireEditable(e);
		List<Film> current = films.findByEventIdOrderByPlayOrderAsc(e.getId());
		Set<Long> have = new HashSet<>();
		current.forEach(f -> have.add(f.getId()));
		if (req.filmIds().size() != have.size() || !have.equals(new HashSet<>(req.filmIds()))) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Send every film of this marathon exactly once.");
		}
		Map<Long, Film> byId = new HashMap<>();
		current.forEach(f -> byId.put(f.getId(), f));
		for (int i = 0; i < req.filmIds().size(); i++) {
			byId.get(req.filmIds().get(i)).setPlayOrder(i + 1);
		}
		films.saveAll(current);
		recompute(e);
		return views.organizer(e);
	}

	// ---------- status ----------

	public OrganizerEvent publish(Long ownerId, Long id) {
		MarathonEvent e = lockedOwned(ownerId, id);
		if (e.getStatus() != EventStatus.DRAFT) {
			throw new ApiException(HttpStatus.CONFLICT, "Only a draft marathon can be published.");
		}
		if (films.countByEventId(e.getId()) == 0) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Add at least one film before publishing.");
		}
		if (!e.getStartTime().isAfter(Instant.now())) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "The start time has passed. Edit the marathon and choose a future time.", "startTime");
		}
		Venue v = e.getVenue();
		if (!v.isActive()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "The venue was removed. Choose another venue first.", "venueId");
		}
		ReservationType type = e.getReservationType();
		if (type != ReservationType.ROOMS && seats.countByVenueIdAndAvailableTrue(v.getId()) == 0) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "The venue has no reservable seats. Generate its seat layout first.");
		}
		if (type != ReservationType.SEATS && rooms.countByVenueIdAndActiveTrue(v.getId()) == 0) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "The venue has no private rooms. Add a room first.");
		}
		e.setStatus(EventStatus.PUBLISHED);
		events.save(e);
		audit.record(ownerId, "PUBLISH", "Event", e.getId(), e.getTitle());
		return views.organizer(e);
	}

	public OrganizerEvent unpublish(Long ownerId, Long id) {
		MarathonEvent e = lockedOwned(ownerId, id);
		if (e.getStatus() != EventStatus.PUBLISHED) {
			throw new ApiException(HttpStatus.CONFLICT, "Only a published marathon can be unpublished.");
		}
		if (reservations.countByEventIdAndStatusIn(e.getId(), LIVE) > 0) {
			throw new ApiException(HttpStatus.CONFLICT,
					"This marathon already has reservations. Cancel it instead of unpublishing.");
		}
		e.setStatus(EventStatus.DRAFT);
		events.save(e);
		audit.record(ownerId, "UNPUBLISH", "Event", e.getId(), e.getTitle());
		return views.organizer(e);
	}

	/**
	 * Cancels the marathon (FR-021): every live reservation is cancelled and its seats released, guests get an SMS,
	 * and reservations that were already paid are flagged so the organizer can refund them manually.
	 */
	public OrganizerEvent cancel(Long ownerId, Long id) {
		MarathonEvent e = lockedOwned(ownerId, id);
		if (e.getStatus() != EventStatus.DRAFT && e.getStatus() != EventStatus.PUBLISHED) {
			throw new ApiException(HttpStatus.CONFLICT, "This marathon is already " + e.getStatus().name().toLowerCase() + ".");
		}
		for (Reservation r : reservations.findByEventIdAndStatusIn(e.getId(), LIVE)) {
			Reservation locked = reservations.findByIdForUpdate(r.getId()).orElse(r);
			boolean wasConfirmed = locked.getStatus() == ReservationStatus.CONFIRMED;
			if (wasConfirmed) {
				lifecycle.flagPaidPaymentsForReview(locked.getId());
			}
			lifecycle.release(locked, ReservationStatus.CANCELLED);
			if (wasConfirmed) {
				sms.queueEventCancelled(locked);
			}
		}
		e.setStatus(EventStatus.CANCELLED);
		events.save(e);
		audit.record(ownerId, "CANCEL", "Event", e.getId(), e.getTitle());
		return views.organizer(e);
	}

	// ---------- helpers ----------

	private MarathonEvent lockedOwned(Long ownerId, Long id) {
		return events.findByIdForUpdate(id)
				.filter(e -> e.getOwner().getId().equals(ownerId))
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Marathon not found."));
	}

	private static void requireEditable(MarathonEvent e) {
		if (e.getStatus() == EventStatus.CANCELLED || e.getStatus() == EventStatus.COMPLETED) {
			throw new ApiException(HttpStatus.CONFLICT, "This marathon is " + e.getStatus().name().toLowerCase() + " and can no longer be edited.");
		}
	}

	private static void requireFuture(Instant start) {
		if (!start.isAfter(Instant.now())) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a start time in the future.", "startTime");
		}
	}

	private Venue usableVenue(Long ownerId, Long venueId) {
		Venue v = venues.findByIdAndOwnerId(venueId, ownerId)
				.orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Choose one of your venues.", "venueId"));
		if (!v.isActive()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "That venue was removed. Choose another one.", "venueId");
		}
		return v;
	}

	private static void apply(MarathonEvent e, EventRequest req) {
		e.setTitle(req.title().trim());
		e.setTheme(blankToNull(req.theme()));
		e.setDescription(blankToNull(req.description()));
		e.setStartTime(req.startTime());
		e.setSeatPrice(req.seatPrice());
		e.setReservationType(req.reservationType());
		e.setMaxSeatsPerReservation(req.maxSeatsPerReservation() == null ? 10 : req.maxSeatsPerReservation());
	}

	/** Recomputes every film's start/end time and the marathon's end time and running time (FR-018). */
	private void recompute(MarathonEvent e) {
		List<Film> list = films.findByEventIdOrderByPlayOrderAsc(e.getId());
		List<Schedule.Slot> slots = new ArrayList<>();
		for (Film f : list) {
			slots.add(new FilmSlot(f));
		}
		Schedule.Result result = Schedule.compute(e.getStartTime(), slots);
		films.saveAll(list);
		e.setEndTime(result.endTime());
		e.setTotalRunningMinutes(result.totalMinutes());
		events.save(e);
	}

	private record FilmSlot(Film film) implements Schedule.Slot {
		@Override
		public int runtimeMinutes() {
			return film.getRuntimeMinutes();
		}

		@Override
		public int breakMinutes() {
			return film.getBreakMinutes();
		}

		@Override
		public void setTimes(Instant start, Instant end) {
			film.setStartTime(start);
			film.setEndTime(end);
		}
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.trim();
	}

	private static String clip(String s, int max) {
		if (s == null) {
			return null;
		}
		return s.length() <= max ? s : s.substring(0, max);
	}
}
