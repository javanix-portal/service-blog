# Posts

## Requirements

### Requirement: Post identity and ownership
The service SHALL identify a post by its UUID within its owner's UUID. A post UUID SHALL remain stable for the life of the post. Every read and mutation of a private post SHALL be scoped to the authenticated owner.

#### Scenario: Stable post URL
- WHEN a post is linked by `/{authorUuid}/{postUuid}`
- THEN the URL identifies the same post without requiring a mutable title slug

#### Scenario: Private post accessed by another account
- WHEN a user requests another owner's private post
- THEN the service returns not found and reveals no post content or metadata

### Requirement: Post state and audience
The service SHALL store post state (`draft` or `published`) independently from audience (`private` or `public`). A post SHALL be publicly visible only when its state is `published` and its audience is `public`. A private post SHALL be visible only to its owner, regardless of state.

#### Scenario: Publish public post
- WHEN the owner saves a post as published and public
- THEN an anonymous visitor can read it at its stable URL

#### Scenario: Published private post
- WHEN the owner publishes a private post
- THEN only the owner can read it

#### Scenario: Draft post
- WHEN a post is a draft
- THEN it is not publicly listed or readable, even when its audience is public

### Requirement: Derived title
The service SHALL NOT accept a title from the client. On every create and save it SHALL derive the title from the first ATX heading (levels 1-6) of the Markdown source, ignoring headings inside fenced code blocks, as plain text (trailing `#` characters, inline Markdown markers and link targets removed) capped at 200 code points. A post without a heading, or with a blank one, SHALL have the title `No Title`.

#### Scenario: Title from the first heading
- WHEN the source is `intro` followed by `## **Fancy** [title](http://x)` and `# Later`
- THEN the title is `Fancy title`

#### Scenario: No heading
- WHEN the source has no heading outside code fences
- THEN the title is `No Title`

### Requirement: Markdown source and limits
The service SHALL store the Markdown source as UTF-8 text in PostgreSQL, with a maximum of 100,000 UTF-8 bytes per post. The per-account post limit SHALL be 1,000 posts, including drafts. The service SHALL NOT index or search full post text in v1.

### Requirement: Browser Markdown editor and rendering
The browser client SHALL use CodeMirror 6 to edit Markdown source and markdown-it with Shiki for preview and reader rendering. Markdown rendering SHALL happen in the browser; the server SHALL store and return Markdown source and SHALL NOT render it to HTML in v1. The supported gallery syntax SHALL be `:::gallery cols=N` with `N` from 1 through 4. Media references SHALL use the uploaded asset UUID, not embedded Base64 data.

#### Scenario: Reader rendering
- WHEN a reader opens a post
- THEN the client renders its Markdown with the same supported Markdown and gallery contract used by preview
- AND code fences are syntax-highlighted in the browser

#### Scenario: Save at the text limit
- WHEN the source exceeds 100,000 UTF-8 bytes
- THEN the save is rejected without changing the saved post

#### Scenario: Account post quota
- WHEN an account already owns 1,000 posts, including drafts
- THEN creating another post is rejected until one is deleted

### Requirement: Personal tags
Tags SHALL be private to their owner and SHALL NOT be exposed in public post responses. A post MAY have up to 10 tags; each tag SHALL contain 1–20 Unicode code points. Tag identity and filtering SHALL be case-insensitive while the submitted/display form SHALL be retained.

#### Scenario: Case-insensitive tag identity
- WHEN a user adds `Java` and `java` to one post
- THEN the service treats them as the same tag
- AND preserves the selected spelling for display

#### Scenario: Filter owner's posts
- WHEN the owner filters their posts by title or tag
- THEN matching is case-insensitive and searches titles and personal tags only

### Requirement: Post listing pages
The list of the owner's posts and the public profile's post list SHALL be projections without the Markdown source and SHALL take `limit` (1 to 500, default 200) and `offset` (default 0). A client that sends neither SHALL receive at most the first 200 posts.

#### Scenario: Paged listing
- WHEN the owner has 250 posts and requests the list without parameters
- THEN 200 posts are returned
- AND `offset=200` returns the remaining 50

### Requirement: Tag suggestions
The service SHALL let an authenticated user list distinct personal tags of their own posts only, matching a case-insensitive substring (empty matches all), in alphabetical order, with a limit of 10 by default and at most 50.

#### Scenario: Suggestions are scoped to the owner
- WHEN a user asks for tag suggestions
- THEN only tags of that user's posts are returned

### Requirement: Post export
The service SHALL let an owner export one post as a ZIP containing its Markdown and referenced image files. The client SHALL offer browser print for PDF output, relying on the browser and operating system print dialog rather than a server renderer or PDF library such as PDFMake.

#### Scenario: ZIP post export
- WHEN the owner exports a post as ZIP
- THEN the archive contains the Markdown source and referenced media with working relative references

### Requirement: Likes
An authenticated user MAY like a public published post once. The service SHALL not expose the identity of users who liked a post. Account erasure SHALL remove the erased user's likes and update affected counts.

#### Scenario: Like is idempotent
- WHEN a user likes an already-liked post
- THEN the post's like count does not increase again

#### Scenario: Account erasure removes likes
- WHEN a user account is erased
- THEN their likes are removed and counts are recalculated or decremented consistently

### Requirement: No comments or archive
The v1 service SHALL NOT provide comments or post archiving. Owners delete posts explicitly; posts have only draft/published state and private/public audience.

### Implementation assumptions to verify
- Creating a post takes the same body as saving one (Markdown, state, audience, tags), so state and audience can be set on the first save; the client defaults to a private draft.
- The 200 code point cap on the derived title is an implementation choice, not a product decision, and must not be enforced as a UI contract until confirmed.
