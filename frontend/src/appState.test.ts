import { describe, expect, it, vi } from 'vitest'
import { mayDiscardEdits, setUnsavedChecker } from './appState'

describe('mayDiscardEdits', () => {
  it('does not ask when nothing is unsaved', () => {
    const ask = vi.fn(() => false)
    expect(mayDiscardEdits('sure?', ask)).toBe(true)
    expect(ask).not.toHaveBeenCalled()
  })
  it('asks when edits are unsaved and follows the answer', () => {
    const release = setUnsavedChecker(() => true)
    expect(mayDiscardEdits('sure?', () => false)).toBe(false)
    expect(mayDiscardEdits('sure?', () => true)).toBe(true)
    release()
    expect(mayDiscardEdits('sure?', () => false)).toBe(true)
  })
})
