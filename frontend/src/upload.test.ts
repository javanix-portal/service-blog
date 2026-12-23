import { afterEach, describe, expect, it, vi } from 'vitest'
import { UploadError, defaultAlt, uploadAsset } from './upload'
import { onUnauthorized } from './api/client'

class FakeXhr {
  static last: FakeXhr
  headers: Record<string, string> = {}
  upload: { onprogress?: (event: unknown) => void } = {}
  withCredentials = false
  status = 0
  responseText = ''
  method = ''
  url = ''
  body: FormData | null = null
  onload?: () => void
  onerror?: () => void
  onabort?: () => void
  constructor() { FakeXhr.last = this }
  open(method: string, url: string) { this.method = method; this.url = url }
  setRequestHeader(name: string, value: string) { this.headers[name] = value }
  send(body: FormData) { this.body = body }
  answer(status: number, body: unknown) { this.status = status; this.responseText = JSON.stringify(body); this.onload?.() }
}

const file = new File(['x'], 'photo.png', { type: 'image/png' })

afterEach(() => { vi.unstubAllGlobals(); onUnauthorized(() => undefined) })

describe('uploadAsset', () => {
  it('posts multipart with CSRF header and credentials and reports progress', async () => {
    vi.stubGlobal('XMLHttpRequest', FakeXhr)
    document.cookie = 'XSRF-TOKEN=tok'
    const progress: number[] = []
    const result = uploadAsset('a', 'p', file, (value) => progress.push(value))
    const xhr = FakeXhr.last
    xhr.upload.onprogress?.({ lengthComputable: true, loaded: 50, total: 200 })
    xhr.answer(201, { id: 'asset-1', variants: [] })
    await expect(result).resolves.toEqual({ id: 'asset-1' })
    expect(xhr.method).toBe('POST')
    expect(xhr.url).toBe('/api/v1/posts/a/p/assets')
    expect(xhr.withCredentials).toBe(true)
    expect(xhr.headers['X-XSRF-TOKEN']).toBe('tok')
    expect((xhr.body as FormData).get('file')).toBeInstanceOf(File)
    expect(progress).toEqual([25])
  })

  it('rejects with the problem message and status', async () => {
    vi.stubGlobal('XMLHttpRequest', FakeXhr)
    const result = uploadAsset('a', 'p', file, () => undefined)
    FakeXhr.last.answer(400, { errors: [{ message: 'not an image' }] })
    await expect(result).rejects.toMatchObject({ status: 400, detail: 'not an image' })
  })

  it('treats 401 as the end of the session', async () => {
    vi.stubGlobal('XMLHttpRequest', FakeXhr)
    const handler = vi.fn()
    onUnauthorized(handler)
    const result = uploadAsset('a', 'p', file, () => undefined)
    FakeXhr.last.answer(401, null)
    await expect(result).rejects.toBeInstanceOf(UploadError)
    expect(handler).toHaveBeenCalledOnce()
  })

  it('reports a network failure as status 0', async () => {
    vi.stubGlobal('XMLHttpRequest', FakeXhr)
    const result = uploadAsset('a', 'p', file, () => undefined)
    FakeXhr.last.onerror?.()
    await expect(result).rejects.toMatchObject({ status: 0 })
  })
})

describe('defaultAlt', () => {
  it('drops the extension and brackets', () => {
    expect(defaultAlt('holiday photo.final.JPG')).toBe('holiday photo.final')
    expect(defaultAlt('a[1].png')).toBe('a 1')
    expect(defaultAlt('.png')).toBe('')
  })
})
