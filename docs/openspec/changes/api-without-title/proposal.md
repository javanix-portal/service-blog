# Change: api-without-title

## Why

The title was a separate field that the editor and the Markdown could disagree on. The first heading of the Markdown is the title a reader sees, so the service derives it. Creating a post as a blank draft and then saving it again was also two requests for what the editor offers as one action, and the lists loaded whole posts although they show only metadata.

## What changes

- **Breaking:** `title` is removed from the requests. On create and save the service derives it from the first ATX heading (levels 1-6, outside code fences, as plain text, up to 200 code points), else `No Title`. Balanced parentheses inside link and image URLs are handled.
- **Breaking:** `POST /api/v1/posts` takes the same body as save (`markdown`, `state`, `audience`, `tags`), so a post can be created published and public.
- New `GET /api/v1/me/tags?q=&limit=` for tag suggestions: the owner's distinct tags, case-insensitive substring, alphabetical, 10 by default and at most 50.
- **Breaking (behaviour):** `GET /api/v1/posts` and `GET /api/v1/authors/{authorId}` return projections without Markdown and take `limit` (1..500, default 200) and `offset`; a client that sends neither gets at most 200 posts.
- New `GET /api/v1/me/export.zip` (see the media spec): account export with images.

## Impact

Specs `posts`, `media` and `identity`. `api/openapi.yaml` and the generated interfaces and client types changed in the same step; no database migration for the title (the column stays and is filled by the service). Cursor pagination is not part of this change; see [TODO](../../../TODO.md).
