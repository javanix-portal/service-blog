import type { EditorView } from '@codemirror/view'

/** Document-space y of the top edge of `scroller`'s visible area (CodeMirror heights are relative to the document top). */
function visibleTopY(view: EditorView, scroller: HTMLElement) {
  return scroller.getBoundingClientRect().top - view.documentTop
}

/** The (fractional, 0-based) source line at the top of the visible editor area; `scroller` is the element that scrolls. */
export function editorTopLine(view: EditorView, scroller: HTMLElement): number {
  const y = Math.max(visibleTopY(view, scroller), 0)
  const block = view.lineBlockAtHeight(y)
  const line = view.state.doc.lineAt(block.from).number - 1
  return line + (block.height > 0 ? Math.min(Math.max((y - block.top) / block.height, 0), 1) : 0)
}

/** The scrollTop that puts the (fractional, 0-based) source `line` at the top of the visible editor area. */
export function editorScrollTopForLine(view: EditorView, scroller: HTMLElement, line: number): number {
  const doc = view.state.doc
  const whole = Math.min(Math.max(Math.floor(line), 0), doc.lines - 1)
  const block = view.lineBlockAt(doc.line(whole + 1).from)
  const y = block.top + Math.min(Math.max(line - whole, 0), 1) * block.height
  return Math.max(scroller.scrollTop + (y - visibleTopY(view, scroller)), 0)
}
