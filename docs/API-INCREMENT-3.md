# MaraMate API — Increment 3 (Core System)

Base path `/api`. JSON in/out. Auth: `Authorization: Bearer <jwt>` (from `POST /api/auth/login`).
Errors always: `{ "message": "...", "fieldErrors": { "field": "..." } }` (fieldErrors optional).
Times are ISO-8601 UTC instants (`2026-12-05T06:00:00Z`); the UI shows them in Asia/Manila (UTC+8).
Money is a JSON number in PHP (e.g. `250.00`). Roles: `MOVIEGOER`, `ORGANIZER`, `CHECKIN_STAFF`, `ADMIN`.

Enums
- ReservationType: `SEATS | ROOMS | BOTH`
- EventStatus: `DRAFT | PUBLISHED | CANCELLED | COMPLETED`
- ReservationStatus: `PENDING_PAYMENT | CONFIRMED | CANCELLED | EXPIRED`
- SeatType: `REGULAR | PREMIUM | ACCESSIBLE`; VenueType: `CINEMA | PRIVATE_SCREENING_ROOM | CAMPUS`
- SeatState (map): `AVAILABLE | HELD | BOOKED | UNAVAILABLE`; room state: `AVAILABLE | HELD | BOOKED`
- PaymentStatus: `PENDING | PAID | FAILED | EXPIRED`; TicketStatus: `VALID | USED`
- AccountStatus: `ACTIVE | PENDING | SUSPENDED | REJECTED`

## Public (no login)

`GET /api/config` → `{ "paymentProvider": "paymongo" | "simulated", "tmdbEnabled": true|false }`

`GET /api/events?q=&theme=&venue=&date=YYYY-MM-DD` → `EventSummary[]` (PUBLISHED, upcoming only, soonest first)

    EventSummary { id, title, theme, posterUrl|null, startTime, endTime, venueName, venueAddress,
                   seatPrice, reservationType, seatsRemaining (int), roomsRemaining (int),
                   filmCount, totalRunningMinutes }

`GET /api/events/{id}` → `EventDetail` (404 unless PUBLISHED)

    EventDetail { ...EventSummary, description, status, maxSeatsPerReservation,
                  films: [ { id, position, title, synopsis, posterUrl, runtimeMinutes, trailerUrl,
                             startTime, endTime, breakMinutes } ],
                  rooms: [ { id, name, maxGroupSize, price } ] }

`GET /api/events/{id}/seatmap` → polled by the UI every 5 s

    { eventId, seatPrice, maxSeatsPerReservation, reservationType,
      rows: [ { label: "A", seats: [ { id, label: "A1", number: 1, type, state } ] } ],
      rooms: [ { id, name, maxGroupSize, price, state } ] }

## Moviegoer (`ROLE_MOVIEGOER`) — `/api/reservations`

`POST /api/reservations` body `{ eventId, seatIds?: [id], roomId?: id, groupSize?: int }` → 201 `Reservation`
(either seats or one room). 409 if a seat/room was just taken (message names it, e.g. "Seat B4 was just taken.
Please choose another seat."), 400 for validation (too many seats, group too large, event not open).

    Reservation { id, reference, status, event: { id, title, startTime, venueName },
                  seats: ["A1","A2"], room: { id, name } | null, groupSize, amount,
                  expiresAt | null, secondsRemaining (int, 0 unless PENDING_PAYMENT), createdAt,
                  paymentStatus: PaymentStatus | null }

`GET /api/reservations` → `Reservation[]` (newest first)
`GET /api/reservations/{id}` → `Reservation` (owner only, else 404)
`POST /api/reservations/{id}/cancel` → `Reservation` (only PENDING_PAYMENT; releases seats at once)
`POST /api/reservations/{id}/pay` → `{ checkoutUrl, simulated }` (PENDING_PAYMENT only; retry allowed until expiry).
  When `simulated` is true the URL is an in-app route `/pay/simulated/{id}`.
`POST /api/reservations/{id}/sync-payment` → `Reservation` — asks PayMongo for the checkout session status and
  confirms the reservation if it was paid (used when the user returns from PayMongo).
`POST /api/reservations/{id}/simulate-payment` → `Reservation` (only when provider is `simulated`; 404 otherwise)
`GET /api/reservations/{id}/ticket` → 409 unless CONFIRMED

    Ticket { ticketId, qrToken, status: TicketStatus, reference, guestName,
             event: { id, title, startTime, venueName, venueAddress },
             seats: [..], room: {id,name}|null, groupSize }

PayMongo redirects back to `{frontend}/reservations/{id}?payment=success` or `?payment=cancelled`.

## Organizer (`ROLE_ORGANIZER`, own data only) — `/api/organizer`

Venues
- `GET /venues` → `Venue[]`;  `POST /venues` `{ name, address, type, capacity }` → `Venue`
- `GET /venues/{id}` → `VenueDetail`;  `PUT /venues/{id}` `{ name, address, type, capacity }` → `Venue`
- `DELETE /venues/{id}` → `Venue` (deactivates; 409 if it has upcoming non-cancelled events)
- `PUT /venues/{id}/layout` `{ rows (1-26), seatsPerRow (1-30), defaultType? }` → `VenueDetail`
  (regenerates seats; 409 if any seat of the venue is already reserved)
- `PUT /venues/{id}/seats/{seatId}` `{ type, available }` → `Seat`
- `POST /venues/{id}/rooms` `{ name, maxGroupSize, price }` → `Room`;
  `PUT /venues/{id}/rooms/{roomId}` same body → `Room`; `DELETE /venues/{id}/rooms/{roomId}` → 204

      Venue { id, name, address, type, capacity, active, rows, seatsPerRow, seatCount, roomCount }
      VenueDetail { ...Venue, rooms: [Room], grid: [ { label, seats: [ { id, label, number, type, available } ] } ] }
      Room { id, name, maxGroupSize, price, active }

Events
- `GET /events` → `OrganizerEventSummary[]`
  `{ id, title, status, startTime, venueName, reservationType, seatPrice, filmCount, totalRunningMinutes }`
- `POST /events` `{ venueId, title, theme, description, startTime, seatPrice, reservationType, maxSeatsPerReservation? }` → `OrganizerEvent`
- `GET /events/{id}` → `OrganizerEvent`;  `PUT /events/{id}` same body as POST → `OrganizerEvent`
- `POST /events/{id}/publish` | `/unpublish` | `/cancel` → `OrganizerEvent`
  (publish needs ≥1 film, a future start, an active venue with seats/rooms matching the reservation type;
  cancel sets active reservations to CANCELLED and flags paid ones for manual refund)

      OrganizerEvent { ...EventDetail, venueId, status, refundFlaggedCount }

Film lineup
- `GET /tmdb/search?q=` → `[ { tmdbId, title, year, posterUrl, overview } ]` (503 + message when TMDB is unavailable)
- `POST /events/{id}/films` body either `{ tmdbId, breakMinutes? }` (auto-filled from TMDB) or manual
  `{ title, synopsis, posterUrl, runtimeMinutes, trailerUrl, breakMinutes }` → `OrganizerEvent`
- `PUT /events/{id}/films/{filmId}` `{ title?, synopsis?, posterUrl?, runtimeMinutes?, trailerUrl?, breakMinutes? }` → `OrganizerEvent`
- `DELETE /events/{id}/films/{filmId}` → `OrganizerEvent`
- `POST /events/{id}/films/reorder` `{ filmIds: [ids in new order] }` → `OrganizerEvent`
  Start/end times and total running time are recomputed on every change (film runtimes + breaks).

Dashboard
- `GET /events/{id}/dashboard?status=&q=` →

      { event: { id, title, startTime, status },
        capacity: { seatsTotal, seatsReserved, roomsTotal, roomsReserved },
        reservationsByStatus: { PENDING_PAYMENT: n, CONFIRMED: n, CANCELLED: n, EXPIRED: n },
        revenue, checkedIn, confirmedGuests, noShows,
        payments: [ { id, reference, guestName, amount, method, status, needsReview, createdAt, paidAt } ],
        reservations: [ { id, reference, guestName, guestEmail, guestMobile, status, seats, room, groupSize, amount, createdAt } ] }

- `GET /events/{id}/export` → `text/csv` attachment (reservations + payments)

## Check-in (`ROLE_CHECKIN_STAFF`, also `ORGANIZER` and `ADMIN`) — `/api/checkin`

- `GET /events` → `[ { id, title, startTime, venueName, confirmedGuests, checkedIn } ]` (published, not yet over)
- `POST /scan` `{ eventId, token }` →

      { result: "VALID" | "ALREADY_USED" | "INVALID", message, guestName, seats, room, groupSize,
        usedAt, checkedIn, confirmedGuests }

- `GET /events/{id}/stats` → `{ checkedIn, confirmedGuests }`

## Administrator (`ROLE_ADMIN`) — `/api/admin`

- `GET /users?status=&role=` → `[ { id, fullName, email, mobileNumber, role, status, createdAt } ]`
- `POST /users/{id}/approve` | `/reject` | `/suspend` | `/reactivate` → user (approve/reject only for PENDING organizers)
- `POST /staff` `{ fullName, email, mobileNumber, password }` → user (role CHECKIN_STAFF, ACTIVE)
- `GET /payments` → `[ { id, reference, eventTitle, guestName, amount, method, status, needsReview, createdAt } ]`
- `GET /sms-logs` → `[ { id, recipient, type, status, attempts, message, error, createdAt, sentAt } ]`

## Webhook

`POST /api/webhooks/paymongo` — public, but the `Paymongo-Signature` header is verified (HMAC-SHA256);
invalid signature → 401 and nothing changes.
