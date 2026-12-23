# Blog deployment contract

This service follows [the portal application/platform contract](../../infrastructure/docs/contracts/application-platform-v1.md) unless a Blog-specific exception is listed below.

| Item | Blog value |
|---|---|
| Application name | `blog` |
| Database | PostgreSQL database and login role `blog`; Flyway schema `public` |
| Public application port | 8080 |
| Management port | 8081, private probes and Prometheus only |
| Identity | Portal IdP confidential OIDC client, authorization code + PKCE, shared identity library |
| Media | Private persistent volume mounted into the application; configurable root path; Java authorizes reads before opening files |
| Replicas | One; disk volume is not shared and deployment uses `Recreate`. The upload rate limit (20 per user and minute) and the media cleanup worker are in memory per instance and also assume one replica; move the worker to `SKIP LOCKED` before scaling |

The initial filesystem is a deployment dependency. The chart mounts a private `ReadWriteOnce` PVC at the configured
media root and keeps one replica with a `Recreate` rollout. The contract requires the application to fail readiness
when its configured media root cannot be initialized or accessed. Startup creates the directory, and the `mediaRoot`
health indicator verifies it is a readable, writable directory by creating and deleting a probe file; the management
readiness group includes that indicator. The application runs the libvips command line tools (`vips-tools` in the image, `BLOG_VIPS_DIRECTORY` to override the lookup) as child processes for image processing; their memory is outside the Java heap. A proof-of-concept backup CronJob (off by default, see [media backup](media-backup.md)) exists; restore, reconciliation after restore, S3-compatible
storage and multi-replica operation are deferred; see [TODO](TODO.md).

The chart requires `media.persistence.size`; the local fixture uses 1Gi solely for disposable k3d. Production capacity,
storage class, mount path and media retention operations remain deployment-specific and must be recorded in the target
environment and runbook after that target is selected. The chart defaults are resources requests cpu 100m and memory 320Mi and limit memory 640Mi (no CPU limit), taken from local k3d measurements; set production values after observation, including image processing.

## Public paths and body limits

Anonymous `GET` is allowed only for `/api/v1/info`, `/api/v1/authors/**`, `/api/v1/posts/*/*` (published public posts; every
other post is 404) and `/api/v1/posts/*/*/assets/*` (the media module opens a file only for the owner or for a published public post, else 404). There is no rate limit on these paths; like Pinmap's public paths this is
tracked in the platform TODO. The application accepts bodies up to 11 MiB (image upload), the platform default is 1 MiB. The ingress body limit is implemented: a Traefik `IngressRoute` with a buffering middleware (`maxRequestBodyBytes` 11 MiB; enabled with `ingress.bodyLimit.traefik=true`, off by default) covers `POST /api/v1/posts/{author}/{post}/assets` only, because the middleware breaks responses without a body.
