import { Link } from 'react-router-dom'
import AppShell from '../components/AppShell.jsx'
import { useDocumentTitle } from '../hooks.js'

// Hardening: shown for any URL that matches no route, instead of silently redirecting.
export default function NotFound() {
  useDocumentTitle('Page not found')
  return (
    <AppShell title="Page not found" intro="The page you are looking for does not exist or has moved.">
      <p className="page-status">Check the address, or go back to the marathon list.</p>
      <p><Link className="btn btn-ink" to="/">Browse marathons</Link></p>
    </AppShell>
  )
}
