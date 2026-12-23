import { useQuery } from '@tanstack/react-query'
import { AboutGroup, AccountDataSection, SelectRow, SettingsGroup, SettingsLayout, labelsByLocale } from '@javanix-portal/widgets'
import { api } from './api/client'
import { LANGUAGE_NAMES, LOCALES, useLocale, useSetLocale, useT, type Locale } from './i18n'
import { setTheme, useTheme, type Theme } from './theme'

const SOURCE_URL = 'https://github.com/javanix-portal/service-blog'
const LICENCE = 'AGPL-3.0-or-later'
const APP_VERSION: string = import.meta.env.VITE_APP_VERSION || 'dev'

/** Sections as in the other portal apps: Preferences (language, theme), About (versions, licence, source, legal), account data (export, delete). */
export function SettingsView({ appsUrl, onExport, onDelete }: { appsUrl?: string; onExport: () => Promise<void>; onDelete: () => Promise<void> }) {
  const t = useT()
  const locale = useLocale()
  const setLocale = useSetLocale()
  const theme = useTheme()
  const labels = labelsByLocale[locale]
  const info = useQuery({
    queryKey: ['server-info'],
    staleTime: 60_000,
    retry: false,
    queryFn: async () => {
      const { data, response } = await api.GET('/api/v1/info')
      if (!data) throw new Error(String(response.status))
      return data
    },
  })
  const server = info.data
  return <div className="settings-view">
    <SettingsLayout title={t('nav.settings')}>
      <SettingsGroup title={t('gate.preferences')}>
        <SelectRow label={t('common.language')} value={locale} onChange={(code) => setLocale(code as Locale)}>
          {LOCALES.map((code) => <option key={code} value={code} lang={code}>{LANGUAGE_NAMES[code]}</option>)}
        </SelectRow>
        <SelectRow label={t('settings.theme')} value={theme} onChange={(value) => setTheme(value as Theme)}>
          <option value="light">{t('theme.light')}</option>
          <option value="dark">{t('theme.dark')}</option>
        </SelectRow>
      </SettingsGroup>
      <AboutGroup
        title={t('about.title')}
        appName="Blog"
        version={APP_VERSION}
        serverVersion={server ? (server.commit === 'unknown' ? server.version : `${server.version} (${server.commit})`) : undefined}
        serverState={server ? undefined : info.isError ? 'unavailable' : 'loading'}
        licence={LICENCE}
        sourceUrl={SOURCE_URL}
        appsUrl={appsUrl}
        labels={labels}
      />
      <AccountDataSection title={t('gate.blogData')} deleteBody={t('gate.deleteBody')} onExport={onExport} onDelete={onDelete} labels={labels} />
    </SettingsLayout>
  </div>
}
