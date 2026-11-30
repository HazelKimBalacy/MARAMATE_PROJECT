// Shared formatting helpers. The whole system shows Philippine Standard Time (NFR-029).
const TZ = 'Asia/Manila'

export const money = (n) => `₱${Number(n || 0).toLocaleString('en-PH', { minimumFractionDigits: 0, maximumFractionDigits: 2 })}`

export function fmtDateTime(iso) {
  if (!iso) return ''
  return new Date(iso).toLocaleString('en-PH', {
    timeZone: TZ, weekday: 'short', month: 'short', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit',
  })
}
export function fmtDate(iso) {
  if (!iso) return ''
  return new Date(iso).toLocaleDateString('en-PH', { timeZone: TZ, weekday: 'short', month: 'short', day: 'numeric', year: 'numeric' })
}
export function fmtTime(iso) {
  if (!iso) return ''
  return new Date(iso).toLocaleTimeString('en-PH', { timeZone: TZ, hour: 'numeric', minute: '2-digit' })
}
export function fmtDuration(minutes) {
  const m = Math.max(0, Math.round(Number(minutes) || 0))
  const h = Math.floor(m / 60)
  const r = m % 60
  if (!h) return `${r} min`
  return r ? `${h}h ${r}m` : `${h}h`
}

// <input type="datetime-local"> holds a Manila wall-clock time; the API wants a UTC instant.
export function manilaInputToIso(value) {
  if (!value) return null
  return new Date(`${value}:00+08:00`).toISOString()
}
export function isoToManilaInput(iso) {
  if (!iso) return ''
  const shifted = new Date(new Date(iso).getTime() + 8 * 3600_000)
  return shifted.toISOString().slice(0, 16)
}
export function manilaToday() {
  return new Date(Date.now() + 8 * 3600_000).toISOString().slice(0, 10)
}

// Only allow in-app return paths from ?continue= (blocks open redirects).
export function safeContinue(value, fallback = '/dashboard') {
  return value && value.startsWith('/') && !value.startsWith('//') ? value : fallback
}

export const ROLE_LABEL = { MOVIEGOER: 'Moviegoer', ORGANIZER: 'Organizer', CHECKIN_STAFF: 'Check-in staff', ADMIN: 'Administrator' }
export const ROLE_HOME = { MOVIEGOER: '/reservations', ORGANIZER: '/organizer', CHECKIN_STAFF: '/checkin', ADMIN: '/admin' }
export const STATUS_LABEL = {
  PENDING_PAYMENT: 'Awaiting payment', CONFIRMED: 'Confirmed', CANCELLED: 'Cancelled', EXPIRED: 'Expired',
  DRAFT: 'Draft', PUBLISHED: 'Published', COMPLETED: 'Completed',
  PENDING: 'Pending', PAID: 'Paid', FAILED: 'Failed', ACTIVE: 'Active', SUSPENDED: 'Suspended', REJECTED: 'Rejected',
  VALID: 'Valid', USED: 'Used', QUEUED: 'Queued', SENT: 'Sent',
}

// Only same-site event pages may be used as a post-login destination (blocks open redirects).
export function safeReturnTo(value) {
  return typeof value === 'string' && /^\/events\/\d+$/.test(value) ? value : '/'
}
