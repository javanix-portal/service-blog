import { useCallback, useEffect, useRef, useState } from 'react'

export type CopyStatus = 'idle' | 'copied' | 'failed'
const FEEDBACK_MS = 2500

/** Copies text to the clipboard and reports the outcome for a short while (for a `role="status"` message). */
export function useClipboard() {
  const [status, setStatus] = useState<CopyStatus>('idle')
  const timer = useRef<number | undefined>(undefined)
  useEffect(() => () => window.clearTimeout(timer.current), [])
  const copy = useCallback(async (text: string) => {
    let next: CopyStatus = 'copied'
    try {
      if (!navigator.clipboard) throw new Error('no clipboard')
      await navigator.clipboard.writeText(text)
    } catch { next = 'failed' }
    setStatus(next)
    window.clearTimeout(timer.current)
    timer.current = window.setTimeout(() => setStatus('idle'), FEEDBACK_MS)
  }, [])
  return { status, copy }
}
