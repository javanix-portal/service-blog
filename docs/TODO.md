# Open work

## Product and features

- [ ] Evaluate browser print / Save as PDF in Safari on macOS and iOS, Chromium and Firefox before declaring the export path supported.
- [ ] Add SEO metadata and social previews.
- [ ] Revisit comments after v1.
- [ ] Author display name needs an identity API: the public profile shows the short author id because the API exposes no display name.
- [ ] Finalize the media variant manifest and delivery details (variant URL shape, rendition sizes, cache/content headers); these are implementation contracts, not settled product decisions.
- [ ] Consider cursor pagination if more than 200 posts per user is common (lists use `limit`/`offset` today).
- [ ] Native-speaker review of the ru and uk strings.
- [ ] GIFs uploaded before the enlargement fix stay enlarged; the owner has to upload them again.

## Verification

- [ ] Manual authenticated browser pass of the UI (the CSP with Shiki is verified on an anonymous public post only): editor flows, drag/drop and paste upload, progress, focus, screen readers, scroll sync feel, sidebar tooltips, drawer, ru/uk layout, dark theme; then log in through the portal (GitHub) to exercise upload, ZIP export, likes and Shiki under the CSP end to end. Only unit tests and the build ran for the frontend; the image, the vips tools in the pod, the 11 MiB ingress limit (12 MB body: 413, 3 MB: reaches the app) and anonymous endpoints were checked on the k3d cluster.
- [ ] CI: the backend job needs the libvips tools (`libvips-tools`, and `libheif` for AVIF) for `MediaTests`; they fail loudly without `vips`.

## Operations and scaling

- [ ] Media backup: a proof-of-concept CronJob exists ([docs/media-backup.md](media-backup.md), off by default, static checks only). Create the OVH bucket and credentials and run a real restore drill; reconciliation exists (files without rows, rows without files).
- [ ] Set production resource requests/limits after observation. The chart defaults (cpu 100m, memory 320Mi request, 640Mi limit) come from local k3d measurements: the idle pod uses ~300 MiB (cgroup peak 373 MiB) and a 49-megapixel PNG did not raise the peak; re-measure two parallel conversions.
- [ ] The upload rate limit (20 per user and minute) and the cleanup worker are per instance and in memory, so they need one replica; use `SKIP LOCKED` before scaling out.
- [ ] Evaluate S3-compatible media storage and multi-replica operation after the disk-backed version is deployed.
- [ ] Rate-limit public reads (`/api/v1/authors/**`, `/api/v1/posts/*/*`) and the whole API at the platform ingress; the app limits only uploads. The platform TODO tracks it.

## Architecture

- [ ] The account export still builds the `AccountExport` object in memory (contributors span identity and posts); streaming needs a protocol in the shared library.
