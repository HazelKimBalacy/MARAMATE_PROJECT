import { useCallback, useEffect, useRef, useState } from 'react'
import { Html5Qrcode } from 'html5-qrcode'
import AppShell from '../components/AppShell.jsx'
import { ErrorBanner, Loading } from '../components/ui.jsx'
import { api } from '../api.js'
import { useAuth } from '../auth.jsx'
import { useLoad, useDocumentTitle } from '../hooks.js'
import { fmtDateTime } from '../format.js'

const READER_ID = 'qr-reader'
const RESULT_TEXT = { VALID: 'Valid ticket', ALREADY_USED: 'Already used', INVALID: 'Invalid ticket' }

function cameraMessage(err) {
  const name = err?.name || ''
  const text = String(err?.message || err || '')
  if (!window.isSecureContext) return 'The camera only works on a secure (HTTPS) page. Open MaraMate over HTTPS, or enter the ticket code manually.'
  if (name === 'NotAllowedError' || /permission|denied/i.test(text)) return 'Camera permission was denied. Allow camera access for this site in your browser settings, then press Start camera again. You can also enter the ticket code manually.'
  if (name === 'NotFoundError' || /no camera|not found|requested device/i.test(text)) return 'No camera was found on this device. Enter the ticket code manually instead.'
  if (name === 'NotReadableError') return 'The camera is being used by another app. Close it and press Start camera again.'
  return 'The camera could not start. Press Start camera to retry, or enter the ticket code manually.'
}

export default function CheckIn() {
  useDocumentTitle('Check-in')
  const { token } = useAuth()
  const events = useLoad(() => api('/checkin/events', { token }), [token])
  const [eventId, setEventId] = useState('')
  const [stats, setStats] = useState(null)
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  const [cameraError, setCameraError] = useState('')
  const [scanning, setScanning] = useState(false)
  const [manual, setManual] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const scannerRef = useRef(null)
  const lastRef = useRef({ token: '', at: 0 })
  const busyRef = useRef(false)
  const eventIdRef = useRef('')
  eventIdRef.current = eventId

  useEffect(() => {
    if (!eventId && events.data?.length) setEventId(String(events.data[0].id))
  }, [events.data, eventId])

  // Live count of checked-in vs confirmed guests (FR-052).
  useEffect(() => {
    if (!eventId) { setStats(null); return }
    let cancelled = false
    const pull = () => api(`/checkin/events/${eventId}/stats`, { token }).then((s) => !cancelled && setStats(s)).catch(() => {})
    pull()
    const t = setInterval(pull, 8000)
    return () => { cancelled = true; clearInterval(t) }
  }, [eventId, token])

  const submitToken = useCallback(async (value) => {
    const code = value.trim()
    if (!code || !eventIdRef.current || busyRef.current) return
    busyRef.current = true
    setSubmitting(true); setError('')
    try {
      const r = await api('/checkin/scan', { method: 'POST', body: { eventId: Number(eventIdRef.current), token: code }, token })
      setResult(r)
      setStats({ checkedIn: r.checkedIn, confirmedGuests: r.confirmedGuests })
    } catch (e) { setError(e.message) } finally { busyRef.current = false; setSubmitting(false) }
  }, [token])

  const stopCamera = useCallback(async () => {
    const s = scannerRef.current
    scannerRef.current = null
    setScanning(false)
    if (s) {
      try { if (s.isScanning) await s.stop() } catch { /* already stopped */ }
      try { s.clear() } catch { /* nothing to clear */ }
    }
  }, [])

  useEffect(() => () => { stopCamera() }, [stopCamera])

  async function startCamera() {
    setCameraError(''); setError('')
    if (!eventId) { setCameraError('Choose an event first.'); return }
    if (!window.isSecureContext || !navigator.mediaDevices?.getUserMedia) { setCameraError(cameraMessage()); return }
    setScanning(true)
    await new Promise((r) => setTimeout(r, 0)) // let the reader element render
    try {
      const scanner = new Html5Qrcode(READER_ID)
      scannerRef.current = scanner
      await scanner.start(
        { facingMode: 'environment' },
        { fps: 10, qrbox: { width: 240, height: 240 } },
        (text) => {
          const now = Date.now()
          // The camera decodes the same code many times per second; ignore repeats for 4 s.
          if (text === lastRef.current.token && now - lastRef.current.at < 4000) return
          lastRef.current = { token: text, at: now }
          submitToken(text)
        },
        () => {},
      )
    } catch (e) {
      scannerRef.current = null
      setScanning(false)
      setCameraError(cameraMessage(e))
    }
  }

  function submitManual(e) {
    e.preventDefault()
    if (!manual.trim()) { setError('Type or paste the ticket code first.'); return }
    submitToken(manual).then(() => setManual(''))
  }

  const selected = events.data?.find((e) => String(e.id) === eventId)

  return (
    <AppShell title="Check-in" intro="Pick the marathon, then scan each guest's QR ticket at the door.">
      <ErrorBanner>{events.error}</ErrorBanner>
      {events.loading && !events.data && <Loading>Loading events…</Loading>}
      {events.data?.length === 0 && <p className="empty-note">There are no published marathons to check in right now.</p>}

      {events.data?.length > 0 && (
        <>
          <section className="panel">
            <div className="checkin-top">
              <div className="field">
                <label htmlFor="ci-event">Event</label>
                <select id="ci-event" value={eventId} onChange={(e) => { setEventId(e.target.value); setResult(null) }}>
                  {events.data.map((e) => <option key={e.id} value={e.id}>{e.title} — {fmtDateTime(e.startTime)}</option>)}
                </select>
              </div>
              <div className="count-box" aria-live="polite">
                <span>Checked in</span>
                <strong>{stats ? stats.checkedIn : selected?.checkedIn ?? 0} / {stats ? stats.confirmedGuests : selected?.confirmedGuests ?? 0}</strong>
              </div>
            </div>

            <div className="scanner">
              {scanning ? <div id={READER_ID} className="reader" /> : <div className="reader reader-off"><p>Camera is off</p></div>}
              <div className="btn-row">
                {scanning
                  ? <button type="button" className="btn btn-ghost-ink" onClick={stopCamera}>Stop camera</button>
                  : <button type="button" className="btn btn-ink" onClick={startCamera}>Start camera</button>}
              </div>
              <ErrorBanner>{cameraError}</ErrorBanner>
            </div>

            <form className="manual-row" onSubmit={submitManual} noValidate>
              <div className="field">
                <label htmlFor="ci-manual">Or enter the ticket code</label>
                <input id="ci-manual" value={manual} onChange={(e) => setManual(e.target.value)} autoComplete="off" autoCapitalize="off" spellCheck="false" />
              </div>
              <button className="btn btn-ink" disabled={submitting}>Check ticket</button>
            </form>
            <ErrorBanner>{error}</ErrorBanner>
          </section>

          <section aria-live="assertive" className="result-wrap">
            {submitting && <p className="page-status" role="status">Checking ticket…</p>}
            {result && !submitting && (
              <div className={`scan-result scan-${result.result.toLowerCase()}`} role="status">
                <p className="scan-big">{RESULT_TEXT[result.result] || result.result}</p>
                <p>{result.message}</p>
                {result.result !== 'INVALID' && (
                  <dl>
                    <div><dt>Guest</dt><dd>{result.guestName}</dd></div>
                    <div><dt>{result.room ? 'Room' : 'Seats'}</dt><dd>{result.room ? (result.room.name ?? result.room) : (result.seats || []).join(', ')}</dd></div>
                    <div><dt>Group size</dt><dd>{result.groupSize}</dd></div>
                    {result.result === 'ALREADY_USED' && result.usedAt && <div><dt>Used at</dt><dd>{fmtDateTime(result.usedAt)}</dd></div>}
                  </dl>
                )}
                <button type="button" className="btn btn-ghost-ink btn-sm" onClick={() => setResult(null)}>Clear</button>
              </div>
            )}
          </section>
        </>
      )}
    </AppShell>
  )
}
