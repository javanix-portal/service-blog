import { beforeEach, describe, expect, it, vi } from 'vitest'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import Workspace from './Workspace'

const api = vi.hoisted(() => ({ GET: vi.fn(), POST: vi.fn(), PUT: vi.fn(), DELETE: vi.fn() }))
vi.mock('./api/client', () => ({ api, csrfParams: () => ({ header: {} }), onUnauthorized: () => () => {}, reportUnauthorized: () => {} }))
const uploadAsset = vi.hoisted(() => vi.fn())
vi.mock('./upload', async (original) => ({ ...(await original<typeof import('./upload')>()), uploadAsset }))
vi.mock('./CodeMirrorEditor', () => ({
  CodeMirrorEditor: ({ value, onChange }: { value: string; onChange: (value: string) => void }) =>
    <textarea data-testid="editor" value={value} onChange={(event) => onChange(event.target.value)} />,
}))

const AUTHOR = '11111111-1111-4111-8111-111111111111'
const ID = '22222222-2222-4222-8222-222222222222'
const post = (over: object = {}) => ({ id: ID, authorId: AUTHOR, title: 'T', state: 'draft', audience: 'private', updatedAt: '2026-01-01T00:00:00Z', tags: [], markdown: '# Saved\n', likeCount: 0, ...over })
const ok = (data: unknown) => ({ data, response: { status: 200, ok: true } })

function setup(initialId: string | null = null) {
  const onClose = vi.fn()
  const onPostId = vi.fn()
  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <Workspace initialId={initialId} onPostId={onPostId} onClose={onClose} /></QueryClientProvider>)
  return { onClose, onPostId }
}
const type = (text: string) => fireEvent.change(screen.getByTestId('editor'), { target: { value: text } })
const button = (name: RegExp | string) => screen.getByRole('button', { name })

beforeEach(() => {
  vi.resetAllMocks()
  localStorage.clear()
})

describe('saving', () => {
  it('keeps text typed during the request unsaved and stays in the editor', async () => {
    let resolve!: (value: unknown) => void
    api.POST.mockReturnValue(new Promise((r) => { resolve = r }))
    setup()
    type('# One\n')
    fireEvent.click(button('Save'))
    type('# One\nand more typed meanwhile')
    await act(async () => { resolve(ok(post({ markdown: '# One\n', state: 'published' }))) })
    await waitFor(() => expect(screen.getByText('Unsaved changes')).toBeTruthy())
    expect(screen.getByTestId('editor')).toBeTruthy()
  })

  it('marks the post saved and shows it when nothing changed meanwhile', async () => {
    api.POST.mockResolvedValue(ok(post({ markdown: '# One\n', state: 'published' })))
    setup()
    type('# One\n')
    fireEvent.click(button('Save'))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Edit' })).toBeTruthy())
    expect(screen.queryByTestId('editor')).toBeNull()
  })
})

describe('discarding', () => {
  it('goes to the landing page for a post that was never saved', () => {
    const { onClose } = setup()
    fireEvent.click(button('Discard changes'))
    expect(onClose).toHaveBeenCalled()
  })

  it('returns to the auto-saved draft after an image upload instead of orphaning it', async () => {
    api.POST.mockResolvedValue(ok(post({ markdown: '# Title\n\nmain text\n' })))
    uploadAsset.mockResolvedValue({ id: '33333333-3333-4333-8333-333333333333' })
    const { onClose } = setup()
    const input = document.querySelector<HTMLInputElement>('input[type=file]')!
    fireEvent.change(input, { target: { files: [new File(['x'], 'cat.png', { type: 'image/png' })] } })
    await waitFor(() => expect(uploadAsset).toHaveBeenCalled())
    await waitFor(() => expect((screen.getByTestId('editor') as HTMLTextAreaElement).value).toContain('media:3333'))
    fireEvent.click(button('Discard changes'))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText(/draft saved while uploading/i)).toBeTruthy()
    fireEvent.click(within(dialog).getByRole('button', { name: 'Discard' }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Edit' })).toBeTruthy())
    expect(onClose).not.toHaveBeenCalled()
  })
})

describe('view mode', () => {
  const open = async (over: object = {}) => {
    api.GET.mockResolvedValue(ok(post(over)))
    const handlers = setup(ID)
    await screen.findByRole('button', { name: 'Edit' })
    return handlers
  }

  it('deletes the post after confirmation and returns to the landing page', async () => {
    api.DELETE.mockResolvedValue({ response: { status: 204, ok: true } })
    const { onClose } = await open()
    fireEvent.click(button('Delete post'))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText(/images/)).toBeTruthy()
    fireEvent.click(within(dialog).getByRole('button', { name: 'Delete' }))
    await waitFor(() => expect(onClose).toHaveBeenCalled())
    expect(api.DELETE).toHaveBeenCalledWith('/api/v1/posts/{authorId}/{postId}', expect.objectContaining({ params: expect.objectContaining({ path: { authorId: AUTHOR, postId: ID } }) }))
  })

  it('shows a delete error and keeps the post', async () => {
    api.DELETE.mockResolvedValue({ response: { status: 500, ok: false } })
    const { onClose } = await open()
    fireEvent.click(button('Delete post'))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Delete' }))
    expect((await screen.findByRole('alert')).textContent).toContain('500')
    expect(onClose).not.toHaveBeenCalled()
  })

  it('keeps the copy-link tooltip reachable (aria-disabled) and ignores the click for non-public posts', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined)
    vi.stubGlobal('navigator', { ...navigator, clipboard: { writeText } })
    await open()
    const copy = button('Copy link')
    expect(copy.getAttribute('aria-disabled')).toBe('true')
    expect((copy as HTMLButtonElement).disabled).toBe(false)
    expect(copy.getAttribute('data-tip')).toMatch(/only for published public/)
    fireEvent.click(copy)
    expect(writeText).not.toHaveBeenCalled()
    vi.unstubAllGlobals()
  })

  it('announces copied and failed outcomes for a public post', async () => {
    const writeText = vi.fn().mockResolvedValueOnce(undefined).mockRejectedValueOnce(new Error('denied'))
    vi.stubGlobal('navigator', { ...navigator, clipboard: { writeText } })
    await open({ state: 'published', audience: 'public' })
    fireEvent.click(button('Copy link'))
    expect(await screen.findByText('Link copied')).toBeTruthy()
    expect(writeText).toHaveBeenCalledWith(`${window.location.origin}/${AUTHOR}/${ID}`)
    fireEvent.click(button('Copy link'))
    expect(await screen.findByText('Copy failed')).toBeTruthy()
    vi.unstubAllGlobals()
  })
})
