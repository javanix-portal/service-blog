import { useRef, useState, type RefObject } from 'react'
import type { EditorView } from '@codemirror/view'
import { useT } from './i18n'
import type { Post } from './postsLogic'
import { IMAGE_TYPES, UploadError, defaultAlt, uploadAsset } from './upload'

type UploadStatus = { name: string; percent: number | null; saving: boolean }

type Options = {
  post: Post | null
  /** Saves a never-saved post as a draft so that images have a post to belong to; null when it could not be saved. */
  saveDraft: () => Promise<Post | null>
  editorRef: RefObject<EditorView | null>
  /** Fallback when no editor is mounted: appends to the Markdown. */
  appendMarkdown: (text: string) => void
  /** Called after a reference was inserted (the document changed). */
  onInserted: () => void
  setError: (message: string) => void
  setBusy: (busy: boolean) => void
}

/** Image upload for the editor: state, progress label and `uploadImages`, which inserts `![alt](media:id)` references. */
export function useImageUpload({ post, saveDraft, editorRef, appendMarkdown, onInserted, setError, setBusy }: Options) {
  const t = useT()
  const uploadInput = useRef<HTMLInputElement>(null)
  const uploadingRef = useRef(false)
  const [uploadStatus, setUploadStatus] = useState<UploadStatus | null>(null)

  const uploadErrorMessage = (cause: unknown, name: string) => {
    if (!(cause instanceof UploadError)) return t('upload.failedGeneric')
    if (cause.status === 0) return t('upload.network')
    if (cause.status === 413) return t('upload.tooLarge')
    if (cause.status === 422) return t('upload.quota')
    if (cause.status === 400 && cause.detail) return `${name}: ${cause.detail}`
    return t('upload.failed', { status: cause.status })
  }

  /**
   * Uploads image files to the post (saving a never-saved post first) and inserts references, one after another, at
   * `position` (null: replace the current selection). Markdown never holds image bytes.
   */
  const uploadImages = async (files: File[], position: number | null) => {
    if (files.length === 0) return
    if (uploadingRef.current) { setError(t('upload.busy')); return }
    uploadingRef.current = true
    setError('')
    const problems: string[] = []
    try {
      let target = post
      if (!target) {
        setBusy(true)
        setUploadStatus({ name: '', percent: null, saving: true })
        target = await saveDraft()
        setBusy(false)
        if (!target) return
      }
      const selection = editorRef.current?.state.selection.main
      let from = position ?? selection?.from ?? null
      let to = position ?? selection?.to ?? null
      for (const [index, file] of files.entries()) {
        if (!IMAGE_TYPES.includes(file.type)) { problems.push(t('upload.badType', { name: file.name })); continue }
        setUploadStatus({ name: file.name, percent: null, saving: false })
        try {
          const asset = await uploadAsset(target.authorId, target.id, file,
            (percent) => setUploadStatus({ name: file.name, percent, saving: false }))
          const reference = `${index > 0 && from !== null ? '\n' : ''}![${defaultAlt(file.name) || t('upload.defaultAlt')}](media:${asset.id})`
          const view = editorRef.current
          if (view) {
            const length = view.state.doc.length
            const start = Math.min(from ?? length, length)
            const end = Math.min(Math.max(to ?? start, start), length)
            view.dispatch({ changes: { from: start, to: end, insert: reference }, selection: { anchor: start + reference.length }, userEvent: 'input.paste' })
            from = to = start + reference.length
            view.focus()
          } else {
            appendMarkdown(`\n${reference}\n`)
          }
          onInserted()
        } catch (cause) {
          problems.push(uploadErrorMessage(cause, file.name))
          break
        }
      }
    } finally {
      uploadingRef.current = false
      setBusy(false)
      setUploadStatus(null)
      if (uploadInput.current) uploadInput.current.value = ''
      if (problems.length > 0) setError(problems.join(' '))
    }
  }

  const uploadLabel = uploadStatus === null ? '' : uploadStatus.saving
    ? t('upload.savingFirst')
    : uploadStatus.percent === null
      ? t('upload.progressIndeterminate', { name: uploadStatus.name })
      : t('upload.progress', { name: uploadStatus.name, percent: uploadStatus.percent })
  /** The text next to the progress bar (no percentage: the bar shows it). */
  const uploadText = uploadStatus === null ? '' : uploadStatus.saving ? t('upload.savingFirst') : t('upload.progressIndeterminate', { name: uploadStatus.name })

  return { uploadInput, uploadStatus, uploadImages, uploadLabel, uploadText, uploading: uploadStatus !== null }
}
