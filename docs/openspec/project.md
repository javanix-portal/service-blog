# Blog product context

Blog is a portal service for personal public and private Markdown posts. It is a Spring Boot modular monolith with a React client. The portal IdP is the identity provider; the Blog owns local accounts, posts, tags, likes and media metadata.

## Product constraints

- Post state (`draft` or `published`) and audience (`private` or `public`) are independent fields.
- A private post is visible only to its owner. A public post is available without login. There are no selected-reader circles and no per-post reader list.
- Author and post permalinks use UUIDs: `/{authorUuid}/{postUuid}`. No slug lookup is required.
- Markdown source is stored in PostgreSQL. Images are separately uploaded binary assets, owned by exactly one post.
- The client renders Markdown and provides the CodeMirror source editor. No server-side Markdown renderer is in v1.
- The Markdown source contract uses CodeMirror 6, markdown-it and Shiki; media is referenced by asset UUID and gallery layout uses `:::gallery cols=N`.
- Browser print provides Save as PDF. Do not add a PDF generation library.
- Comments and post archiving are out of v1.
- Disk storage is the initial media backend. S3-compatible storage, backup copies and restore automation are future work.

## Specification workflow

Current requirements live in `specs`. Changes to accepted behavior require a proposal, design when needed, tasks and requirement deltas under `changes/<id>` before implementation. This is the initial product baseline; implementation and deployment work remains tracked in `docs/TODO.md`.
