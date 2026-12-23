import { useEffect } from 'react'

function setMeta(attribute: 'name' | 'property', key: string, content: string) {
  let element = document.head.querySelector<HTMLMetaElement>(`meta[${attribute}="${key}"]`)
  const created = !element
  if (!element) {
    element = document.createElement('meta')
    element.setAttribute(attribute, key)
    document.head.append(element)
  }
  const previous = element.content
  element.content = content
  return () => { if (created) element.remove(); else element.content = previous }
}

/** Sets the tab title and the description/Open Graph meta tags while the page is shown. */
export function useDocumentMeta(title: string | null, description: string | null) {
  useEffect(() => {
    if (!title) return
    const previousTitle = document.title
    document.title = title
    const restore = [setMeta('property', 'og:title', title)]
    if (description) {
      restore.push(setMeta('name', 'description', description), setMeta('property', 'og:description', description))
    }
    return () => {
      document.title = previousTitle
      restore.forEach((undo) => undo())
    }
  }, [title, description])
}
