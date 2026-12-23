import createDOMPurify, { type Config } from 'dompurify'
import MarkdownIt from 'markdown-it'
import markdownItContainer from 'markdown-it-container'
import type { HighlighterCore } from 'shiki/core'

/**
 * Inline `style` is allowed only on the Shiki output (`pre.shiki` and its descendants) and only for the colour and font
 * properties Shiki emits. Everywhere else, including anything that came from the author's Markdown, it is removed.
 */
const SAFE_COLOR = /^(?:#[\da-f]{3,8}|rgba?\([\d\s.,%/]+\)|[a-z]+)$/i
const SAFE_STYLE: Record<string, RegExp> = {
  color: SAFE_COLOR,
  'background-color': SAFE_COLOR,
  'font-style': /^(?:normal|italic|oblique)$/i,
  'font-weight': /^(?:normal|bold|bolder|lighter|[1-9]00)$/i,
  'text-decoration': /^(?:none|underline|line-through|overline)(?:\s+(?:underline|line-through|overline))*$/i,
}
const SHIKI_VARIABLE = /^--shiki-[\w-]+$/

export function safeShikiStyle(style: string) {
  return style.split(';').map((declaration) => {
    const colon = declaration.indexOf(':')
    if (colon < 0) return ''
    const property = declaration.slice(0, colon).trim().toLowerCase()
    const value = declaration.slice(colon + 1).trim()
    const allowed = SAFE_STYLE[property] ?? (SHIKI_VARIABLE.test(property) ? SAFE_COLOR : undefined)
    return allowed?.test(value) ? `${property}:${value}` : ''
  }).filter(Boolean).join(';')
}

const DOMPurify = createDOMPurify(window)
DOMPurify.addHook('uponSanitizeAttribute', (node, event) => {
  if (event.attrName !== 'style') return
  const style = node.closest('pre.shiki') ? safeShikiStyle(event.attrValue) : ''
  event.attrValue = style
  event.keepAttr = style !== ''
})
const SANITIZE: Config = { ADD_ATTR: ['style', 'data-line'], ALLOW_DATA_ATTR: false }

export function sanitizeHtml(html: string) {
  return DOMPurify.sanitize(html, SANITIZE)
}

let highlighterPromise: Promise<HighlighterCore> | undefined
function getHighlighter() {
  highlighterPromise ??= Promise.all([
    import('shiki/core'),
    import('shiki/engine/oniguruma'),
    import('shiki/wasm'),
    import('@shikijs/themes/github-dark'),
    import('@shikijs/themes/github-light'),
  ]).then(([core, engine, wasm, darkTheme, lightTheme]) => core.createHighlighterCore({
    engine: engine.createOnigurumaEngine(wasm.default),
    themes: [lightTheme.default, darkTheme.default],
  }))
  // A failed load (a network blip on a chunk) must not stay cached: the next render tries again.
  highlighterPromise.catch(() => { highlighterPromise = undefined })
  return highlighterPromise
}
const languageLoaders = {
  bash: () => import('@shikijs/langs/bash'),
  c: () => import('@shikijs/langs/c'),
  cpp: () => import('@shikijs/langs/cpp'),
  css: () => import('@shikijs/langs/css'),
  go: () => import('@shikijs/langs/go'),
  html: () => import('@shikijs/langs/html'),
  java: () => import('@shikijs/langs/java'),
  javascript: () => import('@shikijs/langs/javascript'),
  json: () => import('@shikijs/langs/json'),
  kotlin: () => import('@shikijs/langs/kotlin'),
  python: () => import('@shikijs/langs/python'),
  rust: () => import('@shikijs/langs/rust'),
  sql: () => import('@shikijs/langs/sql'),
  typescript: () => import('@shikijs/langs/typescript'),
  yaml: () => import('@shikijs/langs/yaml'),
}
const languageLoads = new Map<string, Promise<void>>()

async function ensureLanguage(language: string) {
  if (!(language in languageLoaders)) return false
  let loading = languageLoads.get(language)
  if (!loading) {
    const loader = languageLoaders[language as keyof typeof languageLoaders]
    loading = Promise.all([getHighlighter(), loader()]).then(async ([highlighter, module]) => {
      await highlighter.loadLanguage(...module.default)
    })
    languageLoads.set(language, loading)
    loading.catch(() => { if (languageLoads.get(language) === loading) languageLoads.delete(language) })
  }
  await loading
  return true
}

const markdown = new MarkdownIt({ html: false, linkify: true, typographer: true, breaks: false })
markdown.use(markdownItContainer, 'gallery', {
  render(tokens, index) {
    const token = tokens[index]
    if (!token || token.nesting !== 1) return '</div>\n'
    const info = String(token.info ?? '')
    const requested = Number(info.match(/\bcols=(\d+)\b/)?.[1] ?? 2)
    const cols = Math.max(1, Math.min(4, Number.isFinite(requested) ? requested : 2))
    return `<div class="blog-gallery gallery-cols-${cols}">\n`
  },
})

/** Stamps the 0-based source line on every block token so the editor and the preview can scroll in step. */
markdown.core.ruler.push('source_line', (state) => {
  for (const token of state.tokens) {
    if (token.map && token.block && token.type !== 'inline' && token.nesting >= 0 && !token.hidden) {
      token.attrSet('data-line', String(token.map[0]))
    }
  }
})

const imageRenderer = markdown.renderer.rules.image
markdown.renderer.rules.image = (tokens, index, options, env, self) => {
  const token = tokens[index]
  if (!token) return self.renderToken(tokens, index, options)
  const src = String(token.attrGet('src') ?? '')
  const asset = /^media:([\da-f]{8}-[\da-f]{4}-[\da-f]{4}-[\da-f]{4}-[\da-f]{12})$/i.exec(src)
  const post = env as { authorId?: string; postId?: string } | undefined
  if (asset && post?.authorId && post.postId) {
    token.attrSet('src', `/api/v1/posts/${post.authorId}/${post.postId}/assets/${asset[1]}`)
  }
  return imageRenderer ? imageRenderer(tokens, index, options, env, self) : self.renderToken(tokens, index, options)
}

export type RenderLabels = { taskDone: string; taskOpen: string }
const DEFAULT_LABELS: RenderLabels = { taskDone: 'Completed task', taskOpen: 'Incomplete task' }

function normalizeRenderedContent(container: HTMLElement, labels: RenderLabels) {
  // markdown-it puts a fence's attributes on <code>; the anchor belongs on the block (<pre>) that gets replaced by Shiki.
  for (const code of Array.from(container.querySelectorAll('pre > code[data-line]'))) {
    code.parentElement?.setAttribute('data-line', code.getAttribute('data-line') ?? '')
    code.removeAttribute('data-line')
  }
  for (const gallery of Array.from(container.querySelectorAll('.blog-gallery'))) {
    const images = Array.from(gallery.querySelectorAll('img'))
    const requested = Number(/gallery-cols-(\d+)/.exec(gallery.className)?.[1] ?? 2)
    const cols = Math.max(1, Math.min(requested, images.length || 1))
    const rows: HTMLDivElement[] = []
    for (let index = 0; index < images.length; index += cols) {
      const row = document.createElement('div')
      row.className = `blog-gallery-row gallery-cols-${cols}`
      for (const image of images.slice(index, index + cols)) {
        const item = document.createElement('p')
        item.append(image)
        row.append(item)
      }
      rows.push(row)
    }
    gallery.replaceChildren(...rows)
  }

  for (const item of Array.from(container.querySelectorAll('li'))) {
    const content = item.querySelector(':scope > p') ?? item
    const walker = document.createTreeWalker(content, NodeFilter.SHOW_TEXT)
    const first = walker.nextNode()
    if (!first) continue
    const task = /^\s*\[([ xX])\]\s+/.exec(first.textContent ?? '')
    if (!task?.[1]) continue
    first.textContent = (first.textContent ?? '').slice(task[0].length)
    const checkbox = document.createElement('input')
    checkbox.type = 'checkbox'
    checkbox.checked = task[1].toLowerCase() === 'x'
    checkbox.defaultChecked = checkbox.checked
    checkbox.disabled = true
    checkbox.className = 'task-checkbox'
    checkbox.setAttribute('aria-label', checkbox.checked ? labels.taskDone : labels.taskOpen)
    content.prepend(checkbox)
    item.classList.add('task-list-item')
  }
}

async function highlightCode(container: HTMLElement, theme: 'github-light' | 'github-dark') {
  const blocks = Array.from(container.querySelectorAll('pre code'))
  await Promise.all(blocks.map(async (code) => {
    const languageClass = Array.from(code.classList).find((item) => item.startsWith('language-'))
    const raw = languageClass?.slice('language-'.length) ?? 'text'
    const aliases: Record<string, string> = { js: 'javascript', ts: 'typescript', sh: 'bash', shell: 'bash', text: 'text' }
    const language = aliases[raw] ?? raw
    try {
      if (!(await ensureLanguage(language))) return
      const highlighter = await getHighlighter()
      const highlighted = highlighter.codeToHtml(code.textContent ?? '', { lang: language as never, theme })
      const wrapper = document.createElement('div')
      wrapper.innerHTML = DOMPurify.sanitize(highlighted, SANITIZE)
      const output = wrapper.firstElementChild
      if (output) {
        const line = code.parentElement?.getAttribute('data-line')
        if (line) output.setAttribute('data-line', line)
        code.parentElement?.replaceWith(output)
      }
    } catch {
      // Unknown code language stays as readable plain text.
    }
  }))
}

export async function renderMarkdown(source: string, post: { authorId?: string; id?: string }, dark: boolean, labels: RenderLabels = DEFAULT_LABELS) {
  const dirty = markdown.render(source, { authorId: post.authorId, postId: post.id })
  const wrapper = document.createElement('div')
  wrapper.innerHTML = DOMPurify.sanitize(dirty, SANITIZE)
  normalizeRenderedContent(wrapper, labels)
  await highlightCode(wrapper, dark ? 'github-dark' : 'github-light')
  return DOMPurify.sanitize(wrapper.innerHTML, SANITIZE)
}
