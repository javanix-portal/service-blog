import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import Workspace from './Workspace'

vi.mock('./CodeMirrorEditor', () => ({ CodeMirrorEditor: () => <div data-testid="editor" /> }))

const renderWorkspace = () => render(
  <QueryClientProvider client={new QueryClient()}><Workspace initialId={null} onPostId={() => {}} onClose={() => {}} /></QueryClientProvider>)

describe('preview pane toggle', () => {
  it('hides and shows the preview and remembers the choice', () => {
    const first = renderWorkspace()
    const toggleButton = () => document.querySelector<HTMLElement>('.toolbar-buttons [aria-pressed]')!
    const toggle = toggleButton()
    expect(toggle.getAttribute('aria-pressed')).toBe('true')
    expect(screen.getByRole('region', { name: /preview/i })).toBeTruthy()
    fireEvent.click(toggle)
    expect(screen.queryByRole('region', { name: /preview/i })).toBeNull()
    expect(toggleButton().getAttribute('aria-pressed')).toBe('false')
    expect(localStorage.getItem('blog.preview')).toBe('hidden')
    first.unmount()
    renderWorkspace()
    expect(screen.queryByRole('region', { name: /preview/i })).toBeNull()
    fireEvent.click(toggleButton())
    expect(screen.getByRole('region', { name: /preview/i })).toBeTruthy()
  })
})
