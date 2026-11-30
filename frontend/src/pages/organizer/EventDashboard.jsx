import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import AppShell from '../../components/AppShell.jsx'
import { ErrorBanner, Loading, StatusBadge } from '../../components/ui.jsx'
import { api, download } from '../../api.js'
import { useAuth } from '../../auth.jsx'
import { useDocumentTitle } from '../../hooks.js'
import { fmtDateTime, money } from '../../format.js'

const STATUSES = ['PENDING_PAYMENT', 'CONFIRMED', 'CANCELLED', 'EXPIRED']

function Bar({ value, total, label }) {
  const pct = total > 0 ? Math.min(100, Math.round((value / total) * 100)) : 0
  return (
    <div className="bar-row">
      <div className="bar-label"><span>{label}</span><strong>{value} / {total}</strong></div>
      <div className="bar" role="img" aria-label={`${label}: ${value} of ${total}`}><i style={{ width: `${pct}%` }} /></div>
    </div>
  )
}

export default function EventDashboard() {
  const { id } = useParams()
  const { token } = useAuth()
  useDocumentTitle('Marathon dashboard')
  const [filters, setFilters] = useState({ status: '', q: '' })
  const [applied, setApplied] = useState(filters)
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const [exportError, setExportError] = useState('')
  const [exporting, setExporting] = useState(false)

  useEffect(() => { const t = setTimeout(() => setApplied(filters), 300); return () => clearTimeout(t) }, [filters])

  useEffect(() => {
    let cancelled = false
    const params = new URLSearchParams()
    if (applied.status) params.set('status', applied.status)
    if (applied.q.trim()) params.set('q', applied.q.trim())
    const qs = params.toString()
    api(`/organizer/events/${id}/dashboard${qs ? `?${qs}` : ''}`, { token })
      .then((d) => { if (!cancelled) { setData(d); setError('') } })
      .catch((e) => { if (!cancelled) setError(e.message) })
    return () => { cancelled = true }
  }, [id, token, applied])

  async function exportCsv() {
    setExportError(''); setExporting(true)
    try { await download(`/organizer/events/${id}/export`, `marathon-${id}-reservations.csv`, token) }
    catch (e) { setExportError(e.message) } finally { setExporting(false) }
  }

  if (!data) {
    return (
      <AppShell title="Marathon dashboard">
        <ErrorBanner>{error}</ErrorBanner>
        {!error && <Loading>Loading dashboard…</Loading>}
        <Link className="btn btn-ink" to="/organizer">Back to organizer</Link>
      </AppShell>
    )
  }

  const { event, capacity, reservationsByStatus: byStatus } = data

  return (
    <AppShell title={event.title} intro={fmtDateTime(event.startTime)} wide
      actions={<>
        <button type="button" className="btn btn-ink" onClick={exportCsv} disabled={exporting}>{exporting ? 'Preparing…' : 'Export CSV'}</button>
        <Link className="btn btn-ghost-ink" to={`/organizer/events/${id}`}>Edit marathon</Link>
      </>}>
      <ErrorBanner>{error || exportError}</ErrorBanner>
      <p><StatusBadge status={event.status} /></p>

      <div className="stat-grid">
        <div className="stat"><span>Revenue (paid)</span><strong>{money(data.revenue)}</strong></div>
        <div className="stat"><span>Confirmed reservations</span><strong>{byStatus.CONFIRMED ?? 0}</strong></div>
        <div className="stat"><span>Checked in</span><strong>{data.checkedIn} / {data.confirmedGuests}</strong></div>
        <div className="stat"><span>No-shows</span><strong>{data.noShows}</strong><small>Confirmed guests who have not checked in</small></div>
      </div>

      <div className="detail-grid">
        <section className="panel" aria-labelledby="cap-h">
          <h2 id="cap-h">Capacity</h2>
          <Bar label="Seats reserved" value={capacity.seatsReserved} total={capacity.seatsTotal} />
          <Bar label="Rooms reserved" value={capacity.roomsReserved} total={capacity.roomsTotal} />
        </section>
        <section className="panel" aria-labelledby="st-h">
          <h2 id="st-h">Reservations by status</h2>
          <ul className="status-counts">
            {STATUSES.map((s) => <li key={s}><StatusBadge status={s} /><strong>{byStatus[s] ?? 0}</strong></li>)}
          </ul>
        </section>
      </div>

      <section className="panel" aria-labelledby="pay-h">
        <h2 id="pay-h">Payments</h2>
        {data.payments.length === 0 ? <p className="empty-note">No payments yet.</p> : (
          <div className="table-wrap">
            <table className="data-table">
              <thead><tr><th>Reference</th><th>Guest</th><th>Amount</th><th>Method</th><th>Status</th><th>Paid</th></tr></thead>
              <tbody>
                {data.payments.map((p) => (
                  <tr key={p.id}>
                    <td>{p.reference}</td><td>{p.guestName}</td><td>{money(p.amount)}</td><td>{p.method || '—'}</td>
                    <td><StatusBadge status={p.status} />{p.needsReview && <span className="badge badge-failed" title="Paid after the hold expired and the seats were gone">Refund review</span>}</td>
                    <td>{p.paidAt ? fmtDateTime(p.paidAt) : '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <section className="panel" aria-labelledby="rs-h">
        <h2 id="rs-h">Reservations</h2>
        <div className="filter-row">
          <div className="field">
            <label htmlFor="f-status">Status</label>
            <select id="f-status" value={filters.status} onChange={(e) => setFilters((f) => ({ ...f, status: e.target.value }))}>
              <option value="">All statuses</option>
              {STATUSES.map((s) => <option key={s} value={s}>{s.replace('_', ' ').toLowerCase()}</option>)}
            </select>
          </div>
          <div className="field">
            <label htmlFor="f-q">Search guest</label>
            <input id="f-q" type="search" placeholder="Guest name" value={filters.q} onChange={(e) => setFilters((f) => ({ ...f, q: e.target.value }))} />
          </div>
        </div>
        {data.reservations.length === 0 ? <p className="empty-note" role="status">No reservations match.</p> : (
          <div className="table-wrap">
            <table className="data-table">
              <thead><tr><th>Reference</th><th>Guest</th><th>Contact</th><th>Status</th><th>Seats / room</th><th>Group</th><th>Amount</th></tr></thead>
              <tbody>
                {data.reservations.map((r) => (
                  <tr key={r.id}>
                    <td>{r.reference}</td><td>{r.guestName}</td>
                    <td>{r.guestEmail}<br />{r.guestMobile}</td>
                    <td><StatusBadge status={r.status} /></td>
                    <td>{r.room ? r.room.name ?? r.room : r.seats.join(', ')}</td>
                    <td>{r.groupSize}</td><td>{money(r.amount)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </AppShell>
  )
}
