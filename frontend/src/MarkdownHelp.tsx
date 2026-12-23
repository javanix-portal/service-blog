import { useEffect, useState } from 'react'
import { Dialog } from '@javanix-portal/widgets'
import { useT } from './i18n'

/** A "?" button next to the editor that opens the legend of the Markdown extras this blog renders. */
export function MarkdownHelp() {
  const t = useT()
  const [open, setOpen] = useState(false)
  // The widgets Dialog closes on Escape only while focus is inside it; focus can end up elsewhere (the opener is made
  // inert behind the dialog), so Escape is also taken at the document while the dialog is open.
  useEffect(() => {
    if (!open) return
    const onKeyDown = (event: KeyboardEvent) => { if (event.key === 'Escape') setOpen(false) }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [open])
  return <>
    <button type="button" className="icon-action help-button" onClick={() => setOpen(true)} aria-haspopup="dialog"
      aria-label={t('help.button')} data-tip={t('help.button')}>
      <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
        <circle cx="12" cy="12" r="9.5" /><path d="M9.2 9.3a2.9 2.9 0 0 1 5.6 1c0 1.9-2.8 2.3-2.8 4.1" /><circle cx="12" cy="17.6" r=".6" fill="currentColor" />
      </svg>
    </button>
    {open && <Dialog title={t('help.title')} onClose={() => setOpen(false)} className="markdown-help">
      <dl>
        <dt>{t('help.images')}</dt><dd><code>![alt](media:ID)</code> {t('help.imagesNote')}</dd>
        <dt>{t('help.gallery')}</dt><dd><pre>{':::gallery cols=2\n![](media:ID)\n![](media:ID)\n:::'}</pre>{t('help.galleryNote')}</dd>
        <dt>{t('help.tasks')}</dt><dd><code>- [ ] todo</code> · <code>- [x] done</code></dd>
        <dt>{t('help.code')}</dt><dd><pre>{'```ts\nconst answer = 42\n```'}</pre>{t('help.codeNote')}</dd>
        <dt>{t('help.basics')}</dt><dd>{t('help.basicsNote')}</dd>
      </dl>
      <div className="help-actions"><button type="button" className="primary-button" autoFocus onClick={() => setOpen(false)}>{t('help.close')}</button></div>
    </Dialog>}
  </>
}
