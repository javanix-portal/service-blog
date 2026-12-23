import type { NavItem } from '@javanix-portal/widgets'
import type { Key } from './i18n/en'
import { visibilityOf, type PostSummary } from './postsLogic'

export const NAV_SETTINGS = 'settings'
const NAV_POST = 'p:'

type Translate = (key: Key) => string

const postNavId = (id: string) => `${NAV_POST}${id}`
export const postIdOfNav = (navId: string) => (navId.startsWith(NAV_POST) ? navId.slice(NAV_POST.length) : null)
export const activeNavId = (settings: boolean, postId: string | null) =>
  settings ? NAV_SETTINGS : postId ? postNavId(postId) : undefined

function StatusGlyph({ kind }: { kind: 'everyone' | 'draft' | 'private' }) {
  return <svg width="14" height="14" viewBox="0 0 14 14" aria-hidden="true" focusable="false">
    {kind === 'everyone' && <circle cx="7" cy="7" r="5" fill="currentColor" />}
    {kind === 'draft' && <circle cx="7" cy="7" r="4.25" fill="none" stroke="currentColor" strokeWidth="1.5" strokeDasharray="2.2 2" />}
    {kind === 'private' && <><circle cx="7" cy="7" r="4.25" fill="none" stroke="currentColor" strokeWidth="1.5" /><path d="M7 2.75a4.25 4.25 0 0 1 0 8.5z" fill="currentColor" /></>}
  </svg>
}

function GearIcon() {
  return <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
    <circle cx="12" cy="12" r="3" /><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z" />
  </svg>
}

/**
 * The left panel: one entry per post (title; the glyph and the spoken hint carry state and audience, a mark flags
 * everything that is not visible to others) and Settings at the end. Entries without `href` are buttons.
 */
export function shellNav(posts: readonly PostSummary[], t: Translate): NavItem[] {
  return [
    ...posts.map((post): NavItem => {
      const visibility = visibilityOf(post.state, post.audience)
      return {
        id: postNavId(post.id),
        label: post.title || t('posts.untitled'),
        icon: <StatusGlyph kind={visibility === 'everyone' ? 'everyone' : post.state === 'draft' ? 'draft' : 'private'} />,
        badge: visibility !== 'everyone',
        badgeLabel: `${t(post.state === 'draft' ? 'state.draft' : 'state.published')}, ${t(post.audience === 'public' ? 'audience.public' : 'audience.private')}`,
      }
    }),
    { id: NAV_SETTINGS, label: t('nav.settings'), icon: <GearIcon /> },
  ]
}
