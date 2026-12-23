import { IconAction, MoonIcon, SunIcon } from './IconAction'
import { setTheme, useTheme } from './theme'
import { useT } from './i18n'

/** One icon button that switches between the light and the dark theme; the icon shows the theme a click leads to. */
export function ThemeToggle() {
  const t = useT()
  const dark = useTheme() === 'dark'
  return <IconAction label={t('theme.toggle')} tip={t('theme.toggle')} onClick={() => setTheme(dark ? 'light' : 'dark')}>
    {dark ? <SunIcon /> : <MoonIcon />}
  </IconAction>
}
