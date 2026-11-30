import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import AppShell from '../components/AppShell.jsx'
import TicketCard from '../components/TicketCard.jsx'
import { ConfirmButton, Countdown, ErrorBanner, Loading, OkBanner, StatusBadge } from '../components/ui.jsx'
import { api } from '../api.js'
import { useAuth } from '../auth.jsx'
import { useNow, useDocumentTitle } from '../hooks.js'
import { fmtDateTime, money } from '../format.js'

export default function ReservationDetail() {
  useDocumentTitle('Reservation')
  const { id } = useParams()
  const { token } = useAuth()
  const navigate = useNavigate()
  const [params, setParams] = useSearchParams()
  const returned = params.get('payment')
  const [res, setRes] = useState(null)
  const [ticket, setTicket] = useState(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const [loadedAt, setLoadedAt] = useState(Date.now())
  const now = useNow()
  const syncedRef = useRef(false)

  const apply = useCallback((r) => { setRes(r); setLoadedAt(Date.now()) }, [])

  const load = useCallback(async () => {
    try { apply(await api(`/reservations/${id}`, { token })) } catch (e) { setError(e.message) }
  }, [id, token, apply])

  useEffect(() => { load() }, [load])

  // Coming back from PayMongo: ask the server to verify the payment (it never trusts the URL).
  const sync = useCallback(async () => {
    setError(''); setNotice(''); setBusy(true)
    try {
      const r = await api(`/reservations/${id}/sync-payment`, { method: 'POST', token })
      apply(r)
      setNotice(r.status === 'CONFIRMED'
        ? 'Payment received. Your reservation is confirmed.'
        : 'We have not received your payment yet. Wait a few seconds and check again.')
    } catch (e) { setError(e.message) } finally { setBusy(false) }
  }, [id, token, apply])

  useEffect(() => {
    if (returned === 'success' && !syncedRef.current) {
      syncedRef.current = true
      sync().finally(() => setParams({}, { replace: true }))
    }
    if (returned === 'cancelled' && !syncedRef.current) {
      syncedRef.current = true
      setNotice('Payment was cancelled. Your seats are still held until the timer runs out, so you can try again.')
      setParams({}, { replace: true })
    }
  }, [returned, sync, setParams])

  useEffect(() => {
    if (res?.status !== 'CONFIRMED') { setTicket(null); return }
    let cancelled = false
    api(`/reservations/${id}/ticket`, { token })
      .then((t) => { if (!cancelled) setTicket(t) })
      .catch((e) => { if (!cancelled) setError(e.message) })
    return () => { cancelled = true }
  }, [res?.status, id, token])

  const remaining = res ? Math.max(0, res.secondsRemaining - Math.floor((now - loadedAt) / 1000)) : 0
  const pending = res?.status === 'PENDING_PAYMENT'

  // Reload once when the hold runs out so the page reflects the release.
  useEffect(() => {
    if (pending && remaining === 0) { const t = setTimeout(load, 1500); return () => clearTimeout(t) }
  }, [pending, remaining, load])

  // While waiting on a payment the webhook may confirm it first; poll gently.
  useEffect(() => {
    if (!pending) return
    const t = setInterval(load, 10000)
    return () => clearInterval(t)
  }, [pending, load])

  async function pay() {
    setError(''); setNotice(''); setBusy(true)
    try {
      const out = await api(`/reservations/${id}/pay`, { method: 'POST', token })
      if (out.simulated) navigate(out.checkoutUrl)
      else window.location.assign(out.checkoutUrl)
    } catch (e) { setError(e.message); setBusy(false) }
  }

  async function cancel() {
    setError(''); setBusy(true)
    try {
      apply(await api(`/reservations/${id}/cancel`, { method: 'POST', token }))
      setNotice('Reservation cancelled. Your seats were released.')
    } catch (e) { setError(e.message) } finally { setBusy(false) }
  }

  if (!res) {
    return (
      <AppShell title="Reservation">
        <ErrorBanner>{error}</ErrorBanner>
        {!error && <Loading>Loading reservation…</Loading>}
        {error && <p><Link className="btn btn-ink" to="/reservations">Back to my reservations</Link></p>}
      </AppShell>
    )
  }

  return (
    <AppShell title={res.event.title} intro={`Reservation ${res.reference}`}
      actions={<Link className="btn btn-ghost-ink" to="/reservations">All reservations</Link>}>
      <ErrorBanner>{error}</ErrorBanner>
      <OkBanner>{notice}</OkBanner>

      <div className="detail-grid">
        <section className="panel">
          <div className="res-title"><h2>Summary</h2><StatusBadge status={res.status} /></div>
          <dl className="summary">
            <div><dt>Event</dt><dd>{res.event.title}</dd></div>
            <div><dt>When</dt><dd>{fmtDateTime(res.event.startTime)}</dd></div>
            <div><dt>Venue</dt><dd>{res.event.venueName}</dd></div>
            <div><dt>{res.room ? 'Private room' : 'Seats'}</dt><dd>{res.room ? `${res.room.name} (group of ${res.groupSize})` : res.seats.join(', ')}</dd></div>
            <div><dt>Amount</dt><dd><strong>{money(res.amount)}</strong></dd></div>
            {res.paymentStatus && <div><dt>Payment</dt><dd><StatusBadge status={res.paymentStatus} /></dd></div>}
          </dl>

          {pending && (
            <>
              <p className="res-timer">Time left to pay: <Countdown seconds={remaining} /></p>
              <p className="muted">When the timer reaches zero, your seats are released for other guests.</p>
              <div className="btn-row">
                <button type="button" className="btn btn-ink" onClick={pay} disabled={busy || remaining === 0}>
                  {busy ? 'Please wait…' : res.paymentStatus === 'FAILED' ? 'Try payment again' : `Pay ${money(res.amount)}`}
                </button>
                <button type="button" className="btn btn-ghost-ink" onClick={sync} disabled={busy}>I already paid — check</button>
                <ConfirmButton onConfirm={cancel} prompt="Cancel and release these seats?" yes="Yes, cancel" no="Keep it" disabled={busy}>Cancel reservation</ConfirmButton>
              </div>
              <p className="privacy">You will pay on PayMongo's secure page with GCash, Maya, or a card. MaraMate never sees or stores your card or wallet details. Your name and mobile number are used only for your ticket and SMS updates (Data Privacy Act, RA 10173).</p>
            </>
          )}
          {res.status === 'EXPIRED' && <p className="banner banner-error" role="status">This reservation expired because it was not paid in time. Your seats were released. <Link to={`/events/${res.event.id}`}>Reserve again</Link></p>}
          {res.status === 'CANCELLED' && <p className="banner banner-ok" role="status">This reservation was cancelled.</p>}
        </section>

        {res.status === 'CONFIRMED' && (
          <section className="panel">
            <h2>Your e-ticket</h2>
            {ticket ? <TicketCard ticket={ticket} /> : <Loading>Loading your ticket…</Loading>}
          </section>
        )}
      </div>
    </AppShell>
  )
}
