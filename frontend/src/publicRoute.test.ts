import { describe, expect, it } from 'vitest'
import { publicRoute } from './PublicPage'

const A = '11111111-1111-4111-8111-111111111111'
const P = '22222222-2222-4222-8222-222222222222'

describe('publicRoute', () => {
  it('parses a post path, with or without trailing slash', () => {
    expect(publicRoute(`/${A}/${P}`)).toEqual({ kind: 'post', authorId: A, postId: P })
    expect(publicRoute(`/${A}/${P}/`)).toEqual({ kind: 'post', authorId: A, postId: P })
  })
  it('parses an author profile', () => {
    expect(publicRoute(`/authors/${A}`)).toEqual({ kind: 'profile', authorId: A })
  })
  it('rejects everything else', () => {
    expect(publicRoute('/')).toBeNull()
    expect(publicRoute('/authors/x')).toBeNull()
    expect(publicRoute(`/${A}/not-a-uuid`)).toBeNull()
    expect(publicRoute(`/${A}/${P}/extra`)).toBeNull()
  })
})
