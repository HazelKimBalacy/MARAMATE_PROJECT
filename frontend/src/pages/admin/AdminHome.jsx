import { useState } from 'react'
import AppShell from '../../components/AppShell.jsx'
import Field from '../../components/Field.jsx'
import { ConfirmButton, ErrorBanner, Loading, OkBanner, StatusBadge } from '../../components/ui.jsx'
import { api } from '../../api.js'
import { useAuth } from '../../auth.jsx'
import { useLoad, useDocumentTitle } from '../../hooks.js'
import { fmtDateTime, money, ROLE_LABEL } from '../../format.js'

const TABS = [['pending', 'Pending organizers'], ['users', 'Users'], ['staff', 'Create check-in staff'], ['payments', 'Payments'], ['sms', 'SMS logs']]

function PendingTab({ token }) {
  const { data, error, loading, reload } = useLoad(() => api('/admin/users?status=PENDING&role=ORGANIZER', { token }), [token])
  const [actionError, setActionError] = useState('')
  const [notice, setNotice] = useState('')
  async function act(u, action, text) {
    setActionError(''); setNotice('')
    try { await api(`/admin/users/${u.id}/${action}`, { method: 'POST', token }); setNotice(`${u.fullName} was ${text}.`); reload() } catch (e) { setActionError(e.message) }
  }
  return (
    <>
      <ErrorBanner>{error || actionError}</ErrorBanner>
      <OkBanner>{notice}</OkBanner>
      {loading && !data && <Loading />}
      {data?.length === 0 && <p className="empty-note">No organizer accounts are waiting for approval.</p>}
      {data?.length > 0 && (
        <div className="table-wrap">
          <table className="data-table">
            <thead><tr><th>Name</th><th>Email</th><th>Mobile</th><th>Signed up</th><th><span className="sr-only">Actions</span></th></tr></thead>
            <tbody>
              {data.map((u) => (
                <tr key={u.id}>
                  <td>{u.fullName}</td><td>{u.email}</td><td>{u.mobileNumber}</td><td>{fmtDateTime(u.createdAt)}</td>
                  <td className="row-actions">
                    <button type="button" className="btn btn-ink btn-sm" onClick={() => act(u, 'approve', 'approved')}>Approve</button>
                    <ConfirmButton onConfirm={() => act(u, 'reject', 'rejected')} prompt="Reject this organizer?" yes="Reject" no="Keep">Reject</ConfirmButton>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  )
}

function UsersTab({ token }) {
  const [status, setStatus] = useState('')
  const { data, error, loading, reload } = useLoad(() => api(`/admin/users${status ? `?status=${status}` : ''}`, { token }), [token, status])
  const [actionError, setActionError] = useState('')
  const [notice, setNotice] = useState('')
  async function act(u, action, text) {
    setActionError(''); setNotice('')
    try { await api(`/admin/users/${u.id}/${action}`, { method: 'POST', token }); setNotice(`${u.fullName} was ${text}.`); reload() } catch (e) { setActionError(e.message) }
  }
  return (
    <>
      <div className="filter-row">
        <div className="field">
          <label htmlFor="u-status">Status</label>
          <select id="u-status" value={status} onChange={(e) => setStatus(e.target.value)}>
            <option value="">All</option>
            {['ACTIVE', 'PENDING', 'SUSPENDED', 'REJECTED'].map((s) => <option key={s} value={s}>{s.toLowerCase()}</option>)}
          </select>
        </div>
      </div>
      <ErrorBanner>{error || actionError}</ErrorBanner>
      <OkBanner>{notice}</OkBanner>
      {loading && !data && <Loading />}
      {data?.length === 0 && <p className="empty-note">No users match this filter.</p>}
      {data?.length > 0 && (
        <div className="table-wrap">
          <table className="data-table">
            <thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Status</th><th><span className="sr-only">Actions</span></th></tr></thead>
            <tbody>
              {data.map((u) => (
                <tr key={u.id}>
                  <td>{u.fullName}</td><td>{u.email}</td><td>{ROLE_LABEL[u.role] || u.role}</td><td><StatusBadge status={u.status} /></td>
                  <td className="row-actions">
                    {u.status === 'ACTIVE' && u.role !== 'ADMIN' && <ConfirmButton onConfirm={() => act(u, 'suspend', 'suspended')} prompt="Suspend this account?" yes="Suspend" no="Keep">Suspend</ConfirmButton>}
                    {u.status === 'SUSPENDED' && <button type="button" className="btn btn-ink btn-sm" onClick={() => act(u, 'reactivate', 'reactivated')}>Reactivate</button>}
                    {u.status === 'PENDING' && <button type="button" className="btn btn-ink btn-sm" onClick={() => act(u, 'approve', 'approved')}>Approve</button>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  )
}

function StaffTab({ token }) {
  const blank = { fullName: '', email: '', mobileNumber: '', password: '' }
  const [form, setForm] = useState(blank)
  const [errors, setErrors] = useState({})
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const set = (e) => setForm((f) => ({ ...f, [e.target.name]: e.target.value }))
  async function submit(e) {
    e.preventDefault()
    setErrors({}); setError(''); setNotice('')
    const found = {}
    if (!form.fullName.trim()) found.fullName = 'Enter the staff member\'s full name.'
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) found.email = 'Enter a valid email address, like name@example.com.'
    if (!/^(09|\+639)\d{9}$/.test(form.mobileNumber.trim())) found.mobileNumber = 'Use a Philippine mobile number, like 09171234567.'
    if (form.password.length < 8) found.password = 'Password must be at least 8 characters.'
    if (Object.keys(found).length) { setErrors(found); return }
    setBusy(true)
    try {
      const u = await api('/admin/staff', { method: 'POST', body: { ...form, fullName: form.fullName.trim(), email: form.email.trim(), mobileNumber: form.mobileNumber.trim() }, token })
      setNotice(`Check-in staff account created for ${u.fullName}. Share the password with them securely.`)
      setForm(blank)
    } catch (err) { setErrors(err.fieldErrors || {}); setError(err.message) } finally { setBusy(false) }
  }
  return (
    <form onSubmit={submit} noValidate className="staff-form">
      <ErrorBanner>{error}</ErrorBanner>
      <OkBanner>{notice}</OkBanner>
      <Field label="Full name" name="fullName" value={form.fullName} onChange={set} error={errors.fullName} />
      <Field label="Email" name="email" type="email" value={form.email} onChange={set} error={errors.email} />
      <Field label="Mobile number" name="mobileNumber" type="tel" placeholder="09171234567" value={form.mobileNumber} onChange={set} error={errors.mobileNumber} />
      <Field label="Temporary password" name="password" type="password" autoComplete="new-password" hint="At least 8 characters." value={form.password} onChange={set} error={errors.password} />
      <button className="btn btn-ink" disabled={busy}>{busy ? 'Creating…' : 'Create staff account'}</button>
    </form>
  )
}

function PaymentsTab({ token }) {
  const { data, error, loading } = useLoad(() => api('/admin/payments', { token }), [token])
  return (
    <>
      <ErrorBanner>{error}</ErrorBanner>
      {loading && !data && <Loading />}
      {data?.length === 0 && <p className="empty-note">No payments recorded yet.</p>}
      {data?.length > 0 && (
        <div className="table-wrap">
          <table className="data-table">
            <thead><tr><th>Reference</th><th>Event</th><th>Guest</th><th>Amount</th><th>Method</th><th>Status</th><th>When</th></tr></thead>
            <tbody>
              {data.map((p) => (
                <tr key={p.id}>
                  <td>{p.reference}</td><td>{p.eventTitle}</td><td>{p.guestName}</td><td>{money(p.amount)}</td><td>{p.method || '—'}</td>
                  <td><StatusBadge status={p.status} />{p.needsReview && <span className="badge badge-failed">Refund review</span>}</td>
                  <td>{fmtDateTime(p.createdAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  )
}

function SmsTab({ token }) {
  const { data, error, loading } = useLoad(() => api('/admin/sms-logs', { token }), [token])
  return (
    <>
      <ErrorBanner>{error}</ErrorBanner>
      {loading && !data && <Loading />}
      {data?.length === 0 && <p className="empty-note">No SMS messages have been sent yet.</p>}
      {data?.length > 0 && (
        <div className="table-wrap">
          <table className="data-table">
            <thead><tr><th>When</th><th>To</th><th>Type</th><th>Status</th><th>Tries</th><th>Message</th></tr></thead>
            <tbody>
              {data.map((s) => (
                <tr key={s.id}>
                  <td>{fmtDateTime(s.createdAt)}</td><td>{s.recipient}</td><td>{s.type}</td>
                  <td><StatusBadge status={s.status} />{s.error && <><br /><small className="muted">{s.error}</small></>}</td>
                  <td>{s.attempts}</td><td className="msg-cell">{s.message}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  )
}

export default function AdminHome() {
  useDocumentTitle('Administration')
  const { token } = useAuth()
  const [tab, setTab] = useState('pending')
  return (
    <AppShell title="Administration" intro="Approve organizers, manage accounts, and keep an eye on payments and SMS." wide>
      <div className="seg seg-wide" role="tablist" aria-label="Admin sections">
        {TABS.map(([key, label]) => (
          <button key={key} type="button" role="tab" id={`tab-${key}`} aria-selected={tab === key} aria-controls="admin-panel" className={tab === key ? 'on' : ''} onClick={() => setTab(key)}>{label}</button>
        ))}
      </div>
      <section className="panel" id="admin-panel" role="tabpanel" aria-labelledby={`tab-${tab}`}>
        {tab === 'pending' && <PendingTab token={token} />}
        {tab === 'users' && <UsersTab token={token} />}
        {tab === 'staff' && <StaffTab token={token} />}
        {tab === 'payments' && <PaymentsTab token={token} />}
        {tab === 'sms' && <SmsTab token={token} />}
      </section>
    </AppShell>
  )
}
