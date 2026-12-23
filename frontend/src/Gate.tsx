import { Suspense, lazy, useCallback, useEffect, useMemo, useState } from 'react'
import { AppShell as PortalShell, SignInLink, labelsByLocale, markSessionEnded, safeRedirect, useSidebarCollapsed } from '@javanix-portal/widgets'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, csrfParams, onUnauthorized } from './api/client'
import { useLocale, useT } from './i18n'
import { mayDiscardEdits, mayLeaveBlog } from './appState'
import { HeaderActions } from './HeaderActions'
import { SettingsView } from './SettingsView'
import { filterPosts } from './postsLogic'
import { activeNavId, postIdOfNav, shellNav, NAV_SETTINGS } from './shellNav'
import { usePosts } from './usePosts'
import { BrandMark } from './BrandMark'
import { LoginPage } from './LoginPage'
import PublicPage, { publicRoute, type PublicRoute } from './PublicPage'
import { ThemeToggle } from './ThemeToggle'

// The editor (CodeMirror, Markdown rendering) is only needed by signed-in authors; public readers never download it.
const Workspace = lazy(() => import('./Workspace'))

const ME_KEY = ['me']

export default function Gate() {
  const t = useT()
  const locale = useLocale()
  const queryClient = useQueryClient()
  const [accountSettings, setAccountSettings] = useState(false)
  // `initialId` is what the workspace opens (null: a new post); `key` remounts it; `currentId` follows saves for the highlight.
  const [selection, setSelection] = useState<{ initialId: string | null; key: number } | null>(null)
  const [currentId, setCurrentId] = useState<string | null>(null)
  const [search, setSearch] = useState('')
  // A post or author page opened by its link; the workspace stays mounted behind it, and the sidebar leads back to it.
  const [route, setRoute] = useState<PublicRoute | null>(() => publicRoute(window.location.pathname))
  const [collapsed, setCollapsed] = useSidebarCollapsed({ storageKey: 'blog.sidebar' })
  const [signInError] = useState(() => new URLSearchParams(location.search).has('error'))
  const me = useQuery({
    queryKey: ME_KEY,
    retry: false,
    staleTime: 0,
    refetchOnWindowFocus: 'always',
    queryFn: async () => {
      const { data, response } = await api.GET('/api/v1/me')
      if (response.status === 401) return null
      if (!data) throw new Error(t('gate.accountLookupFailed', { status: response.status }))
      return data
    },
  })
  const portal = useQuery({
    queryKey: ['portal'],
    queryFn: async () => {
      const { data, response } = await api.GET('/api/v1/portal')
      if (!data) throw new Error(t('gate.portalUnavailable', { status: response.status }))
      return data
    },
    staleTime: 60_000,
  })
  const { query: postsQuery, posts } = usePosts(Boolean(me.data))
  const logout = useMutation({
    mutationFn: async () => {
      const result = await api.POST('/api/v1/auth/logout', { params: csrfParams() })
      if (!result.data) throw new Error(t('gate.signOutFailed', { status: result.response.status }))
      window.location.assign(result.data.redirectUrl)
    },
  })
  const exportBlogData = async () => {
    const { data, response } = await api.GET('/api/v1/me/export.zip', { parseAs: 'blob' })
    if (!response.ok || !(data instanceof Blob)) throw new Error(t('gate.exportFailed', { status: response.status }))
    const url = URL.createObjectURL(data)
    const link = document.createElement('a')
    link.href = url
    link.download = `blog-export-${new Date().toISOString().slice(0, 10)}.zip`
    link.hidden = true
    document.body.append(link)
    link.click()
    link.remove()
    window.setTimeout(() => URL.revokeObjectURL(url), 5000)
  }
  const deletePortalAccount = async () => {
    const { header } = csrfParams()
    const response = await fetch('/account/delete', {
      method: 'POST',
      credentials: 'same-origin',
      headers: { Accept: 'application/json', ...header },
    })
    if (!response.ok) throw new Error(t('gate.deleteFailed', { status: response.status }))
    let destination: unknown = null
    try { destination = ((await response.json()) as { redirect?: unknown } | null)?.redirect } catch { /* successful deletion remains final */ }
    window.location.assign(typeof destination === 'string' && destination ? safeRedirect(destination) : '/')
  }

  useEffect(() => {
    const onPop = () => setRoute(publicRoute(window.location.pathname))
    window.addEventListener('popstate', onPop)
    return () => window.removeEventListener('popstate', onPop)
  }, [])

  useEffect(() => {
    const url = new URL(location.href)
    if (url.searchParams.has('error')) {
      url.searchParams.delete('error')
      history.replaceState(history.state, '', url.pathname + url.search + url.hash)
    }
  }, [])

  // A 401 from any call ends the session: back to the sign-in gate, which says so.
  useEffect(() => {
    return onUnauthorized(() => {
      if (queryClient.getQueryData(ME_KEY)) markSessionEnded()
      queryClient.setQueryData(ME_KEY, null)
    })
  }, [queryClient])

  const nav = useMemo(() => shellNav(filterPosts(posts, search), t), [posts, search, t])
  const closeNew = useCallback(() => { setSelection(null); setCurrentId(null) }, [])
  const onPostId = useCallback((id: string | null) => setCurrentId(id), [])
  const leavePublic = () => {
    if (!route) return
    window.history.pushState(null, '', '/')
    setRoute(null)
  }
  const openPost = (id: string | null) => {
    leavePublic()
    if (id !== null && id === currentId && selection) { setAccountSettings(false); return }
    if (!mayDiscardEdits(t(id === null ? 'posts.confirmNew' : 'posts.confirmOpen'))) return
    setSelection((previous) => ({ initialId: id, key: (previous?.key ?? 0) + 1 }))
    setCurrentId(id)
    setAccountSettings(false)
  }

  if (me.isPending) return <main className="app-shell"><p className="public-status" role="status">{t('gate.loading')}</p></main>
  if (me.isError) return <main className="app-shell"><p role="alert">{t('gate.unavailable')}</p><button type="button" className="secondary-button" onClick={() => void me.refetch()}>{t('common.retry')}</button></main>
  const fallback = [{ id: 'blog', name: 'Blog', url: `${location.origin}/` }]
  if (!me.data) {
    if (!route) return <LoginPage failed={signInError} appsUrl={portal.data?.appsUrl ?? undefined} />
    // Signed out: the portal header (logo, app switcher) without a sidebar; language and theme live here because there is no Settings.
    return <PortalShell
      appName="Blog"
      logo={<BrandMark />}
      appsUrl={portal.data?.appsUrl ?? undefined}
      appsFallback={fallback}
      currentAppId="blog"
      actions={<div className="header-actions"><ThemeToggle /><SignInLink className="primary-button" labels={labelsByLocale[locale]} /></div>}
      labels={labelsByLocale[locale]}
    >
      <div className="app-shell blog-main"><PublicPage route={route} viewer={null} /></div>
    </PortalShell>
  }

  const mine = route?.kind === 'post' && route.authorId === me.data.id ? route.postId : null
  return <PortalShell
    appName="Blog"
    logo={<BrandMark />}
    appsUrl={portal.data?.appsUrl ?? undefined}
    appsFallback={fallback}
    currentAppId="blog"
    user={{ name: me.data.displayName, avatarUrl: me.data.avatarUrl ?? undefined }}
    onLogout={() => { if (mayLeaveBlog()) logout.mutate() }}
    layout="auto"
    nav={nav}
    activeNavId={activeNavId(accountSettings && !route, route ? mine : currentId)}
    onNavigate={(item, event) => {
      event.preventDefault()
      if (item.id === NAV_SETTINGS) { leavePublic(); setAccountSettings(true) }
      else { const id = postIdOfNav(item.id); if (id) openPost(id) }
    }}
    sidebarCollapsible
    sidebarCollapsed={collapsed}
    onSidebarCollapsedChange={setCollapsed}
    actions={<HeaderActions query={search} onQuery={setSearch} onNew={() => openPost(null)} />}
    labels={labelsByLocale[locale]}
  >
    <div className="app-shell blog-main">
      {postsQuery.error instanceof Error && <div className="error-banner" role="alert">
        <p>{postsQuery.error.message}</p>
        <button type="button" className="secondary-button" disabled={postsQuery.isFetching} onClick={() => void postsQuery.refetch()}>{t('common.retry')}</button>
      </div>}
      {search && nav.length === 1 && <p className="muted" role="status">{t('posts.empty')}</p>}
      {route && <PublicPage route={route} viewer={{ id: me.data.id, onEdit: openPost }} />}
      {accountSettings && !route && <SettingsView appsUrl={portal.data?.appsUrl ?? undefined} onExport={exportBlogData} onDelete={deletePortalAccount} />}
      <div hidden={accountSettings || route !== null}>
        {selection
          ? <Suspense fallback={<p className="public-status" role="status">{t('loading.workspace')}</p>}>
            <Workspace key={selection.key} initialId={selection.initialId} onPostId={onPostId} onClose={closeNew} />
          </Suspense>
          : <section className="welcome"><h1>{t('welcome.title')}</h1><p className="muted">{postsQuery.isPending ? t('posts.loading') : posts.length === 0 ? t('welcome.noPosts') : t('welcome.pick')}</p></section>}
      </div>
    </div>
  </PortalShell>
}
