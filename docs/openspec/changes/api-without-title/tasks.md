# Tasks

Status: implemented; the specs under `docs/openspec/specs` already describe the result. Archive this change after the owner's review.

- [x] Spec (this change)
- [x] `api/openapi.yaml`: no `title` in requests, create takes `SavePostRequest`, `/me/tags`, `limit`/`offset` on the lists, `/me/export.zip`
- [x] Title derivation (`PostTitles`, balanced parentheses in URLs) on create and save
- [x] Tag suggestions endpoint
- [x] Projections without Markdown for the list endpoints, paging
- [x] Account export ZIP with images
- [x] Frontend on the new API (derived title, chip tag input with suggestions, create with state and audience)
- [x] Tests
- [ ] Archive the change into `docs/openspec/specs/` after the owner's review
