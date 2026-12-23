import { useQuery } from '@tanstack/react-query'
import { api } from './api/client'
import { useT } from './i18n'
import type { PostSummary } from './postsLogic'

export const POSTS_KEY = ['blog-posts']
const EMPTY: PostSummary[] = []

/** The signed-in user's post summaries (drafts and private ones included); shared by the sidebar and the editor. */
export function usePosts(enabled = true) {
  const t = useT()
  const query = useQuery<PostSummary[]>({
    queryKey: POSTS_KEY,
    retry: false,
    enabled,
    queryFn: async () => {
      const result = await api.GET('/api/v1/posts')
      // A 401 is handled for every call by the API client (back to the sign-in gate).
      if (result.error) throw new Error(t('posts.loadFailed', { status: result.response.status }))
      return (result.data ?? []) as PostSummary[]
    },
  })
  return { query, posts: query.data ?? EMPTY }
}
