import { act, fireEvent, render, screen } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { LocaleProvider } from './i18n'
import { TagInput } from './TagInput'

const get = vi.hoisted(() => vi.fn())
vi.mock('./api/client', () => ({ api: { GET: get } }))

const mount = (tags: string[] = []) => render(
  <QueryClientProvider client={new QueryClient()}><LocaleProvider initial="en"><TagInput tags={tags} onChange={() => {}} /></LocaleProvider></QueryClientProvider>)

describe('TagInput suggestions', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    get.mockImplementation(async (_path: string, init: { params: { query: { q: string } } }) => ({
      data: Array.from({ length: 14 }, (_, i) => `${init.params.query.q}${i}`), response: { status: 200 } }))
  })
  afterEach(() => { vi.useRealTimers(); get.mockReset() })

  it('asks the server (debounced, limit 10) and shows at most 10', async () => {
    mount()
    const input = screen.getByRole('combobox')
    fireEvent.focus(input)
    fireEvent.change(input, { target: { value: 'ab' } })
    fireEvent.change(input, { target: { value: 'abc' } })
    await act(async () => { await vi.advanceTimersByTimeAsync(300) })
    const calls = get.mock.calls.filter(([, init]) => init.params.query.q === 'abc')
    expect(calls).toHaveLength(1)
    expect(calls[0]![0]).toBe('/api/v1/me/tags')
    expect(calls[0]![1].params.query.limit).toBe(10)
    expect(get.mock.calls.some(([, init]) => init.params.query.q === 'ab')).toBe(false)
    expect(screen.getAllByRole('option')).toHaveLength(10)
  })
})
