import { CSRF_COOKIE, CSRF_HEADER, readCookie } from '@javanix-portal/widgets'
import { reportUnauthorized } from './api/client'

/** Image types the media API accepts (JPEG, PNG, GIF, WebP, AVIF, SVG). */
export const IMAGE_TYPES: readonly string[] = ['image/jpeg', 'image/png', 'image/gif', 'image/webp', 'image/avif', 'image/svg+xml']

export class UploadError extends Error {
  /** `status` is 0 when the request never got an answer. */
  constructor(readonly status: number, readonly detail?: string) {
    super(detail ?? `Upload failed (${status}).`)
  }
}

export type UploadedAsset = { id: string }

/**
 * Sends one image as multipart field `file`. XMLHttpRequest is used for upload progress; the CSRF header and the
 * same-origin session cookie are sent like the generated client does. A 401 ends the session through the shared hook.
 */
export function uploadAsset(authorId: string, postId: string, file: File, onProgress: (percent: number) => void): Promise<UploadedAsset> {
  return new Promise((resolve, reject) => {
    const request = new XMLHttpRequest()
    request.open('POST', `/api/v1/posts/${authorId}/${postId}/assets`)
    request.withCredentials = true
    request.setRequestHeader('Accept', 'application/json')
    request.setRequestHeader(CSRF_HEADER, readCookie(CSRF_COOKIE, document.cookie) ?? '')
    request.upload.onprogress = (event) => {
      if (event.lengthComputable && event.total > 0) onProgress(Math.min(100, Math.round((event.loaded / event.total) * 100)))
    }
    request.onerror = () => reject(new UploadError(0))
    request.onabort = () => reject(new UploadError(0))
    request.onload = () => {
      let body: unknown = null
      try { body = JSON.parse(request.responseText) } catch { /* not JSON */ }
      if (request.status >= 200 && request.status < 300) {
        const id = (body as { id?: unknown } | null)?.id
        if (typeof id === 'string') resolve({ id })
        else reject(new UploadError(request.status))
        return
      }
      if (request.status === 401) reportUnauthorized()
      const detail = (body as { errors?: { message?: unknown }[] } | null)?.errors?.[0]?.message
      reject(new UploadError(request.status, typeof detail === 'string' ? detail : undefined))
    }
    const form = new FormData()
    form.append('file', file)
    request.send(form)
  })
}

/** The file name without its extension: the default alt text. */
export function defaultAlt(fileName: string): string {
  return fileName.replace(/\.[^./\\]*$/, '').replace(/[[\]\r\n]/g, ' ').replace(/\s+/g, ' ').trim()
}
