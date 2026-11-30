import { useCallback, useEffect, useRef, useState } from 'react'

// Loads data with an async function; exposes reload() and setData() for optimistic updates.
export function useLoad(fn, deps = []) {
  const [state, setState] = useState({ data: null, error: '', loading: true })
  const fnRef = useRef(fn)
  fnRef.current = fn
  const [tick, setTick] = useState(0)

  useEffect(() => {
    let cancelled = false
    setState((s) => ({ ...s, loading: true, error: '' }))
    Promise.resolve()
      .then(() => fnRef.current())
      .then((data) => { if (!cancelled) setState({ data, error: '', loading: false }) })
      .catch((e) => { if (!cancelled) setState((s) => ({ data: s.data, error: e.message, loading: false })) })
    return () => { cancelled = true }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, tick])

  const reload = useCallback(() => setTick((t) => t + 1), [])
  const setData = useCallback((data) => setState((s) => ({ ...s, data })), [])
  return { ...state, reload, setData }
}

// Ticks once per second so countdowns stay live.
export function useNow(intervalMs = 1000) {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const id = setInterval(() => setNow(Date.now()), intervalMs)
    return () => clearInterval(id)
  }, [intervalMs])
  return now
}

export function useDocumentTitle(title) {
  useEffect(() => {
    const previous = document.title
    document.title = title ? `${title} · MaraMate` : 'MaraMate'
    return () => { document.title = previous }
  }, [title])
}
