import { CSRF_COOKIE, CSRF_HEADER, createCsrfMiddleware, readCookie } from '@javanix-portal/widgets'
import createClient from 'openapi-fetch'
import type { paths } from './schema'

/** Called when any API call answers 401; the identity gate turns it into the signed-out state. */
let unauthorizedHandler: () => void = () => {}
export function onUnauthorized(handler: () => void): () => void {
  unauthorizedHandler = handler
  return () => { if (unauthorizedHandler === handler) unauthorizedHandler = () => {} }
}
/** For calls that bypass the generated client (the upload) so a 401 ends the session the same way. */
export function reportUnauthorized(): void {
  unauthorizedHandler()
}

export const api = createClient<paths>()
api.use(createCsrfMiddleware({ onUnauthorized: () => unauthorizedHandler() }))

/** OpenAPI requires the portal CSRF header for state-changing operations. */
export function csrfParams() {
  return { header: { [CSRF_HEADER]: readCookie(CSRF_COOKIE, document.cookie) ?? '' } }
}
