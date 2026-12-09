import { announceSessionExpired } from './session.js'

// Small fetch wrapper. Errors carry the API's { message, fieldErrors } shape.
export class ApiError extends Error {
  constructor(message, status, fieldErrors = {}) {
    super(message)
    this.status = status
    this.fieldErrors = fieldErrors
  }
}

export async function api(path, { method = 'GET', body, token } = {}) {
  let res
  try {
    res = await fetch(`/api${path}`, {
      method,
      headers: {
        ...(body ? { 'Content-Type': 'application/json' } : {}),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      body: body ? JSON.stringify(body) : undefined,
    })
  } catch {
    throw new ApiError('Cannot reach the MaraMate server. Check that the backend is running on port 8080.', 0)
  }

  const text = await res.text().catch(() => '')
  let data = null
  if (text) {
    try {
      data = JSON.parse(text)
    } catch {
      data = null
    }
  }
  if (!res.ok) {
    // Hardening: a 401 on a signed-in request means the session is over; SessionWatcher logs out.
    if (res.status === 401 && token) announceSessionExpired()
    const fallback = text?.trim()
      ? `Server error (${res.status}): ${text.trim()}`
      : `Server error (${res.status}).`
    throw new ApiError(data?.message || fallback, res.status, data?.fieldErrors || {})
  }
  return data
}

// Downloads a file that needs the login token (a plain link cannot send the Authorization header).
export async function download(path, filename, token) {
  let res
  try {
    res = await fetch(`/api${path}`, { headers: { Authorization: `Bearer ${token}` } })
  } catch {
    throw new ApiError('Cannot reach the MaraMate server. Check that the backend is running on port 8080.', 0)
  }
  if (!res.ok) {
    let message = `Download failed (${res.status}).`
    try { message = (await res.json()).message || message } catch { /* not JSON */ }
    throw new ApiError(message, res.status)
  }
  const url = URL.createObjectURL(await res.blob())
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  document.body.appendChild(a)
  a.click()
  a.remove()
  URL.revokeObjectURL(url)
}
