import { useCallback, useEffect, useRef, useState } from 'react'
import type { EditorView } from '@codemirror/view'
import { editorScrollTopForLine, editorTopLine } from './editorScroll'
import { lineToTop, normalizeAnchors, topToLine, type Anchor } from './scrollSync'

const PREVIEW_KEY = 'blog.preview'
const MOBILE_QUERY = '(max-width: 760px)'

function readPreviewVisible() {
  try { return localStorage.getItem(PREVIEW_KEY) !== 'hidden' } catch { return true }
}

function useMobileLayout() {
  const [mobile, setMobile] = useState(() => typeof window.matchMedia === 'function' && window.matchMedia(MOBILE_QUERY).matches)
  useEffect(() => {
    if (typeof window.matchMedia !== 'function') return
    const query = window.matchMedia(MOBILE_QUERY)
    const update = () => setMobile(query.matches)
    query.addEventListener('change', update)
    return () => query.removeEventListener('change', update)
  }, [])
  return mobile
}

/** Whether the preview pane is shown: a remembered desktop choice; the single-pane mobile layout always keeps it available. */
export function usePreviewVisibility() {
  const [previewVisible, setPreviewVisible] = useState(readPreviewVisible)
  const mobileLayout = useMobileLayout()
  const togglePreview = () => {
    const next = !previewVisible
    setPreviewVisible(next)
    try { localStorage.setItem(PREVIEW_KEY, next ? 'visible' : 'hidden') } catch { /* the choice just is not remembered */ }
  }
  return { previewVisible, previewShown: previewVisible || mobileLayout, mobileLayout, togglePreview }
}

function scrollProgress(element: HTMLElement) {
  const max = element.scrollHeight - element.clientHeight
  return max > 0 ? element.scrollTop / max : 0
}

/**
 * Keeps the editor and the preview scrolled to the same source line (the pane being scrolled leads), and on the
 * single-pane mobile layout carries the scroll position over when switching between Write and Preview.
 * `rendered` is the preview HTML: new HTML changes the layout, so the leading pane's line is re-applied.
 */
export function useScrollSync({ editing, previewShown, mobileLayout, rendered, previewError }:
  { editing: boolean; previewShown: boolean; mobileLayout: boolean; rendered: string; previewError: string }) {
  const [mobilePane, setMobilePane] = useState<'write' | 'preview'>('write')
  const editorRef = useRef<EditorView | null>(null)
  const editorScrollRef = useRef<HTMLDivElement>(null)
  const previewScrollRef = useRef<HTMLDivElement>(null)
  const leaderRef = useRef<'editor' | 'preview'>('editor')
  const lineRef = useRef(0)
  const anchorsRef = useRef<Anchor[] | null>(null)
  const programmaticRef = useRef<{ el: HTMLElement; top: number } | null>(null)
  const scrollProgressRef = useRef(0)
  const setEditor = useCallback((view: EditorView | null) => { editorRef.current = view }, [])

  /** Scrolls `el` on behalf of the other pane; the scroll event that follows is recognised and ignored. */
  const scrollProgrammatically = useCallback((el: HTMLElement, top: number) => {
    const before = el.scrollTop
    if (Math.abs(before - top) < 1) return
    el.scrollTop = top
    if (el.scrollTop !== before) programmaticRef.current = { el, top: el.scrollTop }
  }, [])

  const previewAnchors = useCallback(() => {
    if (anchorsRef.current) return anchorsRef.current
    const scroller = previewScrollRef.current
    const view = editorRef.current
    if (!scroller || !view) return []
    const origin = scroller.getBoundingClientRect().top - scroller.scrollTop
    const raw = Array.from(scroller.querySelectorAll<HTMLElement>('[data-line]'))
      .map((el) => ({ line: Number(el.dataset.line), top: el.getBoundingClientRect().top - origin }))
    anchorsRef.current = normalizeAnchors(raw, view.state.doc.lines, scroller.scrollHeight)
    return anchorsRef.current
  }, [])

  /**
   * Aligns the other pane with the leading one by source line. `restore` re-applies the remembered line of a leading
   * preview (after a re-render or resize) instead of reading its scroll position, which the new layout has invalidated.
   */
  const syncFrom = useCallback((leader: 'editor' | 'preview', restore = false) => {
    const editor = editorScrollRef.current
    const preview = previewScrollRef.current
    const view = editorRef.current
    if (!editor || !preview || !view || editor.clientHeight === 0 || preview.clientHeight === 0) return
    const total = view.state.doc.lines
    const editorMax = editor.scrollHeight - editor.clientHeight
    const previewMax = preview.scrollHeight - preview.clientHeight
    const lead = leader === 'editor' ? editor : preview
    const leadMax = leader === 'editor' ? editorMax : previewMax
    const line = leader === 'editor' ? editorTopLine(view, editor)
      : restore ? lineRef.current : topToLine(previewAnchors(), preview.scrollTop, total, previewMax)
    lineRef.current = line
    if (leader === 'preview' && restore) scrollProgrammatically(preview, lineToTop(previewAnchors(), line, total, previewMax))
    const atEnd = leadMax > 0 && lead.scrollTop >= leadMax - 1 && !(restore && leader === 'preview')
    if (leader === 'editor') {
      scrollProgrammatically(preview, atEnd ? previewMax : lineToTop(previewAnchors(), line, total, previewMax))
    } else {
      scrollProgrammatically(editor, atEnd ? editorMax : editorScrollTopForLine(view, editor, line))
    }
  }, [previewAnchors, scrollProgrammatically])

  const onPaneScroll = (pane: 'editor' | 'preview') => {
    const el = pane === 'editor' ? editorScrollRef.current : previewScrollRef.current
    if (!el) return
    scrollProgressRef.current = scrollProgress(el)
    const own = programmaticRef.current
    if (own?.el === el) {
      programmaticRef.current = null
      if (Math.abs(el.scrollTop - own.top) <= 1.5) return
    }
    leaderRef.current = pane
    syncFrom(pane)
  }

  const resync = useCallback(() => {
    anchorsRef.current = null
    syncFrom(leaderRef.current, true)
  }, [syncFrom])

  // New rendered HTML, or the preview pane appearing, changes the layout: keep the leading pane's line in place.
  useEffect(() => {
    if (editing && previewShown) resync()
  }, [rendered, editing, previewShown, resync])

  // Images loading in the preview and window resizes change heights without any scrolling.
  useEffect(() => {
    if (!editing || !previewShown) return
    const scroller = previewScrollRef.current
    if (!scroller) return
    window.addEventListener('resize', resync)
    let observer: ResizeObserver | undefined
    if (typeof ResizeObserver !== 'undefined') {
      observer = new ResizeObserver(resync)
      observer.observe(scroller)
      const article = scroller.querySelector('.rendered-post')
      if (article) observer.observe(article)
    }
    return () => {
      window.removeEventListener('resize', resync)
      observer?.disconnect()
    }
  }, [editing, previewShown, previewError, resync])

  useEffect(() => {
    if (!editing || !mobileLayout) return
    const activePane = mobilePane === 'write' ? editorScrollRef.current : previewScrollRef.current
    if (activePane) activePane.scrollTop = scrollProgressRef.current * (activePane.scrollHeight - activePane.clientHeight)
  }, [mobilePane, editing, mobileLayout])

  return {
    editorRef, setEditor, editorScrollRef, previewScrollRef, mobilePane, setMobilePane,
    onEditorScroll: () => onPaneScroll('editor'),
    onPreviewScroll: () => onPaneScroll('preview'),
  }
}
