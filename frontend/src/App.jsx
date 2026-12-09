import { Navigate, Route, Routes, useLocation } from 'react-router-dom'
import { useAuth } from './auth.jsx'
import { ROLE_HOME, safeReturnTo } from './format.js'
import Landing from './pages/Landing.jsx'
import Login from './pages/Login.jsx'
import Signup from './pages/Signup.jsx'
import ForgotPassword from './pages/ForgotPassword.jsx'
import ResetPassword from './pages/ResetPassword.jsx'
import Profile from './pages/Profile.jsx'
import ChangePassword from './pages/ChangePassword.jsx'
import EventDetail from './pages/EventDetail.jsx'
import MyReservations from './pages/MyReservations.jsx'
import ReservationDetail from './pages/ReservationDetail.jsx'
import SimulatedPay from './pages/SimulatedPay.jsx'
import CheckIn from './pages/CheckIn.jsx'
import OrganizerHome from './pages/organizer/OrganizerHome.jsx'
import VenueEditor from './pages/organizer/VenueEditor.jsx'
import EventEditor from './pages/organizer/EventEditor.jsx'
import EventDashboard from './pages/organizer/EventDashboard.jsx'
import AdminHome from './pages/admin/AdminHome.jsx'
import NotFound from './pages/NotFound.jsx'

// Needs a login, and optionally one of the given roles. Other roles go to their own home page.
function RequireAuth({ roles, children }) {
  const { token, user, loading } = useAuth()
  if (loading) return <p className="page-status">Loading your account…</p>
  if (!token || !user) return <Navigate to="/login" replace />
  if (roles && !roles.includes(user.role)) return <Navigate to={ROLE_HOME[user.role] || '/'} replace />
  return children
}

// Logged-in users skip the login and signup pages.
function GuestOnly({ children }) {
  const { user, loading } = useAuth()
  const location = useLocation()
  const returnTo = safeReturnTo(new URLSearchParams(location.search).get('continue'))
  if (loading) return <p className="page-status">Checking your account…</p>
  return user ? <Navigate to={returnTo} replace /> : children
}

const guard = (roles, el) => <RequireAuth roles={roles}>{el}</RequireAuth>
const GOER = ['MOVIEGOER']
const ORG = ['ORGANIZER']
const DOOR = ['CHECKIN_STAFF', 'ORGANIZER', 'ADMIN']
const ADMIN = ['ADMIN']

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<Landing />} />
      <Route path="/events/:id" element={<EventDetail />} />
      <Route path="/login" element={<GuestOnly><Login /></GuestOnly>} />
      <Route path="/signup" element={<GuestOnly><Signup /></GuestOnly>} />
      <Route path="/forgot-password" element={<ForgotPassword />} />
      <Route path="/reset-password" element={<ResetPassword />} />
      <Route path="/profile" element={guard(null, <Profile />)} />
      <Route path="/change-password" element={guard(null, <ChangePassword />)} />

      <Route path="/reservations" element={guard(GOER, <MyReservations />)} />
      <Route path="/reservations/:id" element={guard(GOER, <ReservationDetail />)} />
      <Route path="/pay/simulated/:id" element={guard(GOER, <SimulatedPay />)} />

      <Route path="/organizer" element={guard(ORG, <OrganizerHome />)} />
      <Route path="/organizer/venues/new" element={guard(ORG, <VenueEditor />)} />
      <Route path="/organizer/venues/:id" element={guard(ORG, <VenueEditor />)} />
      <Route path="/organizer/events/new" element={guard(ORG, <EventEditor />)} />
      <Route path="/organizer/events/:id" element={guard(ORG, <EventEditor />)} />
      <Route path="/organizer/events/:id/dashboard" element={guard(ORG, <EventDashboard />)} />

      <Route path="/checkin" element={guard(DOOR, <CheckIn />)} />
      <Route path="/admin" element={guard(ADMIN, <AdminHome />)} />
      <Route path="*" element={<NotFound />} />
    </Routes>
  )
}
