import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import PublicPage from './PublicPage'

const api = vi.hoisted(() => ({ GET: vi.fn(), PUT: vi.fn(), DELETE: vi.fn() }))
vi.mock('./api/client', () => ({ api, csrfParams: () => ({ header: {} }) }))

const AUTHOR = '11111111-1111-4111-8111-111111111111'
const ID = '22222222-2222-4222-8222-222222222222'
const renderPage = (route: Parameters<typeof PublicPage>[0]['route'], viewer = null) => render(
  <QueryClientProvider client={new QueryClient()}><PublicPage route={route} viewer={viewer} /></QueryClientProvider>)

beforeEach(() => vi.resetAllMocks())

describe('PublicPage', () => {
  it('shows a short author id with a copy action instead of the raw UUID', async () => {
    api.GET.mockResolvedValue({ data: { posts: [] }, response: { status: 200 } })
    const writeText = vi.fn().mockResolvedValue(undefined)
    vi.stubGlobal('navigator', { ...navigator, clipboard: { writeText } })
    renderPage({ kind: 'profile', authorId: AUTHOR })
    expect(await screen.findByText('11111111')).toBeTruthy()
    expect(screen.queryByText(AUTHOR)).toBeNull()
    expect(screen.getByLabelText(`Author · ${AUTHOR}`)).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: 'Copy author ID' }))
    expect(await screen.findByText('Author ID copied')).toBeTruthy()
    expect(writeText).toHaveBeenCalledWith(AUTHOR)
    vi.unstubAllGlobals()
  })

  it('shows the like count with a heart but no like button to anonymous readers', async () => {
    api.GET.mockResolvedValue({ data: { id: ID, authorId: AUTHOR, title: 'T', updatedAt: '2026-01-01T00:00:00Z', markdown: '# T\n\nbody', likeCount: 3 }, response: { status: 200 } })
    renderPage({ kind: 'post', authorId: AUTHOR, postId: ID })
    const count = await screen.findByText('3 likes')
    expect(count.querySelector('svg')).toBeTruthy()
    expect(screen.queryByRole('button', { name: /like/i })).toBeNull()
  })
})
