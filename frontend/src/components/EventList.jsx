import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api.js'
import { fmtDateTime, fmtDuration, money } from '../format.js'

// Public list of PUBLISHED upcoming marathons with search and filters (FR-024, FR-027).
export default function EventList() {
  const [events, setEvents] = useState(null)
  const [error, setError] = useState(false)

  useEffect(() => {
    let cancelled = false
    api('/events')
      .then((list) => { if (!cancelled) setEvents(list) })
      .catch(() => { if (!cancelled) setError(true) })
    return () => { cancelled = true }
  }, [])

  return (
    <>
      {error && (
        <p className="schedule-note" role="status">
          Live published marathons are unavailable right now. The movie catalog is still available.
        </p>
      )}
      {!error && events === null && <p className="page-status" role="status">Loading marathons…</p>}
      {events && events.length === 0 && (
        <p className="empty-note" role="status">
          No marathons are open for booking yet. Check back soon.
        </p>
      )}
      {events && events.length > 0 && (
        <ul className="movie-grid event-grid" aria-label="Upcoming marathons">
          {events.map((ev) => {
            const soldOut = ev.seatsRemaining === 0 && ev.roomsRemaining === 0
            return (
              <li key={ev.id}>
                <Link className="movie-card" to={`/events/${ev.id}`}>
                  {ev.posterUrl
                    ? <img className="movie-poster" src={ev.posterUrl} alt="" loading="lazy" />
                    : <span className="movie-poster poster-empty" aria-hidden="true">No poster</span>}
                  <span className="movie-card-info">
                    <span className="movie-card-title">{ev.title}</span>
                    {ev.theme && <span className="movie-card-meta">{ev.theme}</span>}
                    <span className="movie-card-meta">{fmtDateTime(ev.startTime)}</span>
                    <span className="movie-card-meta">{ev.venueName} · {ev.filmCount} {ev.filmCount === 1 ? 'film' : 'films'} · {fmtDuration(ev.totalRunningMinutes)}</span>
                    <span className="movie-card-meta">
                      {ev.reservationType !== 'ROOMS' && <>{money(ev.seatPrice)} per seat · </>}
                      {soldOut ? 'Sold out' : <>{ev.reservationType !== 'ROOMS' && `${ev.seatsRemaining} seats left`}{ev.reservationType === 'BOTH' && ' · '}{ev.reservationType !== 'SEATS' && `${ev.roomsRemaining} rooms left`}</>}
                    </span>
                    <span className="movie-card-action">View lineup &amp; reserve</span>
                  </span>
                </Link>
              </li>
            )
          })}
        </ul>
      )}
    </>
  )
}
