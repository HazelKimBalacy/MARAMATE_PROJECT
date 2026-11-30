import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import AppShell from '../components/AppShell.jsx'
import { ConfirmButton, Countdown, ErrorBanner, Loading, OkBanner, StatusBadge } from '../components/ui.jsx'
import { api } from '../api.js'
import { useAuth } from '../auth.jsx'
import { useLoad, useNow, useDocumentTitle } from '../hooks.js'
import { fmtDateTime, money } from '../format.js'

export default function MyReservations() {
  useDocumentTitle('My reservations')
  const { token } = useAuth()
  const { data, error, loading, reload } = useLoad(() => api('/reservations', { token }), [token])
  const [actionError, setActionError] = useState('')
  const [notice, setNotice] = useState('')
  const now = useNow()
  const [loadedAt, setLoadedAt] = useState(Date.now())

  useEffect(() => { if (data) setLoadedAt(Date.now()) }, [data])

  // Remaining time counts down from the server's value, so a wrong device clock cannot extend a hold.
  const remaining = (r) => Math.max(0, r.secondsRemaining - Math.floor((now - loadedAt) / 1000))

  // When a hold runs out, reload so the page shows it as expired.
  const anyExpired = data?.some((r) => r.status === 'PENDING_PAYMENT' && remaining(r) === 0)
  useEffect(() => { if (anyExpired) { const t = setTimeout(reload, 1500); return () => clearTimeout(t) } }, [anyExpired, reload])

  async function cancel(r) {
    setActionError(''); setNotice('')
    try {
      await api(`/reservations/${r.id}/cancel`, { method: 'POST', token })
      setNotice(`Reservation ${r.reference} was cancelled and its seats were released.`)
      reload()
    } catch (e) { setActionError(e.message) }
  }

  return (
    <AppShell title="My reservations" intro="Pay within 30 minutes of reserving, or the seats are released for other guests."
      actions={<Link className="btn btn-ink" to="/#lineup">Find a marathon</Link>}>
      <ErrorBanner>{error || actionError}</ErrorBanner>
      <OkBanner>{notice}</OkBanner>
      {loading && !data && <Loading>Loading your reservations…</Loading>}
      {data && data.length === 0 && (
        <p className="empty-note">You have no reservations yet. <Link to="/#lineup">Browse open marathons</Link> to pick your seats.</p>
      )}
      {data && data.length > 0 && (
        <ul className="res-list" aria-label="Reservations">
          {data.map((r) => (
            <li key={r.id} className="res-card">
              <div className="res-main">
                <div className="res-title">
                  <h2><Link to={`/reservations/${r.id}`}>{r.event.title}</Link></h2>
                  <StatusBadge status={r.status} />
                </div>
                <p>{fmtDateTime(r.event.startTime)} · {r.event.venueName}</p>
                <p>{r.room ? `Private room ${r.room.name} (group of ${r.groupSize})` : `Seats ${r.seats.join(', ')}`} · <strong>{money(r.amount)}</strong></p>
                <p className="muted">Reference {r.reference}</p>
                {r.status === 'PENDING_PAYMENT' && (
                  <p className="res-timer" aria-live="off">Time left to pay: <Countdown seconds={remaining(r)} /></p>
                )}
              </div>
              <div className="res-actions">
                {r.status === 'PENDING_PAYMENT' && <Link className="btn btn-ink btn-sm" to={`/reservations/${r.id}`}>Pay now</Link>}
                {r.status === 'CONFIRMED' && <Link className="btn btn-ink btn-sm" to={`/reservations/${r.id}`}>View ticket</Link>}
                {r.status === 'PENDING_PAYMENT' && (
                  <ConfirmButton onConfirm={() => cancel(r)} prompt="Cancel and release these seats?" yes="Yes, cancel" no="Keep it">Cancel</ConfirmButton>
                )}
              </div>
            </li>
          ))}
        </ul>
      )}
    </AppShell>
  )
}
