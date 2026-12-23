import { useEffect, useRef } from 'react'
import { Compartment, EditorState } from '@codemirror/state'
import { EditorView, keymap } from '@codemirror/view'
import { HighlightStyle, syntaxHighlighting } from '@codemirror/language'
import { tags } from '@lezer/highlight'
import { basicSetup } from 'codemirror'
import { markdown } from '@codemirror/lang-markdown'

const darkTheme = EditorView.theme({
  '&': { color: '#abb2bf', backgroundColor: '#282c34' },
  '.cm-content': { caretColor: '#528bff' },
  '.cm-cursor, .cm-dropCursor': { borderLeftColor: '#528bff' },
  '&.cm-focused .cm-selectionBackground, .cm-selectionBackground': { backgroundColor: '#35495f' },
  '.cm-gutters': { backgroundColor: '#21252b', color: '#8b94a8', border: 'none' },
  '.cm-activeLine': { backgroundColor: '#2c313a' },
  '.cm-activeLineGutter': { backgroundColor: '#2c313a', color: '#abb2bf' },
}, { dark: true })

const darkMarkdown = syntaxHighlighting(HighlightStyle.define([
  { tag: tags.heading, color: '#e5c07b', fontWeight: '700' },
  { tag: tags.strong, color: '#e06c75', fontWeight: '700' },
  { tag: tags.emphasis, color: '#c678dd', fontStyle: 'italic' },
  { tag: tags.link, color: '#61afef' },
  { tag: tags.url, color: '#98c379' },
  { tag: tags.monospace, color: '#56b6c2' },
  { tag: tags.quote, color: '#7f848e', fontStyle: 'italic' },
  { tag: tags.list, color: '#d19a66' },
]))

function wrapSelection(view: EditorView, marker: string) {
  const { from, to } = view.state.selection.main
  const selected = view.state.sliceDoc(from, to)
  view.dispatch({
    changes: { from, to, insert: `${marker}${selected}${marker}` },
    selection: { anchor: from + marker.length, head: from + marker.length + selected.length },
    userEvent: 'input.type',
  })
  view.focus()
  return true
}

function imageFiles(data: DataTransfer | null) {
  return Array.from(data?.files ?? []).filter((file) => file.type.startsWith('image/'))
}

/**
 * The accessible name comes from the visible heading (`labelledBy`); the shortcuts hint is visible text referenced by
 * `describedBy`. Dropped or pasted image files go to `onImageFiles` with the document position (null: at the cursor).
 */
export function CodeMirrorEditor({ value, onChange, onView, dark, labelledBy, describedBy, onImageFiles }: {
  value: string
  onChange: (value: string) => void
  onView: (view: EditorView | null) => void
  dark: boolean
  labelledBy: string
  describedBy: string
  onImageFiles: (files: File[], position: number | null) => void
}) {
  const host = useRef<HTMLDivElement>(null)
  const viewRef = useRef<EditorView | null>(null)
  const theme = useRef(new Compartment())
  const change = useRef(onChange)
  const imagesHandler = useRef(onImageFiles)
  const initialValue = useRef(value)
  const initialDark = useRef(dark)
  useEffect(() => { change.current = onChange }, [onChange])
  useEffect(() => { imagesHandler.current = onImageFiles }, [onImageFiles])

  useEffect(() => {
    if (!host.current) return
    const state = EditorState.create({
      doc: initialValue.current,
      extensions: [
        keymap.of([
          { key: 'Mod-b', run: (view) => wrapSelection(view, '**') },
          { key: 'Mod-i', run: (view) => wrapSelection(view, '*') },
        ]),
        basicSetup,
        markdown(),
        theme.current.of(initialDark.current ? [darkTheme, darkMarkdown] : []),
        EditorView.lineWrapping,
        EditorView.domEventHandlers({
          dragover(event) {
            if (!event.dataTransfer?.types.includes('Files')) return false
            event.preventDefault()
            return true
          },
          drop(event, view) {
            const files = imageFiles(event.dataTransfer)
            if (files.length === 0) return false
            event.preventDefault()
            imagesHandler.current(files, view.posAtCoords({ x: event.clientX, y: event.clientY }))
            return true
          },
          paste(event) {
            // Rich text that happens to carry an image (a copied Word paragraph) stays a normal paste.
            if (event.clipboardData?.getData('text/plain')) return false
            const files = imageFiles(event.clipboardData)
            if (files.length === 0) return false
            event.preventDefault()
            imagesHandler.current(files, null)
            return true
          },
        }),
        EditorView.updateListener.of((update) => {
          if (update.docChanged) change.current(update.state.doc.toString())
        }),
      ],
    })
    const view = new EditorView({ state, parent: host.current })
    view.contentDOM.id = 'markdown-source'
    view.contentDOM.setAttribute('aria-labelledby', labelledBy)
    view.contentDOM.setAttribute('aria-describedby', describedBy)
    viewRef.current = view
    onView(view)
    return () => {
      view.destroy()
      viewRef.current = null
      onView(null)
    }
  }, [labelledBy, describedBy, onView])

  useEffect(() => {
    viewRef.current?.dispatch({ effects: theme.current.reconfigure(dark ? [darkTheme, darkMarkdown] : []) })
  }, [dark])

  useEffect(() => {
    const view = viewRef.current
    if (view && view.state.doc.toString() !== value) {
      view.dispatch({ changes: { from: 0, to: view.state.doc.length, insert: value } })
    }
  }, [value])

  return <div ref={host} className="codemirror-host" />
}
