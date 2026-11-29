import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import AppShell from '../components/AppShell.jsx'
import { ErrorBanner } from '../components/ui.jsx'
import { api } from '../api.js'
import { useAuth } from '../auth.jsx'
import { useLoad } from '../hooks.js'
import { money } from '../format.js'

// Only reachable when the backend runs with the simulated payment provider (development).
export default function SimulatedPay() {
  const { id } = useParams()
  const { token } = useAuth()
  const navigate = useNavigate()
  const { data: res, error: loadError } = useLoad(() => api(`/reservations/${id}`, { token }), [id, token])
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function pay() {
    setError(''); setBusy(true)
    try {
      await api(`/reservations/${id}/simulate-payment`, { method: 'POST', token })
      navigate(`/reservations/${id}`, { replace: true })
    } catch (e) {
      setError(e.message.includes('404') ? 'Simulated payments are turned off on this server.' : e.message)
      setBusy(false)
    }
  }

  return (
    <AppShell title="Test mode — simulated payment">
      <section className="panel sim-panel">
        <p className="banner banner-ok" role="note"><strong>Test mode.</strong> This is a simulated payment page. No money moves and no real payment provider is contacted.</p>
        <ErrorBanner>{loadError || error}</ErrorBanner>
        {res && (
          <>
            <p>{res.event.title} · {res.room ? res.room.name : res.seats.join(', ')}</p>
            <p className="reserve-total">{money(res.amount)}</p>
            <div className="btn-row">
              <button type="button" className="btn btn-ink" onClick={pay} disabled={busy || res.status !== 'PENDING_PAYMENT'}>
                {busy ? 'Processing…' : 'Simulate successful payment'}
              </button>
              <Link className="btn btn-ghost-ink" to={`/reservations/${id}`}>Back without paying</Link>
            </div>
            {res.status !== 'PENDING_PAYMENT' && <p className="muted">This reservation is {res.status.toLowerCase().replace('_', ' ')}, so it cannot be paid.</p>}
          </>
        )}
      </section>
    </AppShell>
  )
}
