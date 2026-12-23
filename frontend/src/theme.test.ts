import { afterEach, describe, expect, it, vi } from 'vitest'

afterEach(() => vi.unstubAllGlobals())

describe('theme', () => {
  it('defaults to the system preference and persists an explicit choice under one key', async () => {
    vi.resetModules()
    vi.stubGlobal('matchMedia', (query: string) => ({ matches: query.includes('dark'), media: query }))
    const theme = await import('./theme')
    expect(theme.readTheme()).toBe('dark')
    expect(document.documentElement.dataset.theme).toBe('dark')
    theme.setTheme('light')
    expect(localStorage.getItem(theme.THEME_KEY)).toBe('light')
    expect(document.documentElement.dataset.theme).toBe('light')
    expect(theme.readTheme()).toBe('light')
  })

  it('follows a system change only while there is no explicit choice, and cleans up', async () => {
    vi.resetModules()
    let dark = false
    const listeners = new Set<() => void>()
    vi.stubGlobal('matchMedia', () => ({
      get matches() { return dark },
      addEventListener: (_: string, listener: () => void) => listeners.add(listener),
      removeEventListener: (_: string, listener: () => void) => listeners.delete(listener),
    }))
    const theme = await import('./theme')
    expect(document.documentElement.dataset.theme).toBe('light')
    dark = true
    listeners.forEach((listener) => listener())
    expect(document.documentElement.dataset.theme).toBe('dark')
    theme.setTheme('light')
    dark = true
    listeners.forEach((listener) => listener())
    expect(document.documentElement.dataset.theme).toBe('light')
    const before = listeners.size
    theme.followSystemTheme()()
    expect(listeners.size).toBe(before)
  })
})
