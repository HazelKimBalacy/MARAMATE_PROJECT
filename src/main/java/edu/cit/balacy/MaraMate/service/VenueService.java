package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.dto.VenueDtos.*;
import edu.cit.balacy.MaraMate.exception.ApiException;
import edu.cit.balacy.MaraMate.model.*;
import edu.cit.balacy.MaraMate.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/** An organizer's venues, seat layouts and private rooms (FR-009 to FR-014). Every call is limited to the caller's own venues. */
@Service
@Transactional
public class VenueService {

	private final VenueRepository venues;
	private final SeatRepository seats;
	private final RoomRepository rooms;
	private final MarathonEventRepository events;
	private final ReservationSeatRepository reservationSeats;
	private final ReservationRepository reservations;
	private final UserRepository users;
	private final AuditService audit;

	public VenueService(VenueRepository venues, SeatRepository seats, RoomRepository rooms,
						MarathonEventRepository events, ReservationSeatRepository reservationSeats,
						ReservationRepository reservations, UserRepository users, AuditService audit) {
		this.venues = venues;
		this.seats = seats;
		this.rooms = rooms;
		this.events = events;
		this.reservationSeats = reservationSeats;
		this.reservations = reservations;
		this.users = users;
		this.audit = audit;
	}

	@Transactional(readOnly = true)
	public List<VenueView> list(Long ownerId) {
		return venues.findByOwnerIdOrderByCreatedAtDesc(ownerId).stream().map(this::view).toList();
	}

	@Transactional(readOnly = true)
	public VenueDetail detail(Long ownerId, Long id) {
		return detailOf(owned(ownerId, id));
	}

	public VenueDetail create(Long ownerId, VenueRequest req) {
		Venue v = new Venue();
		v.setOwner(users.getReferenceById(ownerId));
		apply(v, req);
		venues.save(v);
		audit.record(ownerId, "CREATE", "Venue", v.getId(), v.getName());
		return detailOf(v);
	}

	public VenueDetail update(Long ownerId, Long id, VenueRequest req) {
		Venue v = owned(ownerId, id);
		long seatCount = seats.countByVenueId(v.getId());
		if (req.capacity() < seatCount) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"Capacity cannot be lower than the " + seatCount + " seats in the layout.", "capacity");
		}
		apply(v, req);
		venues.save(v);
		audit.record(ownerId, "UPDATE", "Venue", v.getId(), v.getName());
		return detailOf(v);
	}

	/** Deactivates a venue (it keeps its history). Blocked while an upcoming marathon uses it. */
	public void deactivate(Long ownerId, Long id) {
		Venue v = owned(ownerId, id);
		long upcoming = events.countUpcomingForVenue(v.getId(), List.of(EventStatus.DRAFT, EventStatus.PUBLISHED), Instant.now());
		if (upcoming > 0) {
			throw new ApiException(HttpStatus.CONFLICT,
					"This venue is used by " + upcoming + " upcoming marathon" + (upcoming == 1 ? "" : "s")
							+ ". Cancel or finish them before removing the venue.");
		}
		v.setActive(false);
		venues.save(v);
		audit.record(ownerId, "DEACTIVATE", "Venue", v.getId(), v.getName());
	}

	/** (Re)generates the rows-by-seats grid, labelled A1, A2, ... (FR-010). Refused once any reservation exists. */
	public VenueDetail layout(Long ownerId, Long id, LayoutRequest req) {
		Venue v = venues.findOwnedForUpdate(id, ownerId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Venue not found."));
		if (!v.isActive()) {
			throw new ApiException(HttpStatus.CONFLICT, "This venue was removed, so its layout cannot be changed.");
		}
		if (reservationSeats.existsAnyForVenue(v.getId())) {
			throw new ApiException(HttpStatus.CONFLICT,
					"This venue already has reservations, so its seat layout can no longer be regenerated.");
		}
		int total = req.rows() * req.seatsPerRow();
		if (total > v.getCapacity()) {
			throw new ApiException(HttpStatus.BAD_REQUEST,
					"That layout has " + total + " seats but the venue capacity is " + v.getCapacity()
							+ ". Raise the capacity or use fewer seats.", "seatsPerRow");
		}
		SeatType type = req.defaultType() == null ? SeatType.REGULAR : req.defaultType();
		seats.deleteAllByVenueId(v.getId());
		seats.flush();
		List<Seat> grid = new ArrayList<>(total);
		for (int row = 0; row < req.rows(); row++) {
			String label = String.valueOf((char) ('A' + row));
			for (int n = 1; n <= req.seatsPerRow(); n++) {
				Seat s = new Seat();
				s.setVenue(v);
				s.setRowLabel(label);
				s.setSeatNumber(n);
				s.setType(type);
				s.setAvailable(true);
				grid.add(s);
			}
		}
		seats.saveAll(grid);
		v.setLayoutRows(req.rows());
		v.setLayoutSeatsPerRow(req.seatsPerRow());
		venues.save(v);
		audit.record(ownerId, "LAYOUT", "Venue", v.getId(), req.rows() + " x " + req.seatsPerRow());
		return detailOf(v);
	}

	public SeatView updateSeat(Long ownerId, Long venueId, Long seatId, SeatUpdateRequest req) {
		Venue v = owned(ownerId, venueId);
		Seat s = seats.findById(seatId)
				.filter(x -> x.getVenue().getId().equals(v.getId()))
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Seat not found."));
		if (!req.available() && reservationSeats.existsBySeatIdAndActiveKeyIsNotNull(s.getId())) {
			throw new ApiException(HttpStatus.CONFLICT,
					"Seat " + s.getLabel() + " is held or booked right now, so it cannot be blocked.");
		}
		s.setType(req.type());
		s.setAvailable(req.available());
		seats.save(s);
		return seatView(s);
	}

	public RoomAdminView addRoom(Long ownerId, Long venueId, RoomRequest req) {
		Venue v = owned(ownerId, venueId);
		Room r = new Room();
		r.setVenue(v);
		applyRoom(r, req);
		rooms.save(r);
		audit.record(ownerId, "CREATE", "Room", r.getId(), r.getName());
		return roomView(r);
	}

	public RoomAdminView updateRoom(Long ownerId, Long venueId, Long roomId, RoomRequest req) {
		Venue v = owned(ownerId, venueId);
		Room r = room(v, roomId);
		applyRoom(r, req);
		rooms.save(r);
		return roomView(r);
	}

	/** Deletes a room that was never reserved; otherwise hides it so past reservations keep their record. */
	public void deleteRoom(Long ownerId, Long venueId, Long roomId) {
		Venue v = owned(ownerId, venueId);
		Room r = room(v, roomId);
		if (reservations.existsByRoomId(r.getId())) {
			if (reservations.countActiveForRoom(r.getId()) > 0) {
				throw new ApiException(HttpStatus.CONFLICT, r.getName() + " is held or booked right now, so it cannot be removed.");
			}
			r.setActive(false);
			rooms.save(r);
		} else {
			rooms.delete(r);
		}
		audit.record(ownerId, "DELETE", "Room", roomId, r.getName());
	}

	// ---------- helpers ----------

	private Venue owned(Long ownerId, Long id) {
		return venues.findByIdAndOwnerId(id, ownerId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Venue not found."));
	}

	private Room room(Venue v, Long roomId) {
		return rooms.findById(roomId)
				.filter(r -> r.getVenue().getId().equals(v.getId()) && r.isActive())
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Room not found."));
	}

	private void apply(Venue v, VenueRequest req) {
		v.setName(req.name().trim());
		v.setAddress(req.address().trim());
		v.setType(req.type());
		v.setCapacity(req.capacity());
	}

	private void applyRoom(Room r, RoomRequest req) {
		r.setName(req.name().trim());
		r.setMaxGroupSize(req.maxGroupSize());
		r.setPrice(req.price());
	}

	private VenueView view(Venue v) {
		return new VenueView(v.getId(), v.getName(), v.getAddress(), v.getType(), v.getCapacity(), v.isActive(),
				v.getLayoutRows(), v.getLayoutSeatsPerRow(), (int) seats.countByVenueId(v.getId()),
				(int) rooms.countByVenueIdAndActiveTrue(v.getId()));
	}

	private VenueDetail detailOf(Venue v) {
		VenueView b = view(v);
		Map<String, List<SeatView>> byRow = new LinkedHashMap<>();
		for (Seat s : seats.findByVenueIdOrderByRowLabelAscSeatNumberAsc(v.getId())) {
			byRow.computeIfAbsent(s.getRowLabel(), k -> new ArrayList<>()).add(seatView(s));
		}
		List<GridRow> grid = new ArrayList<>();
		byRow.forEach((label, list) -> grid.add(new GridRow(label, list)));
		List<RoomAdminView> roomViews = rooms.findByVenueIdAndActiveTrueOrderByIdAsc(v.getId()).stream()
				.map(this::roomView).toList();
		return new VenueDetail(b.id(), b.name(), b.address(), b.type(), b.capacity(), b.active(), b.rows(),
				b.seatsPerRow(), b.seatCount(), b.roomCount(), roomViews, grid);
	}

	private SeatView seatView(Seat s) {
		return new SeatView(s.getId(), s.getLabel(), s.getSeatNumber(), s.getType(), s.isAvailable());
	}

	private RoomAdminView roomView(Room r) {
		return new RoomAdminView(r.getId(), r.getName(), r.getMaxGroupSize(), r.getPrice(), r.isActive());
	}
}
