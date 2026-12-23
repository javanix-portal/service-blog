# Changelog

The version of a release is its git tag (`vX.Y.Z`), made when the pull request of the Release button (Actions > release) is merged; write the notes under `## [Unreleased]`.

## [Unreleased]

- Fix: a small animated image (GIF, animated WebP) is no longer enlarged to the 1024x728 box; vipsthumbnail ignored `--size down` for the stacked frames, so animations whose frames already fit are only re-encoded. Images uploaded before this fix stay enlarged; upload them again.
- **Breaking API:** posts have no `title` in requests. The service derives it on create and save from the first Markdown heading (any level, outside code fences, as plain text, up to 200 code points), or `No Title`. `POST /api/v1/posts` takes the same body as save (`markdown`, `state`, `audience`, `tags`), so a post can be created published and public.
- New `GET /api/v1/me/tags?q=&limit=`: distinct tags of the current user's posts, case-insensitive substring, alphabetical, 10 by default and at most 50.
- Account export with images: `GET /api/v1/me/export.zip` returns `account.json` plus every image under `media/<postId>/<assetId>`; the account panel downloads it. The JSON endpoint stays and carries no binaries.
- Media: `MediaVariant` enum instead of strings (unknown `variant` is a 400); ZIP exports moved to `MediaExporter`.
- Chart: 5Gi media volume on the default storage class, backup retention (7 daily, 4 weekly), Traefik IngressRoute with a buffering middleware for the 11 MiB limit, on image uploads only (the middleware breaks responses without a body). Animated PNG stays unsupported.

- Backend tests: module boundaries (Modulith), architecture rules, management port, security (anonymous, CSRF, closed asset paths), post visibility/isolation/validation, account export and deletion (Testcontainers PostgreSQL, shared OIDC testkit).
- **Fix:** `application.yaml` was not valid YAML (`img-src: 'self' data:`), so the application could not start. The custom CSP block is replaced by the one needed source, `'wasm-unsafe-eval'` for the code highlighter.
- **Fix:** NUL characters and tags whose lower-cased key is longer than the tag now give a validation problem instead of a server error.
- **Fix:** the owner's title filter treats `%`, `_` and `\` literally; a post change by another user is a problem+json 404; a request of an account deleted meanwhile is 401, not 500.
- Post assets are no longer public paths: anonymous `GET .../assets/*` is 401 until the media module authorizes reads.
- **Likes:** `PUT/DELETE /api/v1/posts/{author}/{post}/like` (idempotent, only published public posts, the count never reveals who); reads carry `liked` for the signed-in viewer; a Like button on the public page.
- **Media:** image upload (JPEG, PNG, GIF, WebP, AVIF, SVG) with libvips conversion to WebP within 1024x728 plus a thumbnail, sanitized SVG, strict decoding of damaged files, an account quota (see the quota entry below), reads after the post access check (`/assets/{id}`, `?variant=thumbnail`), removal of unreferenced assets on save (15 minute grace), and a retrying file cleanup worker. The image now contains `vips-tools`. Animated PNG is rejected.
- **Export:** `GET /api/v1/posts/{author}/{post}/export.zip` (owner only): `post.md` with relative media paths and the referenced images. The editor has "Add image" and "Export ZIP".
- **Reconciliation:** a daily check of the volume against the database (orphan files, rows without a file) with metrics and a log line; `media.reconcile.fix` deletes orphan files (docs/media-backup.md).
- Uploads are limited to 20 per user and minute (422 `limit_reached`). `PostsController` now implements the generated `PostsApi` (and the ZIP export the generated `MediaApi`); generated bean validation is off because it counted UTF-16 units where the spec counts code points. A post ZIP is written to a scratch file before the response, not built in memory.
- Media backup proof of concept (`media.backup.*`, off by default; docs/media-backup.md).

- **Quota:** the image quota per account was lowered from 100 MiB to 10 MiB (`blog.media.limits.image-account-bytes`). Existing assets are not removed: an account already above 10 MiB simply cannot upload until it deletes images.
- **Media processing:** the pixel limit (50 million) counts all frames of an animation; an animated image with an EXIF orientation above 1 is rejected (400), because libvips cannot rotate the stacked frames; an SVG may have at most 50 `<use>` elements and a `<use>` may not reference an element that contains `<use>`. A busy or failing libvips answers 503 with the problem codes `media_busy`, `timeout` or `media_unavailable`.
- **Media housekeeping:** scratch `.tmp` files older than 1 h are swept at startup and on every reconcile run. An export ZIP lists files that a row points at but the volume lacks in `MISSING.txt`.
- **API behaviour change:** `GET /api/v1/posts` and `GET /api/v1/authors/{authorId}` are projections without Markdown and take `limit` (1..500, default 200) and `offset`; a client that sends neither now gets at most 200 posts.
- `PostTitles` handles balanced parentheses in link and image URLs. The media module is covered by `ArchitectureTests`.
- Chart: `resources` defaults (requests cpu 100m and memory 320Mi, limit memory 640Mi); to be tuned after observation.

- **UI:** a portal shell with a left side navigation (post list, Settings) and one header (search button, New post). A post opens in view mode with icon actions (Edit, copy link, Export ZIP, Print, Delete); the editor has Save, Save as draft and Discard, a Public checkbox, a chip tag input with server-side suggestions, a Markdown help dialog, a default text for a new post and a warning when the title is missing. The preview is collapsible (`blog.preview` in localStorage); scrolling is synchronized by source line (`data-line`); a status bar shows the state. The Settings page has language, theme, About and account data; the login page shows a blurred sample. Public post and profile pages render inside the shell for a signed-in visitor and in a lean frame with a sign-in banner for an anonymous one (no language switch or Like there; the theme is one icon button). The Workspace is loaded lazily. Accessibility: contrast fixes, 44 px touch targets, text labels for Save and Save as draft on touch screens.
