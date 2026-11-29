import { useEffect, useState } from 'react'
import QRCode from 'qrcode'
import { fmtDateTime } from '../format.js'

function wrapText(ctx, text, maxWidth) {
  const words = String(text).split(' ')
  const lines = []
  let line = ''
  words.forEach((w) => {
    const test = line ? `${line} ${w}` : w
    if (ctx.measureText(test).width > maxWidth && line) { lines.push(line); line = w } else line = test
  })
  if (line) lines.push(line)
  return lines
}

// E-ticket (FR-047) with a PNG download (FR-048). The QR encodes only the random token (NFR-012).
export default function TicketCard({ ticket }) {
  const [qr, setQr] = useState('')
  const [qrError, setQrError] = useState('')

  useEffect(() => {
    let cancelled = false
    QRCode.toDataURL(ticket.qrToken, { width: 280, margin: 1, errorCorrectionLevel: 'M', color: { dark: '#313447', light: '#ffffff' } })
      .then((url) => { if (!cancelled) setQr(url) })
      .catch(() => { if (!cancelled) setQrError('We could not draw the QR code. Reload the page, or show your reference number to staff.') })
    return () => { cancelled = true }
  }, [ticket.qrToken])

  const where = ticket.room ? `Private room: ${ticket.room.name}` : `Seats: ${ticket.seats.join(', ')}`

  async function downloadPng() {
    const canvas = document.createElement('canvas')
    canvas.width = 720
    canvas.height = 1100
    const ctx = canvas.getContext('2d')
    ctx.fillStyle = '#313447'
    ctx.fillRect(0, 0, 720, 1100)
    ctx.fillStyle = '#eae0d7'
    ctx.beginPath()
    ctx.roundRect(40, 40, 640, 1020, 28)
    ctx.fill()
    ctx.fillStyle = '#313447'
    ctx.font = '800 40px system-ui, sans-serif'
    ctx.fillText('MaraMate', 80, 120)
    ctx.font = '700 44px system-ui, sans-serif'
    let y = 200
    wrapText(ctx, ticket.event.title, 560).forEach((l) => { ctx.fillText(l, 80, y); y += 54 })
    ctx.font = '28px system-ui, sans-serif'
    ;[fmtDateTime(ticket.event.startTime), ticket.event.venueName, where, `Guest: ${ticket.guestName}`, `Group of ${ticket.groupSize}`]
      .forEach((t) => { wrapText(ctx, t, 560).forEach((l) => { ctx.fillText(l, 80, y + 20); y += 40 }) })
    if (qr) {
      const img = new Image()
      await new Promise((res, rej) => { img.onload = res; img.onerror = rej; img.src = qr })
      ctx.fillStyle = '#fff'
      ctx.fillRect(160, 620, 400, 400)
      ctx.drawImage(img, 180, 640, 360, 360)
    }
    ctx.font = '600 26px system-ui, sans-serif'
    ctx.fillStyle = '#313447'
    ctx.textAlign = 'center'
    ctx.fillText(`Ref ${ticket.reference}`, 360, 1045)
    canvas.toBlob((blob) => {
      if (!blob) return
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url
      a.download = `maramate-ticket-${ticket.reference}.png`
      document.body.appendChild(a)
      a.click()
      a.remove()
      setTimeout(() => URL.revokeObjectURL(url), 1000)
    }, 'image/png')
  }

  return (
    <article className="ticket" aria-label="E-ticket">
      <header>
        <span className="ticket-brand">MaraMate e-ticket</span>
        <span className={`badge badge-${ticket.status.toLowerCase()}`}>{ticket.status === 'USED' ? 'Already used' : 'Valid'}</span>
      </header>
      <h3>{ticket.event.title}</h3>
      <dl className="ticket-details">
        <div><dt>When</dt><dd>{fmtDateTime(ticket.event.startTime)}</dd></div>
        <div><dt>Where</dt><dd>{ticket.event.venueName}{ticket.event.venueAddress ? `, ${ticket.event.venueAddress}` : ''}</dd></div>
        <div><dt>Guest</dt><dd>{ticket.guestName}</dd></div>
        <div><dt>{ticket.room ? 'Room' : 'Seats'}</dt><dd>{ticket.room ? ticket.room.name : ticket.seats.join(', ')}</dd></div>
        <div><dt>Group size</dt><dd>{ticket.groupSize}</dd></div>
        <div><dt>Reference</dt><dd>{ticket.reference}</dd></div>
      </dl>
      <div className="ticket-qr">
        {qr ? <img src={qr} alt={`QR code for ticket ${ticket.reference}`} width="240" height="240" /> : qrError ? <p className="field-error">{qrError}</p> : <p className="muted">Drawing QR code…</p>}
      </div>
      <p className="muted ticket-hint">Show this code to the check-in staff at the door.</p>
      <button type="button" className="btn btn-ink btn-block" onClick={downloadPng} disabled={!qr}>Download ticket (PNG)</button>
    </article>
  )
}
