import { describe, expect, it } from 'vitest'
import { en } from './en'
import { ru } from './ru'
import { uk } from './uk'
import { translate, translatePlural } from './index'

const placeholders = (text: string) => (text.match(/\{\w+\}/g) ?? []).sort().join()

describe('catalogs', () => {
  it('keep the same placeholders in every language', () => {
    for (const [key, text] of Object.entries(en)) {
      expect(placeholders(ru[key as keyof typeof en]), `ru ${key}`).toBe(placeholders(text))
      expect(placeholders(uk[key as keyof typeof en]), `uk ${key}`).toBe(placeholders(text))
    }
  })
  it('fills parameters and picks plural forms', () => {
    expect(translate('en', 'public.author', { id: 'x' })).toBe('Author · x')
    expect(translatePlural('en', 'public.likes', 1)).toBe('1 like')
    expect(translatePlural('ru', 'public.likes', 2)).toBe('2 лайка')
    expect(translatePlural('ru', 'public.likes', 5)).toBe('5 лайков')
    expect(translatePlural('uk', 'public.likes', 5)).toBe('5 вподобань')
  })
})
