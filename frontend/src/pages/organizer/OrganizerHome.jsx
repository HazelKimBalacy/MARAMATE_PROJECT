import { Link } from 'react-router-dom'
import AppShell from '../../components/AppShell.jsx'
import { ErrorBanner, Loading, StatusBadge } from '../../components/ui.jsx'
import { api } from '../../api.js'
import { useAuth } from '../../auth.jsx'
import { useLoad, useDocumentTitle } from '../../hooks.js'
import { fmtDateTime, fmtDuration, money } from '../../format.js'

export default function OrganizerHome() {
  useDocumentTitle('Organizer')
  const { token } = useAuth()
  const events = useLoad(() => api('/organizer/events', { token }), [token])
  const venues = useLoad(() => api('/organizer/venues', { token }), [token])

  return (
    <AppShell title="Organizer dashboard" intro="Set up venues, build film lineups, publish marathons, and watch reservations come in." wide>
      <section className="panel" aria-labelledby="ev-h">
        <div className="panel-head">
          <h2 id="ev-h">Your marathons</h2>
          <Link className="btn btn-ink btn-sm" to="/organizer/events/new">New marathon</Link>
        </div>
        <ErrorBanner>{events.error}</ErrorBanner>
        {events.loading && !events.data && <Loading>Loading marathons…</Loading>}
        {events.data?.length === 0 && <p className="empty-note">No marathons yet. Add a venue first, then create your first marathon.</p>}
        {events.data?.length > 0 && (
          <div className="table-wrap">
            <table className="data-table">
              <thead><tr><th>Title</th><th>Status</th><th>Starts</th><th>Venue</th><th>Films</th><th>Price</th><th><span className="sr-only">Actions</span></th></tr></thead>
              <tbody>
                {events.data.map((e) => (
                  <tr key={e.id}>
                    <td><Link to={`/organizer/events/${e.id}`}>{e.title}</Link></td>
                    <td><StatusBadge status={e.status} /></td>
                    <td>{fmtDateTime(e.startTime)}</td>
                    <td>{e.venueName}</td>
                    <td>{e.filmCount} · {fmtDuration(e.totalRunningMinutes)}</td>
                    <td>{e.reservationType === 'ROOMS' ? 'Rooms' : money(e.seatPrice)}</td>
                    <td className="row-actions">
                      <Link className="btn btn-ghost-ink btn-sm" to={`/organizer/events/${e.id}`}>Edit</Link>
                      <Link className="btn btn-ink btn-sm" to={`/organizer/events/${e.id}/dashboard`}>Dashboard</Link>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <section className="panel" aria-labelledby="vn-h">
        <div className="panel-head">
          <h2 id="vn-h">Your venues</h2>
          <Link className="btn btn-ink btn-sm" to="/organizer/venues/new">New venue</Link>
        </div>
        <ErrorBanner>{venues.error}</ErrorBanner>
        {venues.loading && !venues.data && <Loading>Loading venues…</Loading>}
        {venues.data?.length === 0 && <p className="empty-note">No venues yet. Add the place where you hold marathons, then set its seat layout.</p>}
        {venues.data?.length > 0 && (
          <ul className="card-list">
            {venues.data.map((v) => (
              <li key={v.id} className="mini-card">
                <h3><Link to={`/organizer/venues/${v.id}`}>{v.name}</Link> {!v.active && <StatusBadge status="SUSPENDED" />}</h3>
                <p>{v.address}</p>
                <p className="muted">{v.seatCount} seats ({v.rows} rows × {v.seatsPerRow}) · {v.roomCount} private rooms · capacity {v.capacity}</p>
                <Link className="btn btn-ghost-ink btn-sm" to={`/organizer/venues/${v.id}`}>Edit venue &amp; seats</Link>
              </li>
            ))}
          </ul>
        )}
      </section>
    </AppShell>
  )
}
