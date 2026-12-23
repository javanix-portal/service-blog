import { useEffect, useMemo, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { CodeMirrorEditor } from './CodeMirrorEditor'
import { api, csrfParams } from './api/client'
import { renderMarkdown } from './markdown'
import { setUnsavedChecker, setUnsavedExitGuard } from './appState'
import { MarkdownHelp } from './MarkdownHelp'
import { TagInput } from './TagInput'
import { DEFAULT_MARKDOWN, audienceFromChecked, titleOf, type Post, type PostState } from './postsLogic'
import { ConfirmDialog } from '@javanix-portal/widgets'
import { CloseIcon, DownloadIcon, DraftIcon, EditIcon, IconAction, ImageIcon, LinkIcon, PreviewIcon, PrintIcon, SaveIcon, TrashIcon } from './IconAction'
import { MAX_MARKDOWN_BYTES, MAX_TAGS, MAX_TAG_LENGTH } from './limits'
import { useTheme } from './theme'
import { useT, type Key } from './i18n'
import { IMAGE_TYPES } from './upload'
import { useClipboard } from './useClipboard'
import { useImageUpload } from './useImageUpload'
import { usePreviewVisibility, useScrollSync } from './useScrollSync'

const STATE_KEYS: Record<Post['state'], Key> = { draft: 'state.draft', published: 'state.published' }
const AUDIENCE_KEYS: Record<Post['audience'], Key> = { private: 'audience.private', public: 'audience.public' }

const sameTags = (a: readonly string[], b: readonly string[]) => a.length === b.length && a.every((tag, index) => tag === b[index])

export default function Workspace({ initialId, onPostId, onClose }: { initialId: string | null; onPostId: (id: string | null) => void; onClose: () => void }) {
  const t = useT()
  const tRef = useRef(t)
  useEffect(() => { tRef.current = t }, [t])
  const queryClient = useQueryClient()
  const [mode, setMode] = useState<'view' | 'edit'>(initialId ? 'view' : 'edit')
  const [post, setPost] = useState<Post | null>(null)
  const [markdown, setMarkdown] = useState(initialId ? '' : DEFAULT_MARKDOWN)
  const [tags, setTags] = useState<string[]>([])
  const [state, setState] = useState<Post['state']>('draft')
  const [audience, setAudience] = useState<Post['audience']>('private')
  const [busy, setBusy] = useState(initialId !== null)
  const [error, setError] = useState('')
  const [saved, setSaved] = useState(initialId !== null)
  const [confirmDiscard, setConfirmDiscard] = useState(false)
  const [confirmDelete, setConfirmDelete] = useState(false)
  const [deleting, setDeleting] = useState(false)
  const [deleteError, setDeleteError] = useState<string | null>(null)
  // False for a post that exists only because an image upload saved a draft of it: discarding then returns to that draft.
  const [savedByUser, setSavedByUser] = useState(initialId !== null)
  // The form as it is now, for comparing with what a finished save request sent.
  const formRef = useRef({ markdown, tags, audience })
  useEffect(() => { formRef.current = { markdown, tags, audience } }, [markdown, tags, audience])
  const dark = useTheme() === 'dark'
  const { previewVisible, previewShown, mobileLayout, togglePreview } = usePreviewVisibility()
  const link = useClipboard()
  const markdownBytes = useMemo(() => new TextEncoder().encode(markdown).length, [markdown])
  const title = useMemo(() => titleOf(markdown), [markdown])
  const hasUnsavedContent = !saved && (post !== null || markdown !== DEFAULT_MARKDOWN || tags.length > 0)
  const previewQuery = useQuery({
    queryKey: ['blog-preview', markdown, post?.authorId ?? null, post?.id ?? null, dark, t('render.taskDone')],
    retry: false,
    gcTime: 0,
    enabled: mode === 'view' || previewShown,
    queryFn: async () => {
      await new Promise((resolve) => window.setTimeout(resolve, mode === 'view' ? 0 : 180))
      return renderMarkdown(markdown, post ? { authorId: post.authorId, id: post.id } : {}, dark, { taskDone: t('render.taskDone'), taskOpen: t('render.taskOpen') })
    },
  })
  const preview = previewQuery.data ?? ''
  const previewError = previewQuery.error instanceof Error ? previewQuery.error.message : ''
  const rendering = previewQuery.fetchStatus !== 'idle'
  const { editorRef, setEditor, editorScrollRef, previewScrollRef, mobilePane, setMobilePane, onEditorScroll, onPreviewScroll } = useScrollSync({ editing: mode === 'edit', previewShown, mobileLayout, rendered: preview, previewError })

  // The post this workspace was opened for loads once; later switches remount the workspace.
  useEffect(() => {
    if (!initialId) return
    let cancelled = false
    void (async () => {
      try {
        const item = await queryClient.fetchQuery({
          queryKey: ['blog-post', initialId],
          staleTime: 30_000,
          queryFn: async () => {
            const result = await api.GET('/api/v1/me/posts/{postId}', { params: { path: { postId: initialId } } })
            if (result.error) throw new Error(tRef.current('posts.openFailed', { status: result.response.status }))
            return result.data as Post
          },
        })
        if (cancelled) return
        setPost(item)
        setMarkdown(item.markdown)
        setTags(item.tags)
        setState(item.state)
        setAudience(item.audience)
        setSaved(true)
        onPostId(item.id)
      } catch (cause) {
        if (!cancelled) setError(cause instanceof Error ? cause.message : tRef.current('posts.openFailedGeneric'))
      } finally {
        if (!cancelled) setBusy(false)
      }
    })()
    return () => { cancelled = true }
  }, [initialId, queryClient, onPostId])

  useEffect(() => {
    if (!hasUnsavedContent) return
    const warn = (event: BeforeUnloadEvent) => {
      event.preventDefault()
      event.returnValue = ''
    }
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [hasUnsavedContent])

  useEffect(() => setUnsavedExitGuard(() => !hasUnsavedContent || window.confirm(t('posts.confirmLeave'))),
    [hasUnsavedContent, t])
  useEffect(() => setUnsavedChecker(() => hasUnsavedContent), [hasUnsavedContent])

  /**
   * Validates the form and creates or updates the post. Returns null (with the reason shown) when it could not save.
   * `inSync` is false when the form changed while the request ran: those edits are not saved and stay marked unsaved.
   */
  const persist = async (nextState: PostState): Promise<{ post: Post; inSync: boolean } | null> => {
    if (markdownBytes > MAX_MARKDOWN_BYTES || tags.length > MAX_TAGS || tags.some((tag) => Array.from(tag).length > MAX_TAG_LENGTH)) {
      setError(t('save.invalid', { bytes: MAX_MARKDOWN_BYTES.toLocaleString(), tags: MAX_TAGS, length: MAX_TAG_LENGTH }))
      return null
    }
    try {
      const body = { markdown, tags, state: nextState, audience }
      const result = post
        ? await api.PUT('/api/v1/posts/{authorId}/{postId}', {
          params: { ...csrfParams(), path: { authorId: post.authorId, postId: post.id } },
          body,
        })
        : await api.POST('/api/v1/posts', { params: csrfParams(), body })
      if (result.error) throw new Error(t('save.failed', { status: result.response.status }))
      const savedPost = result.data as Post
      const current = formRef.current
      const inSync = current.markdown === body.markdown && sameTags(current.tags, body.tags) && current.audience === body.audience
      setPost(savedPost)
      setState(savedPost.state)
      setAudience(savedPost.audience)
      queryClient.setQueryData(['blog-post', savedPost.id], savedPost)
      setSaved(inSync)
      onPostId(savedPost.id)
      await Promise.all([queryClient.invalidateQueries({ queryKey: ['blog-posts'] }), queryClient.invalidateQueries({ queryKey: ['blog-my-tags'] })])
      return { post: savedPost, inSync }
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : t('save.failedGeneric'))
      return null
    }
  }

  const { uploadInput, uploadStatus, uploadImages, uploadLabel, uploadText, uploading } = useImageUpload({
    post,
    saveDraft: async () => (await persist('draft'))?.post ?? null,
    editorRef,
    appendMarkdown: (text) => setMarkdown((current) => `${current}${text}`),
    onInserted: () => setSaved(false),
    setError,
    setBusy,
  })

  const save = async (nextState: PostState) => {
    setBusy(true)
    setSaved(false)
    setError('')
    const result = await persist(nextState)
    setBusy(false)
    if (!result) return
    setSavedByUser(true)
    // Text typed while the request ran is not saved: stay in the editor instead of hiding it behind the view.
    if (result.inSync) setMode('view')
  }

  /** Leaves the editor without saving: back to the post's view, or (nothing was ever saved) to the landing page. */
  const leaveEditor = () => {
    setConfirmDiscard(false)
    if (!post) { onClose(); return }
    setMarkdown(post.markdown)
    setTags(post.tags)
    setState(post.state)
    setAudience(post.audience)
    setError('')
    setSaved(true)
    setMode('view')
  }
  const discard = () => (hasUnsavedContent ? setConfirmDiscard(true) : leaveEditor())

  const deletePost = async () => {
    if (!post) return
    setDeleting(true)
    setDeleteError(null)
    try {
      const result = await api.DELETE('/api/v1/posts/{authorId}/{postId}', {
        params: { ...csrfParams(), path: { authorId: post.authorId, postId: post.id } },
      })
      if (!result.response.ok) throw new Error(t('delete.failed', { status: result.response.status }))
      queryClient.removeQueries({ queryKey: ['blog-post', post.id] })
      await Promise.all([queryClient.invalidateQueries({ queryKey: ['blog-posts'] }), queryClient.invalidateQueries({ queryKey: ['blog-my-tags'] })])
      onClose()
    } catch (cause) {
      setDeleteError(cause instanceof Error ? cause.message : t('delete.failedGeneric'))
      setDeleting(false)
    }
  }

  const copyLinkAvailable = state === 'published' && audience === 'public'
  const copyStatusText = link.status === 'copied' ? t('public.linkCopied') : link.status === 'failed' ? t('view.copyFailed') : ''
  const statusText = busy ? t('status.saving') : saved ? t('status.saved') : t('status.unsaved')
  const printable = mode === 'edit' && !previewShown ? null : createPortal(<div className="print-only">
    <article className="rendered-post" dangerouslySetInnerHTML={{ __html: preview }} />
  </div>, document.body)

  if (mode === 'view') {
    return (
      <div className="blog-app">
        {error && <div className="error-banner" role="alert">{error}</div>}
        {busy && !post && <p className="muted" role="status">{t('posts.loading')}</p>}
        {(post || !busy) && <>
          <div className="view-bar">
            <div className="view-meta">
              <span className="state-pill">{t(STATE_KEYS[state])}</span>
              <span className="state-pill">{t(AUDIENCE_KEYS[audience])}</span>
              {tags.map((tag) => <span className="tag-chip" key={tag.toLowerCase()}>#{tag}</span>)}
            </div>
            <div className="view-actions">
              <span className="muted" role="status">{copyStatusText}</span>
              <IconAction primary label={t('view.edit')} onClick={() => setMode('edit')}><EditIcon /></IconAction>
              {post && <IconAction label={t('view.copyLink')} tip={copyLinkAvailable ? t('view.copyLink') : t('view.copyLinkPrivate')}
                ariaDisabled={!copyLinkAvailable}
                onClick={() => void link.copy(`${window.location.origin}/${post.authorId}/${post.id}`)}><LinkIcon /></IconAction>}
              {post && <IconAction label={t('toolbar.exportZip')} href={`/api/v1/posts/${post.authorId}/${post.id}/export.zip`} download><DownloadIcon /></IconAction>}
              <IconAction label={t('editor.print')} onClick={() => window.print()}><PrintIcon /></IconAction>
              {post && <IconAction label={t('view.delete')} onClick={() => { setDeleteError(null); setConfirmDelete(true) }}><TrashIcon /></IconAction>}
            </div>
          </div>
          <section className="reader-card view-card">
            {previewError ? <p className="reader-error">{previewError}</p>
              : <article className="rendered-post" aria-busy={rendering} dangerouslySetInnerHTML={{ __html: preview }} />}
          </section>
        </>}
        {confirmDelete && <ConfirmDialog title={t('delete.title')} body={t('delete.body')} confirmLabel={t('delete.confirm')} cancelLabel={t('delete.cancel')}
          busy={deleting} error={deleteError} onConfirm={() => void deletePost()} onCancel={() => setConfirmDelete(false)} />}
        {printable}
      </div>
    )
  }

  return (
    <div className="blog-app">
      {error && <div className="error-banner" role="alert">{error}</div>}
      <div className="blog-meta">
        <TagInput tags={tags} onChange={(next) => { setTags(next); setSaved(false) }} />
      </div>

      <div className="blog-toolbar">
        <label className="check-field" title={t('field.publicHint')}>
          <input type="checkbox" checked={audience === 'public'} aria-describedby="visibility-hint"
            onChange={(event) => { setAudience(audienceFromChecked(event.target.checked)); setSaved(false) }} />{t('field.public')}
        </label>
        <span id="visibility-hint" className="visually-hidden">{t('field.publicHint')}</span>
        <div className="toolbar-buttons">
          <MarkdownHelp />
          {!mobileLayout && <IconAction label={t('editor.preview')} pressed={previewVisible} tip={previewVisible ? t('toolbar.hidePreview') : t('toolbar.showPreview')} onClick={togglePreview}><PreviewIcon /></IconAction>}
          <input ref={uploadInput} type="file" hidden multiple accept={IMAGE_TYPES.join(',')}
            onChange={(event) => { const files = Array.from(event.target.files ?? []); if (files.length) void uploadImages(files, null) }} />
          <IconAction label={t('toolbar.addImage')} tip={t('editor.imageHint')} disabled={uploading} onClick={() => uploadInput.current?.click()}><ImageIcon /></IconAction>
          <IconAction label={t('toolbar.saveDraft')} text={t('toolbar.saveDraft')} disabled={busy || uploading} onClick={() => void save('draft')}><DraftIcon /></IconAction>
          <IconAction primary label={busy ? t('status.saving') : t('toolbar.save')} tip={t('toolbar.save')} text={t('toolbar.save')} disabled={busy || uploading} onClick={() => void save('published')}><SaveIcon /></IconAction>
          <IconAction label={t('toolbar.discard')} onClick={discard}><CloseIcon /></IconAction>
        </div>
        <div className="upload-status" role="status" aria-live="polite">
          {uploading && <>
            <span>{uploadText}</span>
            <progress max={100} value={uploadStatus?.percent ?? undefined} aria-label={uploadLabel} />
          </>}
        </div>
      </div>

      {title === null && <p className="title-warning" role="status">{t('editor.noTitleWarning')}</p>}

      <section className={`workspace editor-codemirror${previewShown ? '' : ' preview-collapsed'}`}>
        <div className="mobile-pane-switch" role="group" aria-label={t('editor.view')}>
          <button type="button" aria-pressed={mobilePane === 'write'} onClick={() => setMobilePane('write')}>{t('editor.write')}</button>
          <button type="button" aria-pressed={mobilePane === 'preview'} onClick={() => setMobilePane('preview')}>{t('editor.preview')}</button>
        </div>
        <div className="pane editor-pane">
          <div className="pane-heading">
            <strong id="markdown-source-label">{t('editor.source')}</strong>
            <span className="pane-count" id="markdown-source-hint">{t('editor.shortcuts')}</span>
          </div>
          <div ref={editorScrollRef} className="editor-content" onScroll={onEditorScroll}>
            <CodeMirrorEditor value={markdown} onChange={(value) => { setMarkdown(value); setSaved(false) }} onView={setEditor} dark={dark}
              labelledBy="markdown-source-label" describedBy="markdown-source-hint" onImageFiles={(files, position) => void uploadImages(files, position)} />
          </div>
        </div>
        {previewShown && (
        <div className="pane preview-pane" role="region" aria-labelledby="preview-title">
          <div className="pane-heading">
            <strong id="preview-title">{t('editor.previewTitle')}</strong>
            <span className="pane-count"><span role="status" aria-live="polite">{rendering ? t('editor.rendering') : ''}</span>{!rendering && t('editor.engine')}</span>
          </div>
          <div ref={previewScrollRef} className="preview-scroll" onScroll={onPreviewScroll}>
            {previewError ? <p className="reader-error">{previewError}</p> : <article className="rendered-post" dangerouslySetInnerHTML={{ __html: preview }} />}
          </div>
        </div>
        )}
      </section>
      <div className="editor-status">
        <span role="status" aria-live="polite">{statusText}</span>
        <span>{t('toolbar.counter', { bytes: markdownBytes.toLocaleString(), max: MAX_MARKDOWN_BYTES.toLocaleString(), tags: tags.length })}</span>
      </div>
      {confirmDiscard && <ConfirmDialog title={t('discard.title')} body={t(post && !savedByUser ? 'discard.bodyDraft' : 'discard.body')} confirmLabel={t('discard.confirm')} cancelLabel={t('discard.cancel')}
        busy={false} error={null} onConfirm={leaveEditor} onCancel={() => setConfirmDiscard(false)} />}
      {printable}
    </div>
  )
}
