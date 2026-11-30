import { useEffect, useMemo, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import AppShell from '../../components/AppShell.jsx'
import SeatPicker from '../../components/SeatPicker.jsx'
import Field from '../../components/Field.jsx'
import { ConfirmButton, ErrorBanner, Loading, OkBanner, Select, StatusBadge } from '../../components/ui.jsx'
import { api } from '../../api.js'
import { useAuth } from '../../auth.jsx'
import { useDocumentTitle } from '../../hooks.js'
import { money } from '../../format.js'

const TYPES = [['CINEMA', 'Cinema'], ['PRIVATE_SCREENING_ROOM', 'Private screening room'], ['CAMPUS', 'Campus']]
const TOOLS = [['REGULAR', 'Regular'], ['PREMIUM', 'Premium'], ['ACCESSIBLE', 'Accessible'], ['UNAVAILABLE', 'Mark unavailable']]

function RoomRow({ venueId, room, token, onChanged }) {
  const [form, setForm] = useState({ name: room?.name ?? '', maxGroupSize: room?.maxGroupSize ?? '', price: room?.price ?? '' })
  const [errors, setErrors] = useState({})
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const set = (e) => setForm((f) => ({ ...f, [e.target.name]: e.target.value }))

  async function save(e) {
    e.preventDefault()
    setErrors({}); setError(''); setBusy(true)
    try {
      const body = { name: form.name.trim(), maxGroupSize: Number(form.maxGroupSize), price: Number(form.price) }
      if (room) await api(`/organizer/venues/${venueId}/rooms/${room.id}`, { method: 'PUT', body, token })
      else {
        await api(`/organizer/venues/${venueId}/rooms`, { method: 'POST', body, token })
        setForm({ name: '', maxGroupSize: '', price: '' })
      }
      onChanged(room ? 'Room saved.' : 'Room added.')
    } catch (err) { setErrors(err.fieldErrors || {}); setError(err.message) } finally { setBusy(false) }
  }
  async function remove() {
    setError('')
    try { await api(`/organizer/venues/${venueId}/rooms/${room.id}`, { method: 'DELETE', token }); onChanged('Room removed.') } catch (err) { setError(err.message) }
  }
  const id = room ? `room-${room.id}` : 'room-new'
  return (
    <form className="inline-form" onSubmit={save} noValidate aria-label={room ? `Room ${room.name}` : 'Add a room'}>
      <Field label="Room name" name={`${id}-name`} value={form.name} onChange={(e) => set({ target: { name: 'name', value: e.target.value } })} error={errors.name} />
      <Field label="Max group size" name={`${id}-max`} type="number" min="1" value={form.maxGroupSize} onChange={(e) => set({ target: { name: 'maxGroupSize', value: e.target.value } })} error={errors.maxGroupSize} />
      <Field label="Price (₱)" name={`${id}-price`} type="number" min="0" step="0.01" value={form.price} onChange={(e) => set({ target: { name: 'price', value: e.target.value } })} error={errors.price} />
      <div className="inline-actions">
        <button className="btn btn-ink btn-sm" disabled={busy}>{room ? 'Save room' : 'Add room'}</button>
        {room && <ConfirmButton onConfirm={remove} prompt="Remove this room?" yes="Remove" no="Keep">Remove</ConfirmButton>}
      </div>
      {error && <p className="field-error inline-error" role="alert">{error}</p>}
    </form>
  )
}

export default function VenueEditor() {
  const { id } = useParams()
  const isNew = !id
  const { token } = useAuth()
  const navigate = useNavigate()
  useDocumentTitle(isNew ? 'New venue' : 'Edit venue')
  const [venue, setVenue] = useState(null)
  const [loadError, setLoadError] = useState('')
  const [form, setForm] = useState({ name: '', address: '', type: 'CINEMA', capacity: '' })
  const [errors, setErrors] = useState({})
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const [layout, setLayout] = useState({ rows: '6', seatsPerRow: '10', defaultType: 'REGULAR' })
  const [layoutErrors, setLayoutErrors] = useState({})
  const [layoutError, setLayoutError] = useState('')
  const [tool, setTool] = useState('PREMIUM')

  const apply = (v) => {
    setVenue(v)
    setForm({ name: v.name, address: v.address, type: v.type, capacity: String(v.capacity) })
    if (v.rows) setLayout((l) => ({ ...l, rows: String(v.rows), seatsPerRow: String(v.seatsPerRow) }))
  }

  const reloadVenue = async (message) => {
    try { apply(await api(`/organizer/venues/${id}`, { token })); if (message) setNotice(message) } catch (e) { setLoadError(e.message) }
  }
  useEffect(() => { if (!isNew) reloadVenue() }, [id, token]) // eslint-disable-line react-hooks/exhaustive-deps

  const set = (e) => setForm((f) => ({ ...f, [e.target.name]: e.target.value }))

  async function saveDetails(e) {
    e.preventDefault()
    setErrors({}); setError(''); setNotice('')
    const found = {}
    if (!form.name.trim()) found.name = 'Enter the venue name.'
    if (!form.address.trim()) found.address = 'Enter the venue address.'
    if (!(Number(form.capacity) > 0)) found.capacity = 'Enter the total capacity, like 60.'
    if (Object.keys(found).length) { setErrors(found); return }
    setBusy(true)
    try {
      const body = { name: form.name.trim(), address: form.address.trim(), type: form.type, capacity: Number(form.capacity) }
      if (isNew) {
        const v = await api('/organizer/venues', { method: 'POST', body, token })
        navigate(`/organizer/venues/${v.id}`, { replace: true })
      } else {
        await api(`/organizer/venues/${id}`, { method: 'PUT', body, token })
        await reloadVenue('Venue details saved.')
      }
    } catch (err) { setErrors(err.fieldErrors || {}); setError(err.message) } finally { setBusy(false) }
  }

  async function generateLayout(e) {
    e.preventDefault()
    setLayoutErrors({}); setLayoutError(''); setNotice('')
    const rows = Number(layout.rows), seatsPerRow = Number(layout.seatsPerRow)
    const found = {}
    if (!Number.isInteger(rows) || rows < 1 || rows > 26) found.rows = 'Use 1 to 26 rows.'
    if (!Number.isInteger(seatsPerRow) || seatsPerRow < 1 || seatsPerRow > 30) found.seatsPerRow = 'Use 1 to 30 seats per row.'
    if (Object.keys(found).length) { setLayoutErrors(found); return }
    try {
      const v = await api(`/organizer/venues/${id}/layout`, { method: 'PUT', body: { rows, seatsPerRow, defaultType: layout.defaultType }, token })
      apply(v)
      setNotice(`Layout created: ${v.rows} rows × ${v.seatsPerRow} seats.`)
    } catch (err) { setLayoutErrors(err.fieldErrors || {}); setLayoutError(err.message) }
  }

  async function paint(seat) {
    setLayoutError(''); setNotice('')
    const body = tool === 'UNAVAILABLE'
      ? { type: seat.type, available: !seat.available }
      : { type: tool, available: true }
    try {
      const updated = await api(`/organizer/venues/${id}/seats/${seat.id}`, { method: 'PUT', body, token })
      setVenue((v) => ({
        ...v,
        grid: v.grid.map((row) => ({ ...row, seats: row.seats.map((s) => (s.id === seat.id ? { ...s, ...updated } : s)) })),
      }))
    } catch (err) { setLayoutError(err.message) }
  }

  async function deactivate() {
    setError('')
    try { await api(`/organizer/venues/${id}`, { method: 'DELETE', token }); await reloadVenue('Venue deactivated. It can no longer be used for new marathons.') } catch (err) { setError(err.message) }
  }

  const gridRows = useMemo(() => venue?.grid?.map((row) => ({
    label: row.label,
    seats: row.seats.map((s) => ({ ...s, state: s.available ? 'AVAILABLE' : 'UNAVAILABLE' })),
  })) ?? [], [venue])

  if (loadError) return <AppShell title="Venue"><ErrorBanner>{loadError}</ErrorBanner><Link className="btn btn-ink" to="/organizer">Back to organizer</Link></AppShell>
  if (!isNew && !venue) return <AppShell title="Venue"><Loading>Loading venue…</Loading></AppShell>

  return (
    <AppShell title={isNew ? 'New venue' : venue.name} intro={isNew ? 'Describe the place first. You can set up its seats and rooms right after saving.' : undefined}
      actions={<Link className="btn btn-ghost-ink" to="/organizer">Back</Link>} wide>
      <OkBanner>{notice}</OkBanner>

      <section className="panel" aria-labelledby="vd-h">
        <div className="panel-head"><h2 id="vd-h">Venue details</h2>{venue && !venue.active && <StatusBadge status="SUSPENDED" />}</div>
        <ErrorBanner>{error}</ErrorBanner>
        <form onSubmit={saveDetails} noValidate className="form-grid">
          <Field label="Venue name" name="name" value={form.name} onChange={set} error={errors.name} />
          <Field label="Address" name="address" value={form.address} onChange={set} error={errors.address} />
          <Select label="Venue type" name="type" value={form.type} onChange={set} error={errors.type}>
            {TYPES.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </Select>
          <Field label="Total capacity" name="capacity" type="number" min="1" value={form.capacity} onChange={set} error={errors.capacity} />
          <div className="form-actions">
            <button className="btn btn-ink" disabled={busy}>{busy ? 'Saving…' : isNew ? 'Create venue' : 'Save details'}</button>
            {!isNew && venue.active && <ConfirmButton onConfirm={deactivate} prompt="Deactivate this venue?" yes="Deactivate" no="Keep">Deactivate venue</ConfirmButton>}
          </div>
        </form>
      </section>

      {!isNew && (
        <>
          <section className="panel" aria-labelledby="ly-h">
            <h2 id="ly-h">Seat layout</h2>
            <p className="muted">Define rows and seats per row. Generating a new layout replaces the current seats, and is blocked once any seat has been reserved.</p>
            <ErrorBanner>{layoutError}</ErrorBanner>
            <form onSubmit={generateLayout} noValidate className="form-grid form-grid-3">
              <Field label="Rows (1–26)" name="rows" type="number" min="1" max="26" value={layout.rows} onChange={(e) => setLayout((l) => ({ ...l, rows: e.target.value }))} error={layoutErrors.rows} />
              <Field label="Seats per row (1–30)" name="seatsPerRow" type="number" min="1" max="30" value={layout.seatsPerRow} onChange={(e) => setLayout((l) => ({ ...l, seatsPerRow: e.target.value }))} error={layoutErrors.seatsPerRow} />
              <Select label="Default seat type" name="defaultType" value={layout.defaultType} onChange={(e) => setLayout((l) => ({ ...l, defaultType: e.target.value }))}>
                <option value="REGULAR">Regular</option><option value="PREMIUM">Premium</option><option value="ACCESSIBLE">Accessible</option>
              </Select>
              <div className="form-actions">
                {venue.seatCount > 0
                  ? <ConfirmButton className="btn btn-ink" onConfirm={() => generateLayout({ preventDefault() {} })} prompt="Replace the current seats?" yes="Replace" no="Keep">Regenerate layout</ConfirmButton>
                  : <button className="btn btn-ink">Generate layout</button>}
              </div>
            </form>

            {venue.seatCount > 0 && (
              <>
                <fieldset className="tool-pick">
                  <legend>Click seats to apply</legend>
                  {TOOLS.map(([v, l]) => (
                    <label key={v} className={tool === v ? 'on' : ''}>
                      <input type="radio" name="tool" value={v} checked={tool === v} onChange={() => setTool(v)} />{l}
                    </label>
                  ))}
                </fieldset>
                <SeatPicker rows={gridRows} editable onToggle={paint} label="Venue seat grid" />
                <p className="muted">{venue.seatCount} seats. Unavailable seats cannot be reserved; click an unavailable seat again with “Mark unavailable” to restore it.</p>
              </>
            )}
          </section>

          <section className="panel" aria-labelledby="rm-h">
            <h2 id="rm-h">Private rooms</h2>
            <p className="muted">Rooms are reserved whole by a group. Set the maximum group size and the price for the marathon.</p>
            {venue.rooms.length === 0 && <p className="empty-note">No rooms yet.</p>}
            {venue.rooms.map((r) => <RoomRow key={r.id} venueId={id} room={r} token={token} onChanged={reloadVenue} />)}
            <h3>Add a room</h3>
            <RoomRow venueId={id} token={token} onChanged={reloadVenue} />
            {venue.rooms.length > 0 && <p className="muted">Current prices: {venue.rooms.map((r) => `${r.name} ${money(r.price)}`).join(' · ')}</p>}
          </section>
        </>
      )}
    </AppShell>
  )
}
