import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { LocaleProvider } from './i18n'
import { MarkdownHelp } from './MarkdownHelp'

const open = () => {
  render(<LocaleProvider initial="en"><main><MarkdownHelp /></main></LocaleProvider>)
  const button = screen.getByRole('button', { name: /Markdown help/ })
  button.focus()
  fireEvent.click(button)
}

describe('MarkdownHelp', () => {
  it('closes on Escape while focus is in the dialog', () => {
    open()
    expect(screen.getByRole('dialog', { name: 'Markdown help' })).toBeTruthy()
    fireEvent.keyDown(document.activeElement ?? document.body, { key: 'Escape' })
    expect(screen.queryByRole('dialog')).toBeNull()
  })
  it('closes on Escape even when focus is not inside the dialog', () => {
    open()
    ;(document.activeElement as HTMLElement | null)?.blur()
    fireEvent.keyDown(document.body, { key: 'Escape' })
    expect(screen.queryByRole('dialog')).toBeNull()
  })
  it('returns focus to the opener', () => {
    open()
    fireEvent.keyDown(document.activeElement ?? document.body, { key: 'Escape' })
    expect(document.activeElement).toBe(screen.getByRole('button', { name: /Markdown help/ }))
  })
})
