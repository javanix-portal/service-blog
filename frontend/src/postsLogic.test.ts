import { describe, expect, it } from 'vitest'
import { DEFAULT_MARKDOWN, addTag, audienceFromChecked, availableSuggestions, filterPosts, titleOf, visibilityOf } from './postsLogic'

describe('audience mapping', () => {
  it('maps the checkbox to the API value', () => {
    expect(audienceFromChecked(true)).toBe('public')
    expect(audienceFromChecked(false)).toBe('private')
  })
  it('is visible to everyone only when published and public', () => {
    expect(visibilityOf('published', 'public')).toBe('everyone')
    expect(visibilityOf('draft', 'public')).toBe('publicDraft')
    expect(visibilityOf('published', 'private')).toBe('privatePublished')
    expect(visibilityOf('draft', 'private')).toBe('privateDraft')
  })
})

describe('post search', () => {
  const posts = [{ title: 'Trip to Oslo', tags: ['travel'] }, { title: 'Notes', tags: ['Architecture'] }]
  it('matches title and tags case-insensitively', () => {
    expect(filterPosts(posts, 'oslo')).toHaveLength(1)
    expect(filterPosts(posts, 'ARCH')).toEqual([posts[1]])
    expect(filterPosts(posts, '  ')).toHaveLength(2)
    expect(filterPosts(posts, 'nothing')).toEqual([])
  })
})

describe('tags', () => {
  it('limits server suggestions to 10 and drops the selected ones', () => {
    const all = Array.from({ length: 14 }, (_, i) => `t${i}`)
    expect(availableSuggestions(all, [])).toHaveLength(10)
    expect(availableSuggestions(['Food', 'art'], ['FOOD'])).toEqual(['art'])
    expect(availableSuggestions(all, ['t0'], 3)).toEqual(['t1', 't2', 't3'])
  })
  it('adds tags within the backend limits', () => {
    expect(addTag(['a'], ' #B ')).toEqual({ tags: ['a', 'B'], problem: null })
    expect(addTag(['a'], 'A')).toEqual({ tags: ['a'], problem: null })
    expect(addTag(['a'], '   ').tags).toEqual(['a'])
    expect(addTag([], 'x'.repeat(21)).problem).toBe('long')
    expect(addTag([], 'я'.repeat(20)).problem).toBeNull()
    const full = Array.from({ length: 10 }, (_, i) => `t${i}`)
    expect(addTag(full, 'new')).toEqual({ tags: full, problem: 'limit' })
  })
})

describe('titleOf', () => {
  it('uses the first heading', () => {
    expect(titleOf(DEFAULT_MARKDOWN)).toBe('Title')
    expect(titleOf('intro\n\n## Second level\n# Later')).toBe('Second level')
    expect(titleOf('  ### Closed ###  ')).toBe('Closed')
  })
  it('ignores headings in code fences', () => {
    expect(titleOf('```md\n# not a title\n```\n# Real')).toBe('Real')
    expect(titleOf('~~~\n# x\n~~~')).toBeNull()
    expect(titleOf('```\n# never closed')).toBeNull()
  })
  it('is null without a usable heading', () => {
    expect(titleOf('')).toBeNull()
    expect(titleOf('just text\n#hashtag')).toBeNull()
    expect(titleOf('#\ntext')).toBeNull()
  })
})
