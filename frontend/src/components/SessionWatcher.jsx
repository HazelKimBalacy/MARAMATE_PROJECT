import { useCallback, useEffect, useRef } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth.jsx'
import { SESSION_EXPIRED_EVENT, tokenExpiresAt } from '../session.js'

const NOTICE = 'Your session has expired. Please log in again.'
const MAX_TIMEOUT = 2 ** 31 - 1 // setTimeout limit (~24.8 days)

// Hardening: logs the user out and sends them to the login page when the token expires,
// either when its "exp" time passes or as soon as the server answers 401 to a signed-in request.
export default function SessionWatcher() {
  const { token, logout } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const tokenRef = useRef(token)
  const whereRef = useRef(location.pathname)

  useEffect(() => {
    tokenRef.current = token
    whereRef.current = location.pathname
  }, [token, location.pathname])

  const expire = useCallback(() => {
    if (!tokenRef.current) return // already logged out: ignore repeated 401s
    tokenRef.current = null
    logout()
    const back = encodeURIComponent(whereRef.current)
    navigate(`/login?continue=${back}`, { replace: true, state: { notice: NOTICE } })
  }, [logout, navigate])

  // Timer based on the token's own expiry time.
  useEffect(() => {
    if (!token) return undefined
    const at = tokenExpiresAt(token)
    if (at == null) return undefined
    const wait = at - Date.now()
    if (wait <= 0) { expire(); return undefined }
    const id = setTimeout(expire, Math.min(wait, MAX_TIMEOUT))
    return () => clearTimeout(id)
  }, [token, expire])

  // Any 401 from the API while signed in (token expired, account suspended, server restarted with a new secret).
  useEffect(() => {
    window.addEventListener(SESSION_EXPIRED_EVENT, expire)
    return () => window.removeEventListener(SESSION_EXPIRED_EVENT, expire)
  }, [expire])

  return null
}
