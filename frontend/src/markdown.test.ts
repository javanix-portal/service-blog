import { describe, expect, it } from 'vitest'
import { renderMarkdown, safeShikiStyle, sanitizeHtml } from './markdown'

const AUTHOR = '11111111-1111-4111-8111-111111111111'
const POST = '22222222-2222-4222-8222-222222222222'
const ASSET = '33333333-3333-4333-8333-333333333333'

function dom(html: string) {
  const root = document.createElement('div')
  root.innerHTML = html
  return root
}

describe('media: image references', () => {
  it('rewrites to the authorized asset endpoint of the post', async () => {
    const root = dom(await renderMarkdown(`![alt](media:${ASSET})`, { authorId: AUTHOR, id: POST }, false))
    expect(root.querySelector('img')?.getAttribute('src')).toBe(`/api/v1/posts/${AUTHOR}/${POST}/assets/${ASSET}`)
  })

  it('never produces an asset URL while the post is unsaved', async () => {
    const root = dom(await renderMarkdown(`![alt](media:${ASSET})`, {}, false))
    expect(root.querySelector('img')?.getAttribute('src') ?? '').not.toContain('/api/v1/posts/')
  })

  it('does not rewrite anything that is not an asset id', async () => {
    const root = dom(await renderMarkdown('![alt](media:../../secret)', { authorId: AUTHOR, id: POST }, false))
    expect(root.querySelector('img')?.getAttribute('src') ?? '').not.toContain('/api/v1/posts/')
  })
})

describe('gallery columns', () => {
  const images = Array.from({ length: 6 }, (_, index) => `![i${index}](https://example.test/${index}.png)`).join('\n')
  const rowClasses = async (cols: string) => {
    const root = dom(await renderMarkdown(`:::gallery cols=${cols}\n${images}\n:::`, {}, false))
    return Array.from(root.querySelectorAll('.blog-gallery-row')).map((row) => row.className)
  }

  it('clamps a too large value to 4 columns', async () => {
    expect((await rowClasses('9'))[0]).toContain('gallery-cols-4')
  })
  it('clamps zero to 1 column', async () => {
    const rows = await rowClasses('0')
    expect(rows).toHaveLength(6)
    expect(rows[0]).toContain('gallery-cols-1')
  })
  it('keeps values inside 1..4', async () => {
    expect((await rowClasses('3'))[0]).toContain('gallery-cols-3')
    expect((await rowClasses('1'))[0]).toContain('gallery-cols-1')
  })
  it('defaults to 2 columns', async () => {
    const root = dom(await renderMarkdown(`:::gallery\n${images}\n:::`, {}, false))
    expect(root.querySelector('.blog-gallery-row')?.className).toContain('gallery-cols-2')
  })
})

describe('sanitization', () => {
  it('never keeps an inline style that came from the Markdown', async () => {
    const source = '<img src="x" style="position:fixed;top:0;left:0">\n\n<span style="position:fixed">x</span>\n\n[a](https://example.test)'
    const html = await renderMarkdown(source, {}, false)
    expect(dom(html).querySelectorAll('[style]')).toHaveLength(0)
  })

  it('strips style from raw HTML but keeps it on pre.shiki and its spans, filtered', () => {
    const html = sanitizeHtml('<img src="x" style="position:fixed;top:0"><p style="color:red">p</p>' +
      '<pre class="shiki" style="background-color:#fff;color:#24292e;position:fixed"><code><span style="color:#d73a49;position:fixed">x</span></code></pre>')
    const root = dom(html)
    expect(root.querySelector('img')?.hasAttribute('style')).toBe(false)
    expect(root.querySelector('p')?.hasAttribute('style')).toBe(false)
    expect(root.querySelector('pre')?.getAttribute('style')).toBe('background-color:#fff;color:#24292e')
    expect(root.querySelector('span')?.getAttribute('style')).toBe('color:#d73a49')
  })

  it('does not trust a forged shiki class outside the sanitizer-owned subtree', () => {
    const root = dom(sanitizeHtml('<div class="shiki" style="position:fixed">x</div>'))
    expect(root.querySelector('div')?.hasAttribute('style')).toBe(false)
  })

  it('keeps Shiki colours on highlighted code', async () => {
    const html = await renderMarkdown('```json\n{"a": 1}\n```', {}, false)
    const root = dom(html)
    const pre = root.querySelector('pre.shiki')
    expect(pre).not.toBeNull()
    expect(pre?.getAttribute('style')).toMatch(/color:#[\da-f]{3,8}/i)
    expect(root.querySelectorAll('pre.shiki span[style*="color"]').length).toBeGreaterThan(0)
  })

  it('filters unsafe declarations even inside Shiki output', () => {
    expect(safeShikiStyle('color:#fff;position:fixed;background-color:url(javascript:1);font-style:italic')).toBe('color:#fff;font-style:italic')
    expect(safeShikiStyle('--shiki-dark:#abc;color:expression(alert(1))')).toBe('--shiki-dark:#abc')
  })
})

describe('source line anchors', () => {
  it('keeps data-line on headings, paragraphs and fenced code (also after highlighting)', async () => {
    const root = dom(await renderMarkdown('# Title\n\ntext\n\n```ts\nconst a = 1\n```\n\n```\nplain\n```\n\n- one\n- two', {}, false))
    expect(root.querySelector('h1')?.getAttribute('data-line')).toBe('0')
    expect(root.querySelector('p')?.getAttribute('data-line')).toBe('2')
    const fences = Array.from(root.querySelectorAll('pre'))
    expect(fences.map((pre) => pre.getAttribute('data-line'))).toEqual(['4', '8'])
    expect(root.querySelector('li')?.getAttribute('data-line')).toBe('12')
  })

  it('does not let authors inject other data attributes', () => {
    expect(sanitizeHtml('<p data-line="3" data-x="1">a</p>')).toBe('<p data-line="3">a</p>')
  })
})
