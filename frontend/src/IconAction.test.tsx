import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/react'
import { IconAction } from './IconAction'

describe('IconAction', () => {
  it('shows a visible text next to the icon and keeps the accessible name', () => {
    render(<IconAction label="Save" text="Save" onClick={() => {}}><svg /></IconAction>)
    const button = screen.getByRole('button', { name: 'Save' })
    expect(button.classList.contains('has-text')).toBe(true)
    expect(button.querySelector('.icon-action-text')?.textContent).toBe('Save')
  })

  it('ignores clicks but stays focusable when aria-disabled', () => {
    const onClick = vi.fn()
    render(<IconAction label="Copy" tip="Why not" ariaDisabled onClick={onClick}><svg /></IconAction>)
    const button = screen.getByRole('button', { name: 'Copy' })
    expect(button.getAttribute('aria-disabled')).toBe('true')
    expect((button as HTMLButtonElement).disabled).toBe(false)
    fireEvent.click(button)
    expect(onClick).not.toHaveBeenCalled()
  })

  it('dismisses the tooltip with Escape while hovered or focused, and restores it afterwards', () => {
    render(<IconAction label="Tip" onClick={() => {}}><svg /></IconAction>)
    const button = screen.getByRole('button', { name: 'Tip' })
    fireEvent.focus(button)
    expect(button.hasAttribute('data-tip-hidden')).toBe(false)
    fireEvent.keyDown(document, { key: 'Escape' })
    expect(button.hasAttribute('data-tip-hidden')).toBe(true)
    fireEvent.blur(button)
    expect(button.hasAttribute('data-tip-hidden')).toBe(false)
  })
})
