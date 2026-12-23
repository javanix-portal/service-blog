# Blog

Private and public Markdown blogs for the Javanix portal. The service is a Spring Boot modular monolith with a React client, following the portal platform contract.

## Project status

The production client uses CodeMirror 6 for Markdown source editing and renders previews and reader pages in the browser with markdown-it and Shiki. Gallery layout uses `:::gallery cols=N`; browser print is the PDF path. Markdown is stored in PostgreSQL. Post CRUD, public profiles, likes, image upload (libvips conversion to WebP with thumbnails, sanitized SVG), authorized image reads, the 10 MiB per-account quota, orphan removal with a retrying file cleanup, and per-post and account ZIP export are implemented; open work is in [TODO](docs/TODO.md).

## Documentation

- [Current requirements](docs/openspec/specs/)
- [OpenAPI contract](api/openapi.yaml)
- [C4 architecture diagrams](docs/architecture/C4.md)
- [Deployment contract](docs/infra-contract.md)
- [Open work](docs/TODO.md)
- [Contributor instructions](CLAUDE.md)
- [Portal standards](https://github.com/javanix-portal/infrastructure/blob/main/docs/README.md)

## Local development

### Deploy to the local portal

The chart uses the local portal's CNPG database, IdP, ingress and monitoring stack. `up.sh` creates Blog's local database,
namespace labels and Secrets, while the IdP local chart registers the confidential OIDC client. Then build and deploy from
the repository root:

```bash
infrastructure/scripts/local/up.sh
infrastructure/scripts/local/redeploy.sh blog
```

The local IdP signs in through GitHub. Put `GITHUB_CLIENT_ID` and `GITHUB_CLIENT_SECRET` in
`infrastructure/scripts/local/.env` to complete the login flow; without them the local services start with placeholder
credentials, but GitHub sign-in cannot finish.

The callback and logout URLs are registered for both the ingress host and host-side bootRun. See the
[platform add-application runbook](../infrastructure/docs/runbooks/add-an-application.md) for the corresponding production setup.

Image processing runs the libvips command line tools (`vips`, `vipsheader`, `vipsthumbnail`): the image installs `vips-tools`; for host-side runs and `./gradlew test` install them (`brew install vips`) or set `BLOG_VIPS_DIRECTORY`.

The Blog chart's local values use `http://blog.localhost:9000`, the local registry and a disposable 1Gi PVC fixture.
That size is only for local k3d and is not a production capacity choice. The chart always requires a persistent media
claim; the actual deployment target must choose its size and storage class. Uploads are verified by the backend tests
(real libvips, a temporary volume), not yet on a cluster volume.

For host-side backend development, run `infrastructure/scripts/local/db-forward.sh blog` in one terminal, then use
the printed datasource exports and run `cd service-blog/backend && ./gradlew bootRun --args='--spring.profiles.active=dev'`.
The profile defaults are in `backend/src/main/resources/application-dev.yaml`. To test OIDC login from the host, also
set `PORTAL_AUTH_IDP_ISSUER=http://localhost:9000`, `PORTAL_AUTH_IDP_CLIENT_ID=blog` and
`PORTAL_AUTH_IDP_CLIENT_SECRET` from the local `blog-oidc` Secret; the IdP registers `localhost:8080` as a callback.
