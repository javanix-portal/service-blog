import { MAX_TAGS, MAX_TAG_LENGTH } from './limits'

export type PostState = 'draft' | 'published'
export type PostAudience = 'private' | 'public'
export type PostSummary = {
  id: string
  authorId: string
  title: string
  state: PostState
  audience: PostAudience
  updatedAt: string
  tags: string[]
}

/** A post as the owner's API returns it (the Markdown included). */
export type Post = PostSummary & { markdown: string; likeCount: number; likedByMe?: boolean }

export { MAX_TAGS, MAX_TAG_LENGTH }

/** What a new post's editor starts with (editor content only; never stored elsewhere). */
export const DEFAULT_MARKDOWN = '# Title\n\nmain text\n'

/**
 * The title of a document: the text of its first ATX heading (`# ...` to `###### ...`) outside fenced code blocks,
 * or null when there is none. The server derives the stored title by the same rule ("No Title" when null).
 */
export function titleOf(markdown: string): string | null {
  let fence: { char: string; length: number } | null = null
  for (const line of markdown.split(/\r\n|\r|\n/)) {
    const open = /^ {0,3}(`{3,}|~{3,})/.exec(line)
    if (fence) {
      const close = /^ {0,3}(`{3,}|~{3,})\s*$/.exec(line)
      if (close && close[1]![0] === fence.char && close[1]!.length >= fence.length) fence = null
      continue
    }
    if (open) { fence = { char: open[1]![0]!, length: open[1]!.length }; continue }
    const heading = /^ {0,3}#{1,6}(?:[ \t]+(.*?))?(?:[ \t]+#+)?[ \t]*$/.exec(line)
    if (heading) {
      const text = (heading[1] ?? '').trim()
      if (text) return text
    }
  }
  return null
}
/** The "Public" checkbox: checked is `public`, unchecked is `private`. */
export const audienceFromChecked = (isPublic: boolean): PostAudience => (isPublic ? 'public' : 'private')

/**
 * Who can read a post. State and audience are independent (any combination may be saved), but only a published
 * public post is visible to others.
 */
export type Visibility = 'everyone' | 'publicDraft' | 'privatePublished' | 'privateDraft'
export function visibilityOf(state: PostState, audience: PostAudience): Visibility {
  if (audience === 'public') return state === 'published' ? 'everyone' : 'publicDraft'
  return state === 'published' ? 'privatePublished' : 'privateDraft'
}

/** The sidebar search: a case-insensitive text query matched against the title and the tags. */
export function filterPosts<T extends Pick<PostSummary, 'title' | 'tags'>>(posts: readonly T[], query: string): T[] {
  const needle = query.trim().toLowerCase()
  if (!needle) return [...posts]
  return posts.filter((post) =>
    post.title.toLowerCase().includes(needle) || post.tags.some((tag) => tag.toLowerCase().includes(needle)))
}

/** Server suggestions without the tags already on the post, at most `limit`. */
export function availableSuggestions(suggested: readonly string[], selected: readonly string[], limit = 10): string[] {
  const taken = new Set(selected.map((tag) => tag.toLowerCase()))
  return suggested.filter((tag) => !taken.has(tag.toLowerCase())).slice(0, limit)
}

export type TagProblem = 'limit' | 'long' | null

/** Adds a typed tag: trims, drops a leading `#`, ignores empties and case-insensitive duplicates, enforces the backend limits. */
export function addTag(tags: readonly string[], raw: string): { tags: string[]; problem: TagProblem } {
  const tag = raw.trim().replace(/^#+/, '').trim()
  if (!tag) return { tags: [...tags], problem: null }
  if (tags.some((existing) => existing.toLowerCase() === tag.toLowerCase())) return { tags: [...tags], problem: null }
  if (Array.from(tag).length > MAX_TAG_LENGTH) return { tags: [...tags], problem: 'long' }
  if (tags.length >= MAX_TAGS) return { tags: [...tags], problem: 'limit' }
  return { tags: [...tags, tag], problem: null }
}
