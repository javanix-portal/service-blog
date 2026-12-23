import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { en, type Key } from './en'
import { ru } from './ru'
import { uk } from './uk'

export type Locale = 'en' | 'ru' | 'uk'

export const LOCALES: readonly Locale[] = ['en', 'ru', 'uk']

/** Each language named in its own language. */
export const LANGUAGE_NAMES: Record<Locale, string> = { en: 'English', ru: 'Русский', uk: 'Українська' }

const LOCALE_KEY = 'blog-locale'
const dictionaries: Record<Locale, Record<Key, string>> = { en, ru, uk }

function isLocale(value: unknown): value is Locale {
  return LOCALES.some((locale) => locale === value)
}

/** The first supported language of the device (en, ru, uk), else English. */
export function deviceLocale(): Locale {
  const preferred = navigator.languages?.length ? navigator.languages : [navigator.language]
  for (const tag of preferred) {
    const base = tag.toLowerCase().split('-')[0]
    const found = LOCALES.find((locale) => locale === base)
    if (found) return found
  }
  return 'en'
}

/** The language the visitor picked, else the device language. */
export function initialLocale(): Locale {
  try {
    const stored = localStorage.getItem(LOCALE_KEY)
    if (isLocale(stored)) return stored
  } catch { /* storage may be blocked */ }
  return deviceLocale()
}

export function translate(locale: Locale, key: Key, params?: Record<string, string | number>): string {
  const text: string = dictionaries[locale][key] ?? en[key]
  return params ? text.replace(/\{(\w+)\}/g, (_, name: string) => String(params[name] ?? '')) : text
}

/** `base.one|few|many|other` by the plural rule of the locale; `{count}` is filled in. */
export function translatePlural(locale: Locale, base: 'public.likes', count: number): string {
  const form = new Intl.PluralRules(locale).select(count)
  return translate(locale, `${base}.${form}` as Key, { count })
}

type LocaleState = { locale: Locale; setLocale: (locale: Locale) => void }
const LocaleContext = createContext<LocaleState>({ locale: 'en', setLocale: () => undefined })

/** Holds the interface language (device language until the visitor picks one) and keeps `<html lang>` in step. */
export function LocaleProvider({ children, initial }: { children: ReactNode; initial?: Locale }) {
  const [locale, setLocaleState] = useState<Locale>(() => initial ?? initialLocale())
  const value = useMemo<LocaleState>(() => ({
    locale,
    setLocale: (next) => {
      try { localStorage.setItem(LOCALE_KEY, next) } catch { /* the choice then lasts for this page only */ }
      setLocaleState(next)
    },
  }), [locale])
  useEffect(() => { document.documentElement.lang = locale }, [locale])
  return <LocaleContext.Provider value={value}>{children}</LocaleContext.Provider>
}

export function useLocale(): Locale {
  return useContext(LocaleContext).locale
}

export function useSetLocale(): (locale: Locale) => void {
  return useContext(LocaleContext).setLocale
}

export function useT(): (key: Key, params?: Record<string, string | number>) => string {
  const locale = useLocale()
  return useMemo(() => (key, params) => translate(locale, key, params), [locale])
}

export function usePlural(): (base: 'public.likes', count: number) => string {
  const locale = useLocale()
  return useMemo(() => (base, count) => translatePlural(locale, base, count), [locale])
}

export type { Key }
