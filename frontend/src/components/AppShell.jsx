import { Link, NavLink, useNavigate } from 'react-router-dom'
import Logo from './Logo.jsx'
import { useAuth } from '../auth.jsx'
import { ROLE_HOME, ROLE_LABEL } from '../format.js'
import '../styles/auth.css'
import '../styles/landing.css'
import '../styles/app.css'

const NAV = {
  MOVIEGOER: [['/reservations', 'My reservations']],
  ORGANIZER: [['/organizer', 'Organizer'], ['/checkin', 'Check-in']],
  CHECKIN_STAFF: [['/checkin', 'Check-in']],
  ADMIN: [['/admin', 'Admin'], ['/checkin', 'Check-in']],
}

// Header + page frame shared by every signed-in page (and the public event page).
export default function AppShell({ title, intro, actions, wide = false, children }) {
  const { user, logout } = useAuth()
  const navigate = useNavigate()

  function signOut() {
    logout()
    navigate('/', { replace: true })
  }

  return (
    <div className="shell">
      <a className="skip-link" href="#main">Skip to content</a>
      <header className="shell-bar">
        <div className="shell-bar-inner">
          <Logo />
          <nav className="shell-nav" aria-label="Main">
            <Link to="/">Events</Link>
            {user && (NAV[user.role] || []).map(([to, label]) => (
              <NavLink key={to} to={to} end={to === '/organizer'}>{label}</NavLink>
            ))}
            {user ? (
              <>
                <span className="shell-role">{ROLE_LABEL[user.role] || user.role}</span>
                <Link to="/profile">Profile</Link>
                <button type="button" className="btn btn-cream btn-sm" onClick={signOut}>Log out</button>
              </>
            ) : (
              <>
                <Link to="/login">Log in</Link>
                <Link to="/signup" className="btn btn-cream btn-sm">Sign up</Link>
              </>
            )}
          </nav>
        </div>
      </header>
      <main id="main" className={`shell-main${wide ? ' shell-wide' : ''}`}>
        {(title || actions) && (
          <div className="page-head">
            <div>
              {title && <h1>{title}</h1>}
              {intro && <p className="muted">{intro}</p>}
            </div>
            {actions && <div className="page-actions">{actions}</div>}
          </div>
        )}
        {children}
      </main>
    </div>
  )
}

export { ROLE_HOME }
