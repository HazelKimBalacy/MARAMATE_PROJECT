import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import AppShell from '../components/AppShell.jsx'
import SeatPicker from '../components/SeatPicker.jsx'
import { ErrorBanner, Loading } from '../components/ui.jsx'
import { api } from '../api.js'
import { useAuth } from '../auth.jsx'
import { useDocumentTitle } from '../hooks.js'
import { fmtDateTime, fmtDuration, fmtTime, money } from '../format.js'

const POLL_MS = 5000 // seat map refresh (FR-030, NFR-003)

function youtubeEmbed(url) {
  const m = url?.match(/(?:youtube\.com\/watch\?v=|youtu\.be\/|youtube\.com\/embed\/)([\w-]{11})/)
  return m ? `https://www.youtube.com/embed/${m[1]}` : null
}

export default function EventDetail() {
  const { id } = useParams()
  const { user, token } = useAuth()
  const navigate = useNavigate()
  const [event, setEvent] = useState(null)
  const [loadError, setLoadError] = useState('')
  const [map, setMap] = useState(null)
  const [mapError, setMapError] = useState('')
  const [selected, setSelected] = useState(() => new Set())
  const [mode, setMode] = useState('SEATS')
  const [roomId, setRoomId] = useState('')
  const [groupSize, setGroupSize] = useState('2')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [fieldErrors, setFieldErrors] = useState({})
  const [notice, setNotice] = useState('')
  const alive = useRef(true)

  useDocumentTitle(event?.title)

  useEffect(() => {
    alive.current = true
    api(`/events/${id}`)
      .then((e) => { if (alive.current) { setEvent(e); setMode(e.reservationType === 'ROOMS' ? 'ROOMS' : 'SEATS') } })
      .catch((e) => alive.current && setLoadError(e.status === 404 ? 'This marathon is not open for booking. It may have been cancelled or not yet published.' : e.message))
    return () => { alive.current = false }
  }, [id])

  const refreshMap = useCallback(async () => {
    try {
      const m = await api(`/events/${id}/seatmap`)
      if (!alive.current) return
      setMap(m)
      setMapError('')
      // Drop picks that someone else took since the last refresh.
      setSelected((prev) => {
        const open = new Set(m.rows.flatMap((r) => r.seats.filter((s) => s.state === 'AVAILABLE').map((s) => s.id)))
        const next = new Set([...prev].filter((sid) => open.has(sid)))
        if (next.size !== prev.size) setNotice('A seat you picked was just taken. Please choose another seat.')
        return next.size === prev.size ? prev : next
      })
    } catch (e) {
      if (alive.current) setMapError(`${e.message} The seat map will retry automatically.`)
    }
  }, [id])

  useEffect(() => {
    refreshMap()
    const timer = setInterval(() => { if (!document.hidden) refreshMap() }, POLL_MS)
    const onVisible = () => { if (!document.hidden) refreshMap() }
    document.addEventListener('visibilitychange', onVisible)
    return () => { clearInterval(timer); document.removeEventListener('visibilitychange', onVisible) }
  }, [refreshMap])

  const seatLabels = useMemo(() => {
    const byId = new Map()
    map?.rows.forEach((r) => r.seats.forEach((s) => byId.set(s.id, s.label)))
    return byId
  }, [map])

  const max = map?.maxSeatsPerReservation ?? event?.maxSeatsPerReservation ?? 10
  const room = map?.rooms.find((r) => String(r.id) === String(roomId))
  const total = mode === 'SEATS' ? selected.size * (map?.seatPrice ?? event?.seatPrice ?? 0) : (room?.price ?? 0)
  const canReserve = user?.role === 'MOVIEGOER'

  function toggle(seat) {
    setNotice('')
    setSelected((prev) => {
      const next = new Set(prev)
      if (next.has(seat.id)) next.delete(seat.id)
      else if (next.size < max) next.add(seat.id)
      else setNotice(`You can reserve up to ${max} seats at a time.`)
      return next
    })
  }

  async function reserve() {
    setError(''); setFieldErrors({}); setNotice('')
    if (mode === 'SEATS' && selected.size === 0) { setError('Select at least one available seat to continue.'); return }
    if (mode === 'ROOMS') {
      if (!roomId) { setFieldErrors({ roomId: 'Choose a private room.' }); return }
      const size = Number(groupSize)
      if (!Number.isInteger(size) || size < 1) { setFieldErrors({ groupSize: 'Enter your group size, like 6.' }); return }
      if (room && size > room.maxGroupSize) { setFieldErrors({ groupSize: `This room fits up to ${room.maxGroupSize} people. Enter a smaller group or choose a bigger room.` }); return }
    }
    setBusy(true)
    try {
      const body = mode === 'SEATS'
        ? { eventId: Number(id), seatIds: [...selected] }
        : { eventId: Number(id), roomId: Number(roomId), groupSize: Number(groupSize) }
      const res = await api('/reservations', { method: 'POST', body, token })
      navigate(`/reservations/${res.id}`)
    } catch (e) {
      setError(e.message)
      setFieldErrors(e.fieldErrors || {})
      if (e.status === 409) { setSelected(new Set()); refreshMap() }
    } finally {
      setBusy(false)
    }
  }

  if (loadError) {
    return (
      <AppShell title="Marathon not found">
        <ErrorBanner>{loadError}</ErrorBanner>
        <p><Link className="btn btn-ink" to="/#lineup">Browse open marathons</Link></p>
      </AppShell>
    )
  }
  if (!event) return <AppShell><Loading>Loading marathon…</Loading></AppShell>

  const showSeats = event.reservationType !== 'ROOMS'
  const showRooms = event.reservationType !== 'SEATS'
  const noneLeft = event.seatsRemaining === 0 && event.roomsRemaining === 0

  return (
    <AppShell wide>
      <div className="event-hero">
        <div>
          {event.theme && <p className="eyebrow">{event.theme}</p>}
          <h1>{event.title}</h1>
          <p className="lead-ink">{fmtDateTime(event.startTime)} – {fmtTime(event.endTime)}</p>
          <p>{event.venueName}{event.venueAddress ? ` · ${event.venueAddress}` : ''}</p>
          <p className="event-facts">
            <span><strong>{fmtDuration(event.totalRunningMinutes)}</strong> total running time</span>
            <span><strong>{event.filmCount}</strong> {event.filmCount === 1 ? 'film' : 'films'}</span>
            {showSeats && <span><strong>{money(event.seatPrice)}</strong> per seat</span>}
            {noneLeft ? <span><strong>Sold out</strong></span> : showSeats && <span><strong>{event.seatsRemaining}</strong> seats left</span>}
          </p>
          {event.description && <p className="event-desc">{event.description}</p>}
        </div>
      </div>

      <section className="panel" aria-labelledby="lineup-h">
        <h2 id="lineup-h">Film lineup</h2>
        <ol className="lineup">
          {event.films.map((f) => {
            const embed = youtubeEmbed(f.trailerUrl)
            return (
              <li key={f.id} className="lineup-item">
                {f.posterUrl ? <img src={f.posterUrl} alt="" loading="lazy" /> : <span className="poster-empty lineup-poster" aria-hidden="true">No poster</span>}
                <div>
                  <h3>{f.position}. {f.title}</h3>
                  <p className="lineup-time">{fmtTime(f.startTime)} – {fmtTime(f.endTime)} · {fmtDuration(f.runtimeMinutes)}</p>
                  {f.synopsis && <p className="lineup-synopsis">{f.synopsis}</p>}
                  {f.trailerUrl && (
                    <details className="trailer">
                      <summary>Watch trailer</summary>
                      {embed
                        ? <iframe title={`${f.title} trailer`} src={embed} loading="lazy" allowFullScreen />
                        : <a href={f.trailerUrl} target="_blank" rel="noreferrer">Open trailer in a new tab</a>}
                    </details>
                  )}
                  {f.breakMinutes > 0 && <p className="lineup-break">Then a {f.breakMinutes}-minute break</p>}
                </div>
              </li>
            )
          })}
        </ol>
        <p className="tmdb-note">Film information provided by TMDB. This product uses the TMDB API but is not endorsed or certified by TMDB.</p>
      </section>

      <section className="panel" aria-labelledby="reserve-h">
        <h2 id="reserve-h">Reserve your spot</h2>

        {event.reservationType === 'BOTH' && (
          <div className="seg" role="tablist" aria-label="Reservation type">
            <button type="button" role="tab" aria-selected={mode === 'SEATS'} className={mode === 'SEATS' ? 'on' : ''} onClick={() => { setMode('SEATS'); setError('') }}>Individual seats</button>
            <button type="button" role="tab" aria-selected={mode === 'ROOMS'} className={mode === 'ROOMS' ? 'on' : ''} onClick={() => { setMode('ROOMS'); setError('') }}>Private room</button>
          </div>
        )}

        <ErrorBanner>{mapError}</ErrorBanner>

        {mode === 'SEATS' && showSeats && (
          map ? (
            <SeatPicker rows={map.rows} selected={selected} onToggle={toggle} disabled={!canReserve || busy} label={`Seats for ${event.title}`} />
          ) : <Loading>Loading seat map…</Loading>
        )}

        {mode === 'ROOMS' && showRooms && (
          <div className="rooms">
            {map ? (map.rooms.length === 0 ? <p>No private rooms are available for this marathon.</p> : (
              <ul className="room-list" aria-label="Private rooms">
                {map.rooms.map((r) => (
                  <li key={r.id}>
                    <label className={`room-card${String(roomId) === String(r.id) ? ' on' : ''}${r.state !== 'AVAILABLE' ? ' off' : ''}`}>
                      <input type="radio" name="room" value={r.id} disabled={r.state !== 'AVAILABLE' || !canReserve}
                        checked={String(roomId) === String(r.id)} onChange={() => setRoomId(String(r.id))} />
                      <strong>{r.name}</strong>
                      <span>Up to {r.maxGroupSize} people · {money(r.price)}</span>
                      <span className="room-state">{r.state === 'AVAILABLE' ? 'Available' : r.state === 'HELD' ? 'Held for payment' : 'Booked'}</span>
                    </label>
                  </li>
                ))}
              </ul>
            )) : <Loading>Loading rooms…</Loading>}
            {fieldErrors.roomId && <p className="field-error">{fieldErrors.roomId}</p>}
            <div className="field narrow-field">
              <label htmlFor="groupSize">Group size</label>
              <input id="groupSize" type="number" min="1" inputMode="numeric" value={groupSize}
                aria-invalid={fieldErrors.groupSize ? 'true' : undefined}
                onChange={(e) => setGroupSize(e.target.value)} />
              {fieldErrors.groupSize && <p className="field-error">{fieldErrors.groupSize}</p>}
            </div>
          </div>
        )}

        <div className="reserve-bar" aria-live="polite">
          <div>
            {mode === 'SEATS'
              ? (selected.size
                ? <span>{[...selected].map((sid) => seatLabels.get(sid)).sort().join(', ')}</span>
                : <span className="muted">{canReserve ? 'Select up to ' + max + ' seats.' : 'Seats refresh every few seconds.'}</span>)
              : <span>{room ? room.name : <span className="muted">Choose a room.</span>}</span>}
            <strong className="reserve-total">{money(total)}</strong>
          </div>
        </div>
        {notice && <p className="banner banner-ok" role="status">{notice}</p>}
        <ErrorBanner>{error}</ErrorBanner>

        {canReserve ? (
          <>
            <button type="button" className="btn btn-ink btn-block" disabled={busy || noneLeft} onClick={reserve}>
              {busy ? 'Reserving…' : 'Reserve and continue to payment'}
            </button>
            <p className="privacy">You have 30 minutes to pay after reserving. Unpaid reservations are released automatically. We use your name and mobile number only for your ticket and SMS updates (Data Privacy Act, RA 10173).</p>
          </>
        ) : user ? (
          <p className="banner banner-ok" role="status">You are logged in as a non-moviegoer account, so you can look at the seat map but cannot reserve. Use a moviegoer account to book.</p>
        ) : (
          <div className="reservation-login">
            <p>Log in or create an account to reserve seats for this marathon.</p>
            <div>
              <Link className="btn btn-ink" to={`/login?continue=${encodeURIComponent(`/events/${id}`)}`}>Log in</Link>
              <Link className="btn btn-ghost-ink" to={`/signup?continue=${encodeURIComponent(`/events/${id}`)}`}>Sign up</Link>
            </div>
          </div>
        )}
      </section>
    </AppShell>
  )
}
