import { useMemo, useState } from 'react'
import { SIGN_IN_PATH } from '@javanix-portal/widgets'
import { createPortal } from 'react-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, csrfParams } from './api/client'
import { renderMarkdown } from './markdown'
import { CopyIcon, EditIcon, HeartFilledIcon, HeartIcon, IconAction, LinkIcon, PrintIcon } from './IconAction'
import { useClipboard } from './useClipboard'
import { BrandMark } from './BrandMark'
import { useDocumentMeta } from './useDocumentMeta'
import { useT, usePlural, useLocale } from './i18n'
import { useTheme } from './theme'

type PublicPost = { id: string; authorId: string; title: string; updatedAt: string; markdown: string; likeCount: number; liked?: boolean }
type PublicPostSummary = { id: string; authorId: string; title: string; updatedAt: string }
type Route = { kind: 'post'; authorId: string; postId: string } | { kind: 'profile'; authorId: string }
type PublicPageData = { kind: 'post'; post: PublicPost } | { kind: 'profile'; posts: PublicPostSummary[] }

class PublicPageNotFound extends Error {}

export function publicRoute(pathname: string): Route | null {
  const post = /^\/([\da-f]{8}-[\da-f]{4}-[\da-f]{4}-[\da-f]{4}-[\da-f]{12})\/([\da-f]{8}-[\da-f]{4}-[\da-f]{4}-[\da-f]{4}-[\da-f]{12})\/?$/i.exec(pathname)
  if (post) return { kind: 'post', authorId: post[1]!, postId: post[2]! }
  const profile = /^\/authors\/([\da-f]{8}-[\da-f]{4}-[\da-f]{4}-[\da-f]{4}-[\da-f]{12})\/?$/i.exec(pathname)
  if (profile) return { kind: 'profile', authorId: profile[1]! }
  return null
}

/** The signed-in visitor, when there is one: own posts get an Edit shortcut that opens them in the workspace. */
export type Viewer = { id: string; onEdit: (postId: string) => void }

export type PublicRoute = Route

/** The app name over the messages of a page that cannot be shown, so that the screen says where the visitor is. */
function Brand() {
  return <p className="public-brand"><BrandMark />Blog</p>
}

const hasHeading = (html: string) => /<h1[\s>]/i.test(html)

/**
 * The content of a post or author page, placed in the portal shell (signed in: with the sidebar) or in the lean
 * signed-out frame (`viewer` null: a banner explains what signing in adds). The frame itself comes from the caller.
 */
export default function PublicPage({ route, viewer }: { route: Route; viewer: Viewer | null }) {
  const t = useT()
  const locale = useLocale()
  const link = useClipboard()
  const authorId = useClipboard()
  const date = (iso: string) => new Intl.DateTimeFormat(locale, { dateStyle: 'medium' }).format(new Date(iso))
  const plural = usePlural()
  const dark = useTheme() === 'dark'
  const queryClient = useQueryClient()
  const [likeError, setLikeError] = useState<string | null>(null)
  const likeMutation = useMutation({
    mutationFn: async (post: PublicPost) => {
      const params = { path: { authorId: post.authorId, postId: post.id }, ...csrfParams() }
      if (post.liked) {
        const result = await api.DELETE('/api/v1/posts/{authorId}/{postId}/like', { params })
        if (result.response.status === 401) return 'login' as const
        if (!result.response.ok) throw new Error(t('public.unlikeFailed', { status: result.response.status }))
      } else {
        const result = await api.PUT('/api/v1/posts/{authorId}/{postId}/like', { params })
        if (result.response.status === 401) return 'login' as const
        if (!result.response.ok) throw new Error(t('public.likeFailed', { status: result.response.status }))
      }
      return 'done' as const
    },
    onSuccess: (outcome) => {
      setLikeError(null)
      if (outcome === 'login') window.location.assign(SIGN_IN_PATH)
      else void queryClient.invalidateQueries({ queryKey: ['public-page'] })
    },
    onError: (error) => setLikeError(error instanceof Error ? error.message : t('public.likeFailedGeneric')),
  })
  const pageQuery = useQuery<PublicPageData>({
    queryKey: ['public-page', route.kind, route.authorId, route.kind === 'post' ? route.postId : null],
    retry: false,
    queryFn: async () => {
      if (route.kind === 'post') {
        const result = await api.GET('/api/v1/posts/{authorId}/{postId}', {
          params: { path: { authorId: route.authorId, postId: route.postId } },
        })
        if (result.error) {
          if (result.response.status === 404) throw new PublicPageNotFound()
          throw new Error(t('public.postFailed', { status: result.response.status }))
        }
        return { kind: 'post', post: result.data as PublicPost }
      }
      const result = await api.GET('/api/v1/authors/{authorId}', {
        params: { path: { authorId: route.authorId } },
      })
      if (result.error) {
        if (result.response.status === 404) throw new PublicPageNotFound()
        throw new Error(t('public.profileFailed', { status: result.response.status }))
      }
      if (!result.data) throw new Error(t('public.profileEmpty'))
      return { kind: 'profile', posts: result.data.posts as PublicPostSummary[] }
    },
  })
  const post = pageQuery.data?.kind === 'post' ? pageQuery.data.post : null
  const authorPosts = pageQuery.data?.kind === 'profile' ? pageQuery.data.posts : []
  const renderQuery = useQuery({
    queryKey: ['public-render', post?.authorId ?? null, post?.id ?? null, post?.markdown ?? null, dark, t('render.taskDone')],
    enabled: post !== null,
    retry: false,
    gcTime: 0,
    queryFn: () => post
      ? renderMarkdown(post.markdown, { authorId: post.authorId, id: post.id }, dark, { taskDone: t('render.taskDone'), taskOpen: t('render.taskOpen') })
      : Promise.resolve(''),
  })
  const html = renderQuery.data ?? ''
  const status = pageQuery.isPending || (post !== null && renderQuery.isPending)
    ? 'loading'
    : pageQuery.error instanceof PublicPageNotFound
      ? 'missing'
      : pageQuery.isError || renderQuery.isError
        ? 'error'
        : 'ready'

  // The tab shows the post title (or the profile) and link previews get a short excerpt of the rendered text.
  const description = useMemo(() => {
    if (!html) return null
    // DOMParser documents are inert: unlike innerHTML on a detached element they do not fetch the images.
    const text = (new DOMParser().parseFromString(html, 'text/html').body.textContent ?? '').replace(/\s+/g, ' ').trim()
    return text ? Array.from(text).slice(0, 160).join('') : null
  }, [html])
  useDocumentMeta(
    status !== 'ready' ? null : post ? t('public.pageTitle', { title: post.title }) : t('public.profilePageTitle'),
    post ? description : null,
  )

  const own = viewer !== null && post !== null && viewer.id === post.authorId
  const printContent = route.kind === 'post' && post ? createPortal(
    <div className="print-only public-print">{!hasHeading(html) && <h1>{post.title}</h1>}<article className="rendered-post" dangerouslySetInnerHTML={{ __html: html }} /></div>,
    document.body,
  ) : null
  const missingBlock = <section className="public-status"><Brand /><h1>{t('public.notFoundTitle')}</h1><p>{t('public.notFoundBody')}</p>
    <a className="secondary-button public-home" href="/">{t('public.open')}</a></section>

  return <div className="public-page">
    {!viewer && <p className="public-banner" role="status">{t('public.banner')}</p>}
    {status === 'loading' && <p className="public-status" role="status">{t('public.loading')}</p>}
    {status === 'missing' && missingBlock}
    {status === 'error' && <section className="public-status"><Brand /><h1>{t('public.errorTitle')}</h1><p>{t('public.errorBody')}</p><button type="button" className="secondary-button" onClick={() => void pageQuery.refetch()}>{t('common.retry')}</button></section>}
    {status === 'ready' && route.kind === 'post' && post && <>
      <div className="view-bar">
        <div className="view-meta">
          <a className="public-author" href={`/authors/${post.authorId}`}>{t('public.authorProfile')}</a>
          <span className="muted">{date(post.updatedAt)}</span>
          <span className="like-control">
            {viewer && <button type="button" className="secondary-button like-button" aria-pressed={post.liked === true} disabled={likeMutation.isPending}
              onClick={() => likeMutation.mutate(post)}>{post.liked ? <HeartFilledIcon /> : <HeartIcon />} {post.liked ? t('public.liked') : t('public.like')}</button>}
            <span className="like-count" role="status">{!viewer && <HeartFilledIcon />}{plural('public.likes', post.likeCount)}</span>
            {likeError && <span role="alert" className="muted">{likeError}</span>}
          </span>
        </div>
        <div className="view-actions">
          <span className="muted" role="status">{link.status === 'copied' ? t('public.linkCopied') : link.status === 'failed' ? t('public.copyFailed') : ''}</span>
          {own && viewer && <IconAction primary label={t('view.edit')} onClick={() => viewer.onEdit(post.id)}><EditIcon /></IconAction>}
          <IconAction label={t('view.copyLink')} onClick={() => void link.copy(window.location.href)}><LinkIcon /></IconAction>
          <IconAction label={t('editor.print')} onClick={() => window.print()}><PrintIcon /></IconAction>
        </div>
      </div>
      <article className="reader-card view-card">
        <div className="rendered-post">{!hasHeading(html) && <h1>{post.title}</h1>}<div dangerouslySetInnerHTML={{ __html: html }} /></div>
      </article>
    </>}
    {status === 'ready' && route.kind === 'profile' && <section className="reader-card view-card public-profile">
      <header className="profile-head">
        <h1>{t('public.postsHeading')}</h1>
        <p className="profile-id">
          <span className="author-badge" title={t('public.author', { id: route.authorId })} aria-label={t('public.author', { id: route.authorId })}>
            <span>{t('public.authorBadge')}</span><code>{route.authorId.slice(0, 8)}</code>
          </span>
          <IconAction label={t('public.copyAuthorId')} onClick={() => void authorId.copy(route.authorId)}><CopyIcon /></IconAction>
          <span className="muted" role="status">{authorId.status === 'copied' ? t('public.authorIdCopied') : authorId.status === 'failed' ? t('public.copyFailed') : ''}</span>
        </p>
      </header>
      {authorPosts.length === 0 ? <p className="muted">{t('public.noPosts')}</p> : <ul className="profile-posts">
        {authorPosts.map((item) => <li key={item.id}><a href={`/${item.authorId}/${item.id}`}><span className="profile-post-title">{item.title}</span><time className="muted" dateTime={item.updatedAt}>{date(item.updatedAt)}</time></a></li>)}
      </ul>}
    </section>}
    {printContent}
  </div>
}
