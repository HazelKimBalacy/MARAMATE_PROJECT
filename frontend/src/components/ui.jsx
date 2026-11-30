import { useState } from 'react'
import { STATUS_LABEL } from '../format.js'

export function StatusBadge({ status }) {
  if (!status) return null
  return <span className={`badge badge-${String(status).toLowerCase()}`}>{STATUS_LABEL[status] || status}</span>
}

export function ErrorBanner({ children }) {
  if (!children) return null
  return <p className="banner banner-error" role="alert">{children}</p>
}

export function OkBanner({ children }) {
  if (!children) return null
  return <p className="banner banner-ok" role="status">{children}</p>
}

export function Loading({ children = 'Loading…' }) {
  return <p className="page-status" role="status">{children}</p>
}

// Two-step button: the first click asks "Are you sure?", the second runs the action.
export function ConfirmButton({ onConfirm, children, prompt = 'Are you sure?', yes = 'Yes', no = 'Keep', className = 'btn btn-ghost-ink btn-sm', disabled }) {
  const [asking, setAsking] = useState(false)
  if (!asking) {
    return <button type="button" className={className} disabled={disabled} onClick={() => setAsking(true)}>{children}</button>
  }
  return (
    <span className="confirm-inline" role="alertdialog" aria-label={prompt}>
      <span>{prompt}</span>
      <button type="button" className="btn btn-ink btn-sm" onClick={() => { setAsking(false); onConfirm() }}>{yes}</button>
      <button type="button" className="btn btn-ghost-ink btn-sm" onClick={() => setAsking(false)}>{no}</button>
    </span>
  )
}

export function Select({ label, name, error, children, ...rest }) {
  return (
    <div className={`field${error ? ' field-invalid' : ''}`}>
      <label htmlFor={name}>{label}</label>
      <select id={name} name={name} aria-invalid={error ? 'true' : undefined} aria-describedby={error ? `${name}-err` : undefined} {...rest}>{children}</select>
      {error && <p className="field-error" id={`${name}-err`}>{error}</p>}
    </div>
  )
}

export function TextArea({ label, name, error, ...rest }) {
  return (
    <div className={`field${error ? ' field-invalid' : ''}`}>
      <label htmlFor={name}>{label}</label>
      <textarea id={name} name={name} rows={4} aria-invalid={error ? 'true' : undefined} aria-describedby={error ? `${name}-err` : undefined} {...rest} />
      {error && <p className="field-error" id={`${name}-err`}>{error}</p>}
    </div>
  )
}

export function Countdown({ seconds }) {
  const s = Math.max(0, Math.floor(seconds))
  const mm = String(Math.floor(s / 60)).padStart(2, '0')
  const ss = String(s % 60).padStart(2, '0')
  return <span className={`countdown${s < 300 ? ' countdown-low' : ''}`}>{mm}:{ss}</span>
}
