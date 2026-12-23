import { useSyncExternalStore } from 'react'

export type Theme = 'light' | 'dark'

/** One key for the editor workspace and the public pages, so the choice follows the reader everywhere. */
export const THEME_KEY = 'blog-theme'

const listeners = new Set<() => void>()

/** The saved choice, else the system preference. */
export function readTheme(): Theme {
  try {
    const stored = localStorage.getItem(THEME_KEY)
    if (stored === 'dark' || stored === 'light') return stored
  } catch { /* storage may be blocked */ }
  return typeof window.matchMedia === 'function' && window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
}

let current: Theme = readTheme()

function apply(theme: Theme) {
  document.documentElement.dataset.theme = theme
}
apply(current)

function refresh() {
  const next = readTheme()
  if (next === current) return
  current = next
  apply(next)
  listeners.forEach((listener) => listener())
}

// Another tab changed the choice.
window.addEventListener('storage', (event) => { if (event.key === THEME_KEY) refresh() })

const hasStoredChoice = () => {
  try {
    const stored = localStorage.getItem(THEME_KEY)
    return stored === 'dark' || stored === 'light'
  } catch { return false }
}

/**
 * Follows the system preference while the user has not chosen explicitly (an explicit choice wins). Returns the cleanup.
 * Installed once for the page; exported so tests can observe the behaviour.
 */
export function followSystemTheme(): () => void {
  if (typeof window.matchMedia !== 'function') return () => {}
  const query = window.matchMedia('(prefers-color-scheme: dark)')
  if (typeof query.addEventListener !== 'function') return () => {}
  const onChange = () => { if (!hasStoredChoice()) refresh() }
  query.addEventListener('change', onChange)
  return () => query.removeEventListener('change', onChange)
}
followSystemTheme()

/** Saves an explicit choice; until then the theme keeps following the system preference. */
export function setTheme(theme: Theme) {
  try { localStorage.setItem(THEME_KEY, theme) } catch { /* the choice then lasts for this page only */ }
  current = theme
  apply(theme)
  listeners.forEach((listener) => listener())
}

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => { listeners.delete(listener) }
}

export function useTheme(): Theme {
  return useSyncExternalStore(subscribe, () => current)
}
