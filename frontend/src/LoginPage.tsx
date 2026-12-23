import { lazy, Suspense } from 'react'
import { PortalLegalLinks, SessionEndedNotice, SignInLink, labelsByLocale } from '@javanix-portal/widgets'
import { useLocale, useT } from './i18n'

// a faded picture of a sample post behind the card; loaded after the first paint, the plain page is the fallback
const SamplePreview = lazy(() => import('./SamplePreview'))

export function LoginPage({ failed, appsUrl }: { failed: boolean; appsUrl?: string }) {
  const t = useT()
  const locale = useLocale()
  return <>
    <Suspense fallback={null}><SamplePreview /></Suspense>
    <main className="sign-in-page">
      <section className="sign-in-card">
        <div>
          <h1>{t('gate.signInTitle')}</h1>
          <p className="muted">{t('gate.signInSubtitle')}</p>
        </div>
        <SessionEndedNotice labels={labelsByLocale[locale]} />
        {failed && <p role="alert">{t('gate.signInError')}</p>}
        <SignInLink className="primary-button">{t('gate.signInButton')}</SignInLink>
        {appsUrl && <PortalLegalLinks appsUrl={appsUrl} labels={labelsByLocale[locale]} />}
      </section>
    </main>
  </>
}
