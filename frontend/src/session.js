// Hardening: session-expiry helpers shared by api.js and SessionWatcher.

// Fired when the server answers 401 to a request that carried a login token.
export const SESSION_EXPIRED_EVENT = 'maramate:session-expired'

export function announceSessionExpired() {
  try { window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT)) } catch { /* no window (tests) */ }
}

// Reads the "exp" claim (seconds) from a JWT and returns it in milliseconds, or null when unreadable.
// Only used to time the automatic logout; the server still verifies every token.
export function tokenExpiresAt(token) {
  try {
    const part = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    const padded = part + '='.repeat((4 - (part.length % 4)) % 4)
    const exp = JSON.parse(atob(padded)).exp
    return typeof exp === 'number' ? exp * 1000 : null
  } catch {
    return null
  }
}
