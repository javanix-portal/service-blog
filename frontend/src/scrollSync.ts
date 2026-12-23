/** A source line (0-based) and the offset of its rendered block inside the preview scroll container. */
export type Anchor = { line: number; top: number }

/**
 * Sorts the raw anchors, drops duplicates and out-of-order offsets, and closes the list with a start (line 0, top 0) and
 * an end (totalLines, contentHeight) anchor so interpolation is defined everywhere.
 */
export function normalizeAnchors(raw: readonly Anchor[], totalLines: number, contentHeight: number): Anchor[] {
  if (raw.length === 0) return []
  const sorted = raw
    .filter((anchor) => Number.isFinite(anchor.line) && Number.isFinite(anchor.top))
    .map((anchor, index) => ({ anchor, index }))
    .sort((a, b) => a.anchor.line - b.anchor.line || a.index - b.index)
    .map((item) => item.anchor)
  const result: Anchor[] = []
  for (const anchor of sorted) {
    const last = result[result.length - 1]
    if (last && anchor.line === last.line) continue
    result.push({ line: anchor.line, top: Math.max(anchor.top, last?.top ?? 0) })
  }
  if (result.length === 0) return []
  if (result[0]!.line > 0) result.unshift({ line: 0, top: 0 })
  const end = result[result.length - 1]!
  if (totalLines > end.line) result.push({ line: totalLines, top: Math.max(contentHeight, end.top) })
  return result
}

function interpolate(anchors: readonly Anchor[], key: 'line' | 'top', value: number): number {
  const other = key === 'line' ? 'top' : 'line'
  const first = anchors[0]!
  const last = anchors[anchors.length - 1]!
  if (value <= first[key]) return first[other]
  if (value >= last[key]) return last[other]
  // Binary search for the last anchor whose key is <= value.
  let low = 0
  let high = anchors.length - 1
  while (low < high) {
    const mid = (low + high + 1) >> 1
    if (anchors[mid]![key] <= value) low = mid
    else high = mid - 1
  }
  const from = anchors[low]!
  const to = anchors[low + 1]
  if (!to) return from[other]
  const span = to[key] - from[key]
  if (span <= 0) return from[other]
  return from[other] + ((value - from[key]) / span) * (to[other] - from[other])
}

/** Preview scrollTop for a (fractional) top visible source line. Without anchors: proportional to `totalLines`. */
export function lineToTop(anchors: readonly Anchor[], line: number, totalLines: number, maxScroll: number): number {
  if (anchors.length === 0) return totalLines > 0 ? Math.min(Math.max(line / totalLines, 0), 1) * maxScroll : 0
  return Math.min(Math.max(interpolate(anchors, 'line', line), 0), Math.max(maxScroll, 0))
}

/** Source line (fractional) at the top of the preview for a preview scrollTop. Without anchors: proportional. */
export function topToLine(anchors: readonly Anchor[], top: number, totalLines: number, maxScroll: number): number {
  if (anchors.length === 0) return maxScroll > 0 ? Math.min(Math.max(top / maxScroll, 0), 1) * totalLines : 0
  return interpolate(anchors, 'top', top)
}
