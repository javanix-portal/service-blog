import { useEffect, useRef, useState } from 'react'
import { CloseIcon, IconAction, PlusIcon, SearchIcon } from './IconAction'
import { useT } from './i18n'

/** The app controls in the portal header: a search button that reveals a text field, and "New post". */
export function HeaderActions({ query, onQuery, onNew }: { query: string; onQuery: (query: string) => void; onNew: () => void }) {
  const t = useT()
  const [open, setOpen] = useState(query !== '')
  const input = useRef<HTMLInputElement>(null)
  const button = useRef<HTMLButtonElement>(null)
  useEffect(() => { if (open) input.current?.focus() }, [open])
  const close = () => { setOpen(false); onQuery(''); button.current?.focus() }
  return <div className="header-actions">
    {open && <input ref={input} type="search" className="header-search" value={query} aria-label={t('search.label')} placeholder={t('search.placeholder')}
      onChange={(event) => onQuery(event.target.value)}
      onKeyDown={(event) => { if (event.key === 'Escape') { event.preventDefault(); close() } }} />}
    <IconAction ref={button} label={open ? t('search.close') : t('search.open')} expanded={open} onClick={() => (open ? close() : setOpen(true))}>
      {open ? <CloseIcon /> : <SearchIcon />}
    </IconAction>
    <IconAction primary label={t('posts.new')} onClick={onNew}><PlusIcon /></IconAction>
  </div>
}
