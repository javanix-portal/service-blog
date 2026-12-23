#!/bin/sh
# Blog-specific chart checks: the values schema must hold the app's contract. Generic checks (lint, kubeconform,
# forbidden kinds) are the portal's reusable workflow, or ../internal-ci/scripts/ci/chart-static.sh locally.
# Usage: deploy/ci/chart-checks.sh [chart dir] [values file]
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)
chart=${1:-$root/deploy/chart}
values=${2:-$chart/ci/values-ci.yaml}

# the schema must reject a second replica and a missing required value
if helm template blog "$chart" -f "$values" --set replicaCount=2 >/dev/null 2>&1; then
  echo "values schema accepted replicaCount=2" >&2
  exit 1
fi
echo "rejected as expected: replicaCount=2"
if helm template blog "$chart" -f "$values" --set media.persistence.size= >/dev/null 2>&1; then
  echo "values schema accepted an empty media.persistence.size" >&2
  exit 1
fi
echo "rejected as expected: empty media.persistence.size"
if helm template blog "$chart" -f "$values" --set auth.idp.issuer=https://idp.example.com/ >/dev/null 2>&1; then
  echo "values schema accepted an issuer with a trailing slash" >&2
  exit 1
fi
echo "rejected as expected: issuer with a trailing slash"
if helm template blog "$chart" -f "$values" --set auth.idp.internalUrl=http://idp.example.com/ >/dev/null 2>&1; then
  echo "values schema accepted an internalUrl with a trailing slash" >&2
  exit 1
fi
echo "rejected as expected: internalUrl with a trailing slash"

# the keys of the shared libraries (com.javanix.portal:identity): the IdP settings are portal.auth.idp.*, the client secret
# is a mounted file of that name, and nothing of it is an env var or in the ConfigMap
rendered=$(helm template blog "$chart" -f "$values")
printf '%s\n' "$rendered" | grep -q 'path: portal.auth.idp.client-secret' || { echo "the client secret is not mounted as the file portal.auth.idp.client-secret" >&2; exit 1; }
printf '%s\n' "$rendered" | grep -qiE 'rwx|datasourceContact' && { echo "an inherited RWX setting is still rendered" >&2; exit 1; }
printf '%s\n' "$rendered" | grep -qiE 'client-secret:|CLIENT_SECRET' && { echo "the client secret appears as a value or an env var" >&2; exit 1; }
echo "ok: shared-library keys rendered, secret only as a file"

# the media backup CronJob (proof of concept) is off by default, needs its Secret when on, and mounts the volume read-only
if printf '%s\n' "$rendered" | grep -q 'kind: CronJob'; then echo "a CronJob is rendered by default" >&2; exit 1; fi
if helm template blog "$chart" -f "$values" --set media.backup.enabled=true >/dev/null 2>&1; then
  echo "media.backup.enabled=true was accepted without media.backup.existingSecret" >&2
  exit 1
fi
backup=$(helm template blog "$chart" -f "$values" --set media.backup.enabled=true --set media.backup.existingSecret=blog-media-backup)
printf '%s\n' "$backup" | grep -q 'kind: CronJob' || { echo "media.backup.enabled=true renders no CronJob" >&2; exit 1; }
printf '%s\n' "$backup" | grep -q 'readOnly: true' || { echo "the backup does not mount the media volume read-only" >&2; exit 1; }
echo "ok: media backup is opt-in, needs its Secret and reads the volume read-only"
