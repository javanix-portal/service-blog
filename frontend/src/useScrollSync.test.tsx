import { describe, expect, it } from 'vitest'
import { act, renderHook } from '@testing-library/react'
import { usePreviewVisibility } from './useScrollSync'

describe('usePreviewVisibility', () => {
  it('toggles, remembers the choice and restores it', () => {
    const first = renderHook(() => usePreviewVisibility())
    expect(first.result.current.previewShown).toBe(true)
    act(() => first.result.current.togglePreview())
    expect(first.result.current.previewShown).toBe(false)
    expect(localStorage.getItem('blog.preview')).toBe('hidden')
    first.unmount()
    expect(renderHook(() => usePreviewVisibility()).result.current.previewShown).toBe(false)
  })
})
