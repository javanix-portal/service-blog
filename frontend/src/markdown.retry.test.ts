import { describe, expect, it, vi } from 'vitest'

const createHighlighterCore = vi.fn()
vi.mock('shiki/core', () => ({ createHighlighterCore: (...args: unknown[]) => createHighlighterCore(...args) }))
vi.mock('shiki/engine/oniguruma', () => ({ createOnigurumaEngine: () => ({}) }))
vi.mock('shiki/wasm', () => ({ default: {} }))

describe('code highlighting load failures', () => {
  it('are not cached: a later render tries again', async () => {
    const { renderMarkdown } = await import('./markdown')
    const source = '```ts\nconst a = 1\n```'
    createHighlighterCore.mockRejectedValueOnce(new Error('chunk failed'))
    const first = await renderMarkdown(source, {}, false)
    expect(first).not.toContain('class="shiki')
    expect(first).toContain('const a = 1')
    createHighlighterCore.mockResolvedValueOnce({
      loadLanguage: async () => {},
      codeToHtml: (code: string) => `<pre class="shiki"><code>HIGHLIGHTED ${code}</code></pre>`,
    })
    const second = await renderMarkdown(source, {}, false)
    expect(createHighlighterCore).toHaveBeenCalledTimes(2)
    expect(second).toContain('HIGHLIGHTED')
  })
})
