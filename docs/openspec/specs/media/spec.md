# Post media

## Requirements

### Requirement: Binary uploads and ownership
Image upload SHALL send binary file data to the service, not embed Base64 bytes in Markdown. Every media asset SHALL belong to exactly one post and SHALL NOT be shared between posts. The service SHALL verify the authenticated owner and post before accepting or returning an asset.

#### Scenario: Upload to owned post
- WHEN the owner uploads an image to their post
- THEN the service stores an asset reference scoped to that post

#### Scenario: Upload to foreign post
- WHEN a user uploads to another user's post
- THEN the service returns not found and stores no file

### Requirement: Image validation and processing
The service SHALL accept the common image types selected for v1: JPEG, PNG, GIF, SVG, WebP and AVIF (animated PNG is not supported and is rejected). A static raster upload SHALL be no larger than 10 MiB. An animated upload SHALL be no larger than 1 MiB. The product of width, height and frame count SHALL NOT exceed 50 million pixels. An animated upload with an EXIF orientation above 1 SHALL be rejected with 400, because the rotation cannot be applied without losing the animation. Processed raster variants SHALL not exceed 1024×728 pixels, SHALL NOT enlarge an image (an animation whose frames already fit is only re-encoded) and SHALL include a thumbnail generated at upload time. Original raster uploads SHALL NOT be retained. Raster variants SHALL be WebP; SVG SHALL remain vector and be sanitized to remove active or non-image content. Raster processing SHALL use libvips. A sanitized SVG SHALL contain at most 50 `<use>` elements and a `<use>` SHALL NOT reference an element that contains `<use>`.

#### Scenario: Oversized upload
- WHEN an upload exceeds its limit or processed dimensions
- THEN the service rejects it before publishing an asset reference

#### Scenario: Animation with frames over the pixel limit
- WHEN width × height × frames of an upload exceeds 50 million
- THEN the service rejects it with 400 and publishes no asset

#### Scenario: Animation with EXIF rotation
- WHEN an animated upload has an EXIF orientation above 1
- THEN the service rejects it with 400 and publishes no asset

#### Scenario: SVG with nested instancing
- WHEN an SVG has more than 50 `<use>` elements or a `<use>` that references an element containing `<use>`
- THEN the service rejects it and publishes no asset

### Requirement: Processing availability
When image processing cannot run, the service SHALL answer the upload with 503 and one of the problem codes `media_busy` (no processing slot became free in time), `timeout` (a libvips process exceeded its time limit) or `media_unavailable` (libvips cannot be started or the request was interrupted). No asset SHALL be published.

#### Scenario: Processing times out
- WHEN a libvips process exceeds its time limit during an upload
- THEN the service responds 503 with the code `timeout` and stores no asset

### Requirement: Upload rate limit
The service SHALL accept at most 20 image uploads per user and minute and SHALL answer further uploads in that minute with 422 `limit_reached`. The limit is kept in memory per instance and therefore assumes one replica.

#### Scenario: Too many uploads
- WHEN a user sends a 21st upload within one minute
- THEN the service responds 422 with the code `limit_reached` and stores no asset

#### Scenario: Transparent image
- WHEN a valid PNG or sanitized SVG has a transparent background
- THEN the transparency is preserved in the served asset

### Requirement: Authorized media reads
The Java service SHALL authorize media access before opening a file. Publicly readable media SHALL be served only when referenced by a published public post. Owner-only media SHALL require the owning account session. The filesystem SHALL not be exposed directly by the web server.

#### Scenario: Read media for private post
- WHEN an anonymous or foreign user requests media attached to a private post
- THEN the service returns not found without reading or streaming the file

### Requirement: Per-account media quota
The total stored image bytes for one account SHALL not exceed 10 MiB. The service SHALL count processed stored variants, not original upload bytes.

Lowering the quota SHALL NOT remove existing assets: an account above the quota cannot upload until it deletes images.

#### Scenario: Media quota exceeded
- WHEN processing an upload would exceed the account's stored-media quota
- THEN the upload is rejected and no asset is published

### Requirement: Orphan cleanup on save
When a post is saved, the service SHALL compare the submitted media references with assets owned by that post and delete assets no longer referenced. Cleanup failures SHALL be recorded for retry and SHALL NOT make another post's assets eligible for deletion.

#### Scenario: Remove unused image
- WHEN a saved Markdown body no longer references one of its existing post assets
- THEN that asset is removed from the post's media set and its stored file is deleted or queued for retry

### Requirement: Disk-backed media storage
The initial implementation SHALL store processed assets on a private filesystem volume behind a configurable storage root. The Java service SHALL check access before opening or streaming a file; the filesystem SHALL never be directly exposed by the web server. A proof-of-concept backup CronJob exists (off by default, see `docs/media-backup.md`); a verified restore and S3-compatible storage are future work. Scratch `.tmp` files older than 1 hour SHALL be swept at startup and on every reconciliation run.

### Requirement: Account export with images
`GET /api/v1/me/export.zip` SHALL return a ZIP containing `account.json` (the portal account export) and the displayed file of every image of the account under `media/<postId>/<assetId>`. The JSON endpoint `/api/v1/me/export` SHALL carry no binaries. A file that a row points at but the volume lacks SHALL be left out and listed in `MISSING.txt` in the archive (the same applies to the per-post ZIP).

#### Scenario: Export account with images
- WHEN the owner requests `GET /api/v1/me/export.zip`
- THEN the archive contains `account.json` and `media/<postId>/<assetId>` for each of the owner's images
- AND a missing file is named in `MISSING.txt` instead of an empty entry

### Explicitly excluded media
The service SHALL NOT support arbitrary non-image attachments or selected-reader access. Upload and sharing are scoped to one image and one post.

### Implementation assumptions to verify
- The per-account quota was approved at 100 MB and later reduced tenfold to 10 MiB (existing assets are kept); it is interpreted as 10 MiB of processed stored raster variants and sanitized SVGs. Thumbnails count as stored image bytes (confirmed).
- Exact thumbnail and responsive rendition dimensions are implementation details pending a real content/layout measurement; do not expose fixed rendition dimensions as a client contract yet.

### Implementation decisions (v1 implementation)
- Raster processing runs the libvips command line tools as separate processes (two at a time, 30 s each, untrusted loaders blocked, a strict decode pass rejects truncated files and a pixel bound of 50 million is checked from the header). The file type comes from the bytes, never from the name or content type.
- The display variant fits 1024x728 and a thumbnail fits 320x240; both are WebP and a thumbnail is the first frame. Thumbnails count toward the account quota (display + thumbnail bytes), pending the confirmation above. An SVG has the display variant only, sanitized with an allow-list (no script, style, foreign content, event handlers, external references or DOCTYPE) and sized into the box.
- Animated PNG is rejected with a clear message, because libvips cannot keep its frames; animated GIF, WebP and AVIF sequences keep them (1 MiB limit).
- A saved post removes only assets that its Markdown does not reference **and** that are older than a grace period (15 minutes), so that a save with a slightly older body cannot delete an image uploaded for the next one. File deletion goes through the durable `media_cleanup` queue (a database trigger queues every deleted asset, also on post and account deletion) and a worker that retries with a growing delay.
- Reads: the owner reads every asset of the post, everyone else only an asset of a published public post; any other case is 404 before a file is opened. Responses are `Cache-Control: private, no-cache` with `nosniff` and a sandboxing CSP.
- Per-post ZIP export (owner only): `post.md` with each `media:<id>` rewritten to `media/<id>.<ext>`, plus the display file of every referenced asset; unreferenced assets are left out.
