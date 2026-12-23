import { useEffect, useId, useState, type KeyboardEvent } from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { api } from './api/client'
import { useT } from './i18n'
import { MAX_TAG_LENGTH, MAX_TAGS, addTag, availableSuggestions, type TagProblem } from './postsLogic'

export const SUGGESTION_LIMIT = 10
const DEBOUNCE_MS = 200

/** The server's tag suggestions for the typed text (the server filters; at most 10), debounced. */
function useTagSuggestions(text: string, enabled: boolean) {
  const needle = text.trim().replace(/^#+/, '')
  const [debounced, setDebounced] = useState(needle)
  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(needle), DEBOUNCE_MS)
    return () => window.clearTimeout(timer)
  }, [needle])
  const query = useQuery({
    queryKey: ['blog-my-tags', debounced],
    enabled,
    retry: false,
    staleTime: 30_000,
    placeholderData: keepPreviousData,
    queryFn: async ({ signal }) => {
      const result = await api.GET('/api/v1/me/tags', { params: { query: { q: debounced, limit: SUGGESTION_LIMIT } }, signal })
      if (result.error) throw new Error(String(result.response.status))
      return result.data ?? []
    },
  })
  return query.data ?? []
}

/** Chips plus a combobox that suggests the author's existing tags (asked from the server); Enter or comma adds, Backspace removes the last. */
export function TagInput({ tags, onChange }: { tags: string[]; onChange: (tags: string[]) => void }) {
  const t = useT()
  const id = useId()
  const [text, setText] = useState('')
  const [open, setOpen] = useState(false)
  const [active, setActive] = useState(-1)
  const [problem, setProblem] = useState<TagProblem>(null)
  const suggestions = availableSuggestions(useTagSuggestions(text, open), tags, SUGGESTION_LIMIT)
  const showList = open && suggestions.length > 0

  const commit = (raw: string) => {
    const result = addTag(tags, raw)
    setProblem(result.problem)
    if (result.problem === null) {
      if (result.tags.length !== tags.length) onChange(result.tags)
      setText('')
      setActive(-1)
    }
  }

  const onKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'ArrowDown') {
      event.preventDefault()
      setOpen(true)
      setActive((index) => (suggestions.length === 0 ? -1 : (index + 1) % suggestions.length))
    } else if (event.key === 'ArrowUp') {
      event.preventDefault()
      setActive((index) => (suggestions.length === 0 ? -1 : (index <= 0 ? suggestions.length - 1 : index - 1)))
    } else if (event.key === 'Enter' || event.key === ',') {
      if (event.key === 'Enter' && !text.trim() && active < 0) return
      event.preventDefault()
      commit(showList && active >= 0 ? suggestions[active]! : text)
    } else if (event.key === 'Escape') {
      if (open) { event.preventDefault(); event.stopPropagation(); setOpen(false); setActive(-1) }
    } else if (event.key === 'Backspace' && !text && tags.length > 0) {
      onChange(tags.slice(0, -1))
    }
  }

  return <div className="tag-input">
    <label htmlFor={`${id}-input`} className="field-label">{t('field.tags')}</label>
    <div className="tag-input-box" title={t('tags.hint', { count: tags.length, max: MAX_TAGS })}>
      {tags.map((tag) => <span className="tag-chip" key={tag.toLowerCase()}>
        #{tag}
        <button type="button" aria-label={t('tags.remove', { tag })} onClick={() => onChange(tags.filter((value) => value !== tag))}><span aria-hidden="true">×</span></button>
      </span>)}
      <input id={`${id}-input`} role="combobox" aria-expanded={showList} aria-controls={`${id}-list`} aria-autocomplete="list"
        aria-activedescendant={showList && active >= 0 ? `${id}-opt-${active}` : undefined} aria-describedby={`${id}-hint`}
        autoComplete="off" value={text} placeholder={tags.length === 0 ? t('field.tagsPlaceholder') : ''}
        onChange={(event) => { setText(event.target.value); setOpen(true); setActive(-1); setProblem(null) }}
        onFocus={() => setOpen(true)}
        onBlur={() => { setOpen(false); setActive(-1); if (text.trim()) commit(text) }}
        onKeyDown={onKeyDown} />
    </div>
    {showList && <ul className="tag-suggestions" id={`${id}-list`} role="listbox" aria-label={t('tags.suggestions')}>
      {suggestions.map((tag, index) => <li key={tag} id={`${id}-opt-${index}`} role="option" aria-selected={index === active}
        className={index === active ? 'active' : undefined}
        onMouseDown={(event) => { event.preventDefault(); commit(tag) }}>#{tag}</li>)}
    </ul>}
    {problem && <small className="field-problem tag-problem" role="alert">
      {problem === 'limit' ? t('tags.limit', { max: MAX_TAGS }) : t('tags.tooLong', { max: MAX_TAG_LENGTH })}
    </small>}
    <span id={`${id}-hint`} className="visually-hidden">{t('tags.hint', { count: tags.length, max: MAX_TAGS })}</span>
  </div>
}
