import { useEffect, useState } from 'react'
import { BrandMark } from './BrandMark'
import { renderMarkdown } from './markdown'
import { useTheme } from './theme'

/** Static sample content for the sign-in backdrop (English on purpose: it is an illustration, not UI text). */
const SAMPLE_POSTS = ['Example: A small system, clearly described', 'Notes from a week of travel', 'Draft: ideas for the next release']
const SAMPLE_MARKDOWN = `# Example: A small system, clearly described

Write in **Markdown**, add images and galleries, tag your posts and share them with everyone, or keep them to yourself.

## Why Markdown

- Headings, lists, quotes and tables
- Task lists: [x] draft, [ ] publish
- Code with syntax highlighting

\`\`\`ts
const greeting = 'Hello, Blog'
\`\`\`

> A good post starts with a clear title.
`

/**
 * A faded, read-only picture of the app behind the sign-in card: the header, a side panel with a few posts and a sample
 * post rendered by the real Markdown renderer. Static fixture, no request to the API; hidden from assistive technology.
 */
export default function SamplePreview() {
  const dark = useTheme() === 'dark'
  const [html, setHtml] = useState('')
  useEffect(() => {
    let cancelled = false
    void renderMarkdown(SAMPLE_MARKDOWN, {}, dark).then((result) => { if (!cancelled) setHtml(result) }, () => undefined)
    return () => { cancelled = true }
  }, [dark])
  return <div className="sample-preview" aria-hidden="true" inert>
    <div className="sample-header"><BrandMark />Blog</div>
    <div className="sample-body">
      <div className="sample-side">
        {SAMPLE_POSTS.map((post, index) => <div key={post} className={`sample-item${index === 0 ? ' current' : ''}`}>{post}</div>)}
      </div>
      <div className="sample-main"><article className="rendered-post" dangerouslySetInnerHTML={{ __html: html }} /></div>
    </div>
  </div>
}
