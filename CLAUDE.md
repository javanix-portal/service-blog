# Contributor instructions

Read the [portal development standards](../infrastructure/docs/standards/development.md), [portal application contract](../infrastructure/docs/contracts/application-platform-v1.md), and local review rules in `docs/REVIEW_LESSONS.md` before implementing service behavior.

## Workflow

- Keep code, specs and API descriptions in English.
- Current requirements live in `docs/openspec/specs`; behavioral changes start as proposals under `docs/openspec/changes`.
- Update `api/openapi.yaml` before generated API interfaces and client types.
- Follow the portal identity library and account lifecycle SPIs. Do not copy security filter chains or invent a parallel account/export protocol.
- Every post and media asset is scoped to its owner. Media assets are additionally scoped to one post and cannot be shared across posts.
- The Markdown source is stored in PostgreSQL. Uploaded bytes are sent to the media API; Markdown stores media references, never Base64 image data.
- Keep filesystem access behind the media module. Authorize before opening an asset and remove post assets that are no longer referenced when the post is saved.
- The client renders Markdown. Do not add a server-side Markdown renderer or PDF generation library without an approved requirement change.

## Shared agent roles

Product roles are defined in the sibling `infrastructure/.claude/agents` directory. From this repository root, open Claude with `claude --add-dir ../infrastructure` so the shared architect, backend, frontend, review, UX and DevOps roles are discoverable. Keep project context in this file and the linked specs.

## Verification

Use the commands in the README and existing checks for the changed layer. Integration tests use isolated PostgreSQL Testcontainers and the shared OIDC testkit; never use the developer's portal database.
