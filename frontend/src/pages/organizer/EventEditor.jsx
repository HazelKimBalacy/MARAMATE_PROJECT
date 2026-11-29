import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import AppShell from '../../components/AppShell.jsx'
import Field from '../../components/Field.jsx'
import { ConfirmButton, ErrorBanner, Loading, OkBanner, Select, StatusBadge, TextArea } from '../../components/ui.jsx'
import { api } from '../../api.js'
import { useAuth } from '../../auth.jsx'
import { useDocumentTitle } from '../../hooks.js'
import { fmtDuration, fmtTime, isoToManilaInput, manilaInputToIso, money } from '../../format.js'

const EMPTY_FILM = { title: '', synopsis: '', posterUrl: '', runtimeMinutes: '', trailerUrl: '', breakMinutes: '15' }

// Add or edit one film by hand (used when TMDB is unavailable or a film is missing from it - FR-019).
function FilmForm({ initial = EMPTY_FILM, submitLabel, onSubmit, onCancel }) {
  const [f, setF] = useState(initial)
  const [errors, setErrors] = useState({})
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const set = (e) => setF((x) => ({ ...x, [e.target.name]: e.target.value }))
  const key = (n) => `film-${submitLabel.replace(/\W/g, '')}-${n}`

  async function submit(e) {
    e.preventDefault()
    setErrors({}); setError('')
    const found = {}
    if (!f.title.trim()) found.title = 'Enter the film title.'
    if (!(Number(f.runtimeMinutes) > 0)) found.runtimeMinutes = 'Enter the runtime in minutes, like 125.'
    if (Number(f.breakMinutes) < 0 || f.breakMinutes === '') found.breakMinutes = 'Enter the break in minutes (0 for none).'
    if (Object.keys(found).length) { setErrors(found); return }
    setBusy(true)
    try {
      await onSubmit({
        title: f.title.trim(), synopsis: f.synopsis.trim(), posterUrl: f.posterUrl.trim(), trailerUrl: f.trailerUrl.trim(),
        runtimeMinutes: Number(f.runtimeMinutes), breakMinutes: Number(f.breakMinutes),
      })
    } catch (err) { setErrors(err.fieldErrors || {}); setError(err.message) } finally { setBusy(false) }
  }

  return (
    <form className="film-form" onSubmit={submit} noValidate>
      <ErrorBanner>{error}</ErrorBanner>
      <div className="form-grid">
        <Field label="Title" name={key('title')} value={f.title} onChange={(e) => set({ target: { name: 'title', value: e.target.value } })} error={errors.title} />
        <Field label="Runtime (minutes)" name={key('rt')} type="number" min="1" value={f.runtimeMinutes} onChange={(e) => set({ target: { name: 'runtimeMinutes', value: e.target.value } })} error={errors.runtimeMinutes} />
        <Field label="Break after film (minutes)" name={key('br')} type="number" min="0" value={f.breakMinutes} onChange={(e) => set({ target: { name: 'breakMinutes', value: e.target.value } })} error={errors.breakMinutes} />
        <Field label="Poster image URL (optional)" name={key('po')} value={f.posterUrl} onChange={(e) => set({ target: { name: 'posterUrl', value: e.target.value } })} error={errors.posterUrl} />
        <Field label="Trailer link (optional)" name={key('tr')} value={f.trailerUrl} onChange={(e) => set({ target: { name: 'trailerUrl', value: e.target.value } })} error={errors.trailerUrl} />
      </div>
      <TextArea label="Synopsis (optional)" name={key('sy')} value={f.synopsis} onChange={(e) => set({ target: { name: 'synopsis', value: e.target.value } })} error={errors.synopsis} />
      <div className="inline-actions">
        <button className="btn btn-ink btn-sm" disabled={busy}>{busy ? 'Saving…' : submitLabel}</button>
        {onCancel && <button type="button" className="btn btn-ghost-ink btn-sm" onClick={onCancel}>Cancel</button>}
      </div>
    </form>
  )
}

function BreakEditor({ film, onSave }) {
  const [value, setValue] = useState(String(film.breakMinutes))
  useEffect(() => setValue(String(film.breakMinutes)), [film.breakMinutes])
  const dirty = value !== String(film.breakMinutes)
  return (
    <form className="break-edit" onSubmit={(e) => { e.preventDefault(); if (dirty && value !== '' && Number(value) >= 0) onSave(Number(value)) }}>
      <label htmlFor={`brk-${film.id}`}>Break after (min)</label>
      <input id={`brk-${film.id}`} type="number" min="0" value={value} onChange={(e) => setValue(e.target.value)} />
      <button className="btn btn-ghost-ink btn-sm" disabled={!dirty}>Save</button>
    </form>
  )
}

export default function EventEditor() {
  const { id } = useParams()
  const isNew = !id
  const { token } = useAuth()
  const navigate = useNavigate()
  useDocumentTitle(isNew ? 'New marathon' : 'Edit marathon')

  const [event, setEvent] = useState(null)
  const [venues, setVenues] = useState([])
  const [config, setConfig] = useState({ tmdbEnabled: true })
  const [loadError, setLoadError] = useState('')
  const [form, setForm] = useState({ venueId: '', title: '', theme: '', description: '', startTime: '', seatPrice: '', reservationType: 'SEATS', maxSeatsPerReservation: '10' })
  const [errors, setErrors] = useState({})
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)

  const [q, setQ] = useState('')
  const [results, setResults] = useState(null)
  const [searchError, setSearchError] = useState('')
  const [searching, setSearching] = useState(false)
  const [tmdbBreak, setTmdbBreak] = useState('15')
  const [showManual, setShowManual] = useState(false)
  const [editingFilm, setEditingFilm] = useState(null)
  const [lineupError, setLineupError] = useState('')

  const apply = (ev) => {
    setEvent(ev)
    setForm({
      venueId: String(ev.venueId ?? ''), title: ev.title, theme: ev.theme ?? '', description: ev.description ?? '',
      startTime: isoToManilaInput(ev.startTime), seatPrice: String(ev.seatPrice ?? ''), reservationType: ev.reservationType,
      maxSeatsPerReservation: String(ev.maxSeatsPerReservation ?? 10),
    })
  }

  useEffect(() => {
    api('/organizer/venues', { token }).then((v) => setVenues(v.filter((x) => x.active))).catch((e) => setLoadError(e.message))
    api('/config').then(setConfig).catch(() => {})
  }, [token])
  useEffect(() => {
    if (isNew) return
    api(`/organizer/events/${id}`, { token }).then(apply).catch((e) => setLoadError(e.message))
  }, [id, token, isNew])

  const set = (e) => setForm((f) => ({ ...f, [e.target.name]: e.target.value }))

  async function save(e) {
    e.preventDefault()
    setErrors({}); setError(''); setNotice('')
    const found = {}
    if (!form.venueId) found.venueId = 'Choose a venue. Add one under Organizer first if the list is empty.'
    if (!form.title.trim()) found.title = 'Enter a title for the marathon.'
    if (!form.startTime) found.startTime = 'Choose the start date and time (Philippine time).'
    if (form.reservationType !== 'ROOMS' && !(Number(form.seatPrice) >= 0 && form.seatPrice !== '')) found.seatPrice = 'Enter the price per seat in pesos, like 250.'
    if (Object.keys(found).length) { setErrors(found); return }
    setBusy(true)
    try {
      const body = {
        venueId: Number(form.venueId), title: form.title.trim(), theme: form.theme.trim(), description: form.description.trim(),
        startTime: manilaInputToIso(form.startTime), seatPrice: Number(form.seatPrice || 0), reservationType: form.reservationType,
        maxSeatsPerReservation: Number(form.maxSeatsPerReservation) || 10,
      }
      if (isNew) {
        const ev = await api('/organizer/events', { method: 'POST', body, token })
        navigate(`/organizer/events/${ev.id}`, { replace: true })
      } else {
        apply(await api(`/organizer/events/${id}`, { method: 'PUT', body, token }))
        setNotice('Marathon details saved. The schedule was recalculated.')
      }
    } catch (err) { setErrors(err.fieldErrors || {}); setError(err.message) } finally { setBusy(false) }
  }

  async function lineup(path, options, message) {
    setLineupError(''); setNotice('')
    try {
      const ev = await api(`/organizer/events/${id}${path}`, { ...options, token })
      setEvent(ev)
      if (message) setNotice(message)
      return ev
    } catch (err) { setLineupError(err.message); throw err }
  }

  async function status(action, label) {
    setError(''); setNotice('')
    try { apply(await api(`/organizer/events/${id}/${action}`, { method: 'POST', token })); setNotice(label) } catch (err) { setError(err.message) }
  }

  async function search(e) {
    e.preventDefault()
    if (!q.trim()) { setSearchError('Type a film title to search.'); return }
    setSearching(true); setSearchError(''); setResults(null)
    try { setResults(await api(`/organizer/tmdb/search?q=${encodeURIComponent(q.trim())}`, { token })) }
    catch (err) { setSearchError(err.status === 503 ? `${err.message} You can add the film manually below.` : err.message); if (err.status === 503) setShowManual(true) }
    finally { setSearching(false) }
  }

  async function addTmdb(r) {
    try {
      await lineup('/films', { method: 'POST', body: { tmdbId: r.tmdbId, breakMinutes: Number(tmdbBreak) || 0 } }, `${r.title} was added to the lineup.`)
      setResults(null); setQ('')
    } catch { /* shown in lineupError */ }
  }

  async function move(index, delta) {
    const ids = event.films.map((f) => f.id)
    const j = index + delta
    if (j < 0 || j >= ids.length) return
    ;[ids[index], ids[j]] = [ids[j], ids[index]]
    try { await lineup('/films/reorder', { method: 'POST', body: { filmIds: ids } }) } catch { /* shown */ }
  }

  if (loadError) return <AppShell title="Marathon"><ErrorBanner>{loadError}</ErrorBanner><Link className="btn btn-ink" to="/organizer">Back to organizer</Link></AppShell>
  if (!isNew && !event) return <AppShell title="Marathon"><Loading>Loading marathon…</Loading></AppShell>

  const locked = event && (event.status === 'CANCELLED' || event.status === 'COMPLETED')

  return (
    <AppShell title={isNew ? 'New marathon' : event.title} wide
      intro={isNew ? 'Start with the basics. You will add the film lineup right after saving.' : undefined}
      actions={<>
        {!isNew && <Link className="btn btn-ink" to={`/organizer/events/${id}/dashboard`}>Dashboard</Link>}
        <Link className="btn btn-ghost-ink" to="/organizer">Back</Link>
      </>}>
      <OkBanner>{notice}</OkBanner>

      {!isNew && (
        <section className="panel status-panel" aria-label="Publishing">
          <div>
            <p>Status: <StatusBadge status={event.status} /></p>
            <p className="muted">
              {event.status === 'DRAFT' && 'Only you can see a draft. Publish it when the lineup and venue are ready.'}
              {event.status === 'PUBLISHED' && 'Moviegoers can see this marathon and reserve seats.'}
              {event.status === 'CANCELLED' && 'This marathon was cancelled. Active reservations were cancelled and paid ones are flagged for manual refund.'}
              {event.status === 'COMPLETED' && 'This marathon is over.'}
            </p>
            {event.refundFlaggedCount > 0 && <p className="banner banner-error" role="status">{event.refundFlaggedCount} paid reservation(s) need a manual refund outside MaraMate.</p>}
          </div>
          <div className="btn-row">
            {event.status === 'DRAFT' && <button type="button" className="btn btn-ink" onClick={() => status('publish', 'Published. Moviegoers can now reserve.')}>Publish</button>}
            {event.status === 'PUBLISHED' && <ConfirmButton className="btn btn-ghost-ink" onConfirm={() => status('unpublish', 'Moved back to draft.')} prompt="Hide this marathon from moviegoers?" yes="Unpublish" no="Keep">Unpublish</ConfirmButton>}
            {!locked && <ConfirmButton className="btn btn-ghost-ink" onConfirm={() => status('cancel', 'Marathon cancelled.')} prompt="Cancel the marathon? Reservations will be cancelled." yes="Cancel marathon" no="Keep">Cancel marathon</ConfirmButton>}
          </div>
        </section>
      )}
      {!isNew && <ErrorBanner>{error}</ErrorBanner>}

      <section className="panel" aria-labelledby="det-h">
        <h2 id="det-h">Marathon details</h2>
        {isNew && <ErrorBanner>{error}</ErrorBanner>}
        <form onSubmit={save} noValidate className="form-grid">
          <Select label="Venue" name="venueId" value={form.venueId} onChange={set} error={errors.venueId} disabled={locked}>
            <option value="">Choose a venue…</option>
            {venues.map((v) => <option key={v.id} value={v.id}>{v.name}</option>)}
          </Select>
          <Field label="Title" name="title" value={form.title} onChange={set} error={errors.title} disabled={locked} />
          <Field label="Theme" name="theme" placeholder="e.g. Studio Ghibli night" value={form.theme} onChange={set} error={errors.theme} disabled={locked} />
          <Field label="Start (Philippine time)" name="startTime" type="datetime-local" value={form.startTime} onChange={set} error={errors.startTime} disabled={locked} />
          <Select label="Reservation type" name="reservationType" value={form.reservationType} onChange={set} error={errors.reservationType} disabled={locked}>
            <option value="SEATS">Individual seats</option><option value="ROOMS">Private rooms</option><option value="BOTH">Seats and private rooms</option>
          </Select>
          <Field label="Price per seat (₱)" name="seatPrice" type="number" min="0" step="0.01" value={form.seatPrice} onChange={set} error={errors.seatPrice} disabled={locked} />
          <Field label="Max seats per reservation" name="maxSeatsPerReservation" type="number" min="1" value={form.maxSeatsPerReservation} onChange={set} error={errors.maxSeatsPerReservation} disabled={locked} />
          <div className="form-span"><TextArea label="Description" name="description" value={form.description} onChange={set} error={errors.description} disabled={locked} /></div>
          <div className="form-actions">
            <button className="btn btn-ink" disabled={busy || locked}>{busy ? 'Saving…' : isNew ? 'Create marathon' : 'Save details'}</button>
          </div>
        </form>
      </section>

      {!isNew && (
        <section className="panel" aria-labelledby="film-h">
          <div className="panel-head">
            <h2 id="film-h">Film lineup</h2>
            <p className="muted">
              {event.films.length} {event.films.length === 1 ? 'film' : 'films'} · total running time <strong>{fmtDuration(event.totalRunningMinutes)}</strong>
              {event.films.length > 0 && <> · ends {fmtTime(event.endTime)}</>} · {money(event.seatPrice)} per seat
            </p>
          </div>
          <ErrorBanner>{lineupError}</ErrorBanner>

          {event.films.length === 0 && <p className="empty-note">No films yet. Search TMDB below or add one manually.</p>}
          <ol className="lineup editor-lineup">
            {event.films.map((f, i) => (
              <li key={f.id} className="lineup-item">
                {f.posterUrl ? <img src={f.posterUrl} alt="" loading="lazy" /> : <span className="poster-empty lineup-poster" aria-hidden="true">No poster</span>}
                <div>
                  <h3>{f.position}. {f.title}</h3>
                  <p className="lineup-time">{fmtTime(f.startTime)} – {fmtTime(f.endTime)} · {fmtDuration(f.runtimeMinutes)}</p>
                  {editingFilm === f.id ? (
                    <FilmForm submitLabel="Save film" onCancel={() => setEditingFilm(null)}
                      initial={{ title: f.title, synopsis: f.synopsis ?? '', posterUrl: f.posterUrl ?? '', runtimeMinutes: String(f.runtimeMinutes), trailerUrl: f.trailerUrl ?? '', breakMinutes: String(f.breakMinutes) }}
                      onSubmit={async (body) => { await lineup(`/films/${f.id}`, { method: 'PUT', body }, 'Film updated.'); setEditingFilm(null) }} />
                  ) : (
                    <div className="film-controls">
                      <BreakEditor film={f} onSave={(m) => lineup(`/films/${f.id}`, { method: 'PUT', body: { breakMinutes: m } }, 'Break updated.').catch(() => {})} />
                      <div className="inline-actions">
                        <button type="button" className="btn btn-ghost-ink btn-sm" onClick={() => move(i, -1)} disabled={i === 0} aria-label={`Move ${f.title} up`}>↑ Up</button>
                        <button type="button" className="btn btn-ghost-ink btn-sm" onClick={() => move(i, 1)} disabled={i === event.films.length - 1} aria-label={`Move ${f.title} down`}>↓ Down</button>
                        <button type="button" className="btn btn-ghost-ink btn-sm" onClick={() => setEditingFilm(f.id)}>Edit details</button>
                        <ConfirmButton onConfirm={() => lineup(`/films/${f.id}`, { method: 'DELETE' }, 'Film removed.').catch(() => {})} prompt={`Remove ${f.title}?`} yes="Remove" no="Keep">Remove</ConfirmButton>
                      </div>
                    </div>
                  )}
                </div>
              </li>
            ))}
          </ol>

          {!locked && (
            <>
              <h3>Add a film from TMDB</h3>
              {config.tmdbEnabled === false && <p className="muted">TMDB search is not set up on this server, so add films manually.</p>}
              <form className="search-row" onSubmit={search} role="search">
                <div className="field">
                  <label htmlFor="tmdb-q">Film title</label>
                  <input id="tmdb-q" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search TMDB, e.g. Spirited Away" />
                </div>
                <div className="field narrow-field">
                  <label htmlFor="tmdb-break">Break after (min)</label>
                  <input id="tmdb-break" type="number" min="0" value={tmdbBreak} onChange={(e) => setTmdbBreak(e.target.value)} />
                </div>
                <button className="btn btn-ink" disabled={searching}>{searching ? 'Searching…' : 'Search'}</button>
              </form>
              <ErrorBanner>{searchError}</ErrorBanner>
              {results && results.length === 0 && <p className="empty-note">No matches. Try another spelling, or add the film manually.</p>}
              {results?.length > 0 && (
                <ul className="tmdb-results" aria-label="TMDB results">
                  {results.map((r) => (
                    <li key={r.tmdbId}>
                      {r.posterUrl ? <img src={r.posterUrl} alt="" loading="lazy" /> : <span className="poster-empty" aria-hidden="true">No poster</span>}
                      <div>
                        <strong>{r.title}</strong> {r.year && <span className="muted">({r.year})</span>}
                        <p className="muted clamp">{r.overview}</p>
                        <button type="button" className="btn btn-ink btn-sm" onClick={() => addTmdb(r)}>Add to lineup</button>
                      </div>
                    </li>
                  ))}
                </ul>
              )}
              <p className="tmdb-note">Film data from TMDB. This product uses the TMDB API but is not endorsed or certified by TMDB.</p>

              <h3>Or add a film manually</h3>
              {showManual
                ? <FilmForm submitLabel="Add film" onCancel={() => setShowManual(false)} onSubmit={async (body) => { await lineup('/films', { method: 'POST', body }, `${body.title} was added to the lineup.`); setShowManual(false) }} />
                : <button type="button" className="btn btn-ghost-ink btn-sm" onClick={() => setShowManual(true)}>Enter film details</button>}
            </>
          )}
        </section>
      )}
    </AppShell>
  )
}
