# Media backup (proof of concept)

Status: **proof of concept, off by default, never run against a real repository.** The CNPG backup of the platform covers
only PostgreSQL. Blog's processed images live on the `blog-media` PVC, which nothing else backs up, so without this a lost
volume (or a database restore) leaves rows in `media_assets` without files. Image upload is implemented, so the volume holds real
images; the backup and a restore drill still need to be proven.

## What the chart does

`media.backup.enabled=true` renders a CronJob `<release>-media-backup` ([template](../deploy/chart/templates/media-backup.yaml)):

- runs `restic backup` of `media.root` into the S3-compatible repository named by the Secret `media.backup.existingSecret`
  (keys `RESTIC_REPOSITORY`, `RESTIC_PASSWORD`, `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`; the platform's planned OVH Object Storage
  bucket is the intended target, with its own prefix and credentials, not the CNPG ones);
- after each backup `restic forget --keep-daily 7 --keep-weekly 4 --prune` thins the snapshots (`media.backup.keepDaily`, `keepWeekly`);
- mounts the volume **read-only**, with a pod affinity to the app pod because the PVC is `ReadWriteOnce` (single-node k3s);
- its pods carry labels that the app's Service and NetworkPolicy do not select; it needs egress to the bucket, which the
  chart does not restrict today;
- `concurrencyPolicy: Forbid`, a deadline, three kept Job histories.

The Secret is provisioned like the other app Secrets (Sealed Secrets in production). Repository integrity checks (`restic check`)
are **not** part of the PoC.

## Decisions (minimum cost)

- **Volume**: 5Gi on the cluster's default storage class (local-path on k3s: no extra cost). Processed WebP images are small and the
  quota is 10 MiB of stored images per account; grow the volume at 70% use.
- **Bucket**: one dedicated bucket on the platform's OVH Object Storage (standard class, no egress charge to the backup job in the same
  region), own S3 user limited to that bucket. The data is a few GB at most, so the cost is cents per month. If the platform bucket
  is not ready first, any S3-compatible free tier works the same way (restic only needs the endpoint and keys).
- **Retention**: 7 daily and 4 weekly snapshots; schedule 03:17 daily.

## Consistency with the database (the part that needs a decision)

Files are written once and deleted by the cleanup queue (`media_cleanup`). When restoring, compare the database restore point
(Td) with the snapshot time (Tf):

| Restore | Result | Handling |
|---|---|---|
| DB at Td <= Tf | files exist for every row; some files are orphans | safe; remove files that no `media_assets.file_key` references |
| DB at Td > Tf | rows whose file is missing (assets uploaded after the snapshot) | **data loss**; avoid it, or mark/purge those rows and tell the owners |

Rule for the runbook once this is real: **restore the database to a point no later than the chosen media snapshot**, then reconcile.

## Reconciliation (implemented)

`MediaReconciler` compares the volume with the database once a day (10 minutes after start, then every `blog.media.reconcile-interval`) with constant memory:

- **orphan file**: a file no `media_assets` row and no `media_cleanup` row refers to (a thumbnail belongs to its display file) and that is
  older than `reconcile-min-age` (1 h; an upload places files before it commits). Counted and logged; deleted only when
  `media.reconcile.fix: true` (`blog.media.reconcile-fix`). Scratch files under `.tmp` are ignored by the orphan check; those older than 1 h are swept (deleted) at startup and on each reconcile run, so an upload interrupted by a crash leaves no permanent residue.
- **missing file**: a row whose display or thumbnail file is not on the volume. Only reported (up to 50 asset ids in the log line), never
  deleted: the row is user data and the file may return with a later volume restore.
- metrics `blog_media_reconcile_orphan_files` and `blog_media_reconcile_missing_files` (an alert on `> 0` is the platform's to define).

After a restore: restore the database to a point not later than the snapshot, restore the volume, deploy once with `media.reconcile.fix=true`,
read the log line, then set it back to `false`. Rows reported as missing need a decision by the owner (re-upload) and are not repaired.

## Try it locally (not done)

1. A local MinIO or any S3 bucket and a Secret `blog-media-backup` in namespace `blog`.
2. `helm upgrade ... --set media.backup.enabled=true --set media.backup.existingSecret=blog-media-backup`, initialise the
   repository once (`restic init`), then `kubectl -n blog create job --from=cronjob/blog-media-backup manual-1`.
3. Restore into an empty directory with `restic restore latest` and compare with the volume.

Verified so far: `helm lint`, `helm template` and `deploy/ci/chart-checks.sh` only (static rendering). Not verified: scheduling
next to the app pod, reading files as uid 10001, the image, the bucket, restore.

## Open decisions

- Creating the bucket and its credentials (platform [TODO](https://github.com/javanix-portal/infrastructure/blob/main/TODO.md)) and who exercises a restore.
- Whether to pin the restic image by digest, and whether the platform wants one shared backup chart instead of one per app.
- A backup is not a user export. The account export ZIP (`/api/v1/me/export.zip`) carries the images; a file that the volume lacks (for example after a restore to an older snapshot) is left out and listed in `MISSING.txt` in that archive.
