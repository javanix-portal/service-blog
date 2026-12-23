import { describe, expect, it } from 'vitest'
import { lineToTop, normalizeAnchors, topToLine } from './scrollSync'

const anchors = normalizeAnchors([{ line: 10, top: 200 }, { line: 0, top: 20 }, { line: 4, top: 100 }, { line: 4, top: 999 }], 20, 1000)

describe('normalizeAnchors', () => {
  it('sorts, dedupes and closes the list', () => {
    expect(anchors).toEqual([{ line: 0, top: 20 }, { line: 4, top: 100 }, { line: 10, top: 200 }, { line: 20, top: 1000 }])
  })
  it('adds a start anchor and handles empty input', () => {
    expect(normalizeAnchors([{ line: 3, top: 50 }], 3, 80)).toEqual([{ line: 0, top: 0 }, { line: 3, top: 50 }])
    expect(normalizeAnchors([], 10, 100)).toEqual([])
  })
  it('keeps offsets monotonic', () => {
    expect(normalizeAnchors([{ line: 0, top: 50 }, { line: 2, top: 10 }], 2, 60).map((a) => a.top)).toEqual([50, 50])
  })
})

describe('lineToTop / topToLine', () => {
  it('interpolates between anchors', () => {
    expect(lineToTop(anchors, 2, 20, 900)).toBe(60)
    expect(topToLine(anchors, 150, 20, 900)).toBe(7)
  })
  it('round-trips', () => {
    for (const line of [0, 1.5, 4, 7.25, 15]) expect(topToLine(anchors, lineToTop(anchors, line, 20, 5000), 20, 5000)).toBeCloseTo(line)
  })
  it('clamps at the document ends', () => {
    expect(lineToTop(anchors, -3, 20, 900)).toBe(20)
    expect(lineToTop(anchors, 99, 20, 900)).toBe(900)
    expect(topToLine(anchors, 5000, 20, 900)).toBe(20)
  })
  it('falls back to the fraction without anchors', () => {
    expect(lineToTop([], 5, 10, 400)).toBe(200)
    expect(topToLine([], 100, 10, 400)).toBe(2.5)
    expect(lineToTop([], 5, 0, 400)).toBe(0)
    expect(topToLine([], 100, 10, 0)).toBe(0)
  })
  it('handles equal offsets (zero-height blocks)', () => {
    const flat = normalizeAnchors([{ line: 0, top: 0 }, { line: 3, top: 100 }, { line: 5, top: 100 }, { line: 8, top: 200 }], 8, 200)
    expect(topToLine(flat, 100, 8, 200)).toBe(5)
    expect(lineToTop(flat, 4, 8, 200)).toBe(100)
  })
})
