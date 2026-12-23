import { useEffect, useState, type ReactNode, type Ref } from 'react'

type Props = {
  label: string
  children: ReactNode
  primary?: boolean
  disabled?: boolean
  /** Looks and reads as unavailable but stays focusable, so the tooltip that explains why is reachable; clicks are ignored. */
  ariaDisabled?: boolean
  tip?: string
  pressed?: boolean
  expanded?: boolean
  /** A visible text next to the icon (for the actions touch users must be able to read). */
  text?: string
  ref?: Ref<HTMLButtonElement>
} & (
  | { href: string; download?: boolean; onClick?: never }
  | { onClick: () => void; href?: never; download?: never }
)

/**
 * An icon button or link: the accessible name is `aria-label`; the tooltip (`tip`, default the label) shows on hover and
 * keyboard focus and is dismissed with Escape (WCAG 1.4.13) via `data-tip-hidden`, which clears when the pointer or focus leaves.
 */
export function IconAction({ label, children, primary, disabled, ariaDisabled, tip, pressed, expanded, text, ref, href, download, onClick }: Props) {
  const [active, setActive] = useState(false)
  const [tipHidden, setTipHidden] = useState(false)
  useEffect(() => {
    if (!active) return
    const onKeyDown = (event: KeyboardEvent) => { if (event.key === 'Escape') setTipHidden(true) }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [active])
  const className = `icon-action${primary ? ' icon-action-primary' : ''}${text ? ' has-text' : ''}`
  const content = <>{children}{text && <span className="icon-action-text">{text}</span>}</>
  const common = {
    className,
    'aria-label': label,
    'data-tip': tip ?? label,
    'data-tip-hidden': tipHidden ? '' : undefined,
    onMouseEnter: () => setActive(true),
    onMouseLeave: () => { setActive(false); setTipHidden(false) },
    onFocus: () => setActive(true),
    onBlur: () => { setActive(false); setTipHidden(false) },
  }
  return href !== undefined
    ? <a {...common} href={href} download={download}>{content}</a>
    : <button {...common} ref={ref} type="button" aria-pressed={pressed} aria-expanded={expanded} aria-disabled={ariaDisabled || undefined}
      disabled={disabled} onClick={ariaDisabled ? undefined : onClick}>{content}</button>
}

const svg = { width: 18, height: 18, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', strokeWidth: 1.8, strokeLinecap: 'round', strokeLinejoin: 'round', 'aria-hidden': true, focusable: false } as const

export const EditIcon = () => <svg {...svg}><path d="M4 20h4L19 9l-4-4L4 16v4z" /><path d="M13.5 6.5l4 4" /></svg>
export const DownloadIcon = () => <svg {...svg}><path d="M12 4v11M7 11l5 5 5-5M5 20h14" /></svg>
export const PrintIcon = () => <svg {...svg}><path d="M7 9V4h10v5M7 17H5a1 1 0 0 1-1-1v-6a1 1 0 0 1 1-1h14a1 1 0 0 1 1 1v6a1 1 0 0 1-1 1h-2" /><path d="M7 14h10v6H7z" /></svg>
export const LinkIcon = () => <svg {...svg}><path d="M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1" /><path d="M14 10a4 4 0 0 0-5.7 0l-3 3A4 4 0 0 0 11 18.7l1-1" /></svg>
export const SunIcon = () => <svg {...svg}><circle cx="12" cy="12" r="4" /><path d="M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6l1.4 1.4M17 17l1.4 1.4M5.6 18.4L7 17M17 7l1.4-1.4" /></svg>
export const MoonIcon = () => <svg {...svg}><path d="M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z" /></svg>
export const PlusIcon = () => <svg {...svg}><path d="M12 5v14M5 12h14" /></svg>
export const ImageIcon = () => <svg {...svg}><rect x="3.5" y="4.5" width="17" height="15" rx="2" /><circle cx="9" cy="10" r="1.6" /><path d="M4 17l5-4.5 4 3.5 3-2.5 4 3.5" /></svg>
export const SaveIcon = () => <svg {...svg}><path d="M5 4h11l3 3v13H5z" /><path d="M8 4v5h7V4M8 20v-6h8v6" /></svg>
export const DraftIcon = () => <svg {...svg}><path d="M6 3.5h8l4 4V20.5H6z" strokeDasharray="3 2.4" /><path d="M9 13h6M9 16.5h4" /></svg>
export const CloseIcon = () => <svg {...svg}><path d="M6 6l12 12M18 6L6 18" /></svg>
export const SearchIcon = () => <svg {...svg}><circle cx="11" cy="11" r="6.5" /><path d="M16 16l4.5 4.5" /></svg>
export const TrashIcon = () => <svg {...svg}><path d="M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3" /></svg>
export const CopyIcon = () => <svg {...svg}><rect x="8.5" y="8.5" width="11" height="11" rx="2" /><path d="M15.5 8.5V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v7.5a2 2 0 0 0 2 2h2.5" /></svg>
export const HeartIcon = () => <svg {...svg}><path d="M12 20.5S4 15.4 4 9.4A4.4 4.4 0 0 1 12 7a4.4 4.4 0 0 1 8 2.4c0 6-8 11.1-8 11.1z" /></svg>
export const HeartFilledIcon = () => <svg {...svg} fill="currentColor"><path d="M12 20.5S4 15.4 4 9.4A4.4 4.4 0 0 1 12 7a4.4 4.4 0 0 1 8 2.4c0 6-8 11.1-8 11.1z" /></svg>
export const PreviewIcon = () => <svg {...svg}><rect x="3.5" y="4.5" width="17" height="15" rx="2" /><path d="M13 4.5v15" /><path d="M15.5 9h3M15.5 12h3" /></svg>
