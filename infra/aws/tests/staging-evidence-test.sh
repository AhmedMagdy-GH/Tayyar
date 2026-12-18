#!/usr/bin/env bash
set -euo pipefail

script="$(cd "$(dirname "$0")/.." && pwd)/staging-evidence.sh"
scratch=$(mktemp -d)
cd "$scratch"
mkdir staging-deployment

export GITHUB_SHA=0123456789abcdef0123456789abcdef01234567
export GITHUB_RUN_ID=413
export GITHUB_RUN_ATTEMPT=2
export STAGING_RUN_ID="$GITHUB_RUN_ID"
export STAGING_RUN_ATTEMPT="$GITHUB_RUN_ATTEMPT"
frontend=sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa
backend=sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb

jq -n --arg commit "$GITHUB_SHA" --arg frontend "$frontend" --arg backend "$backend" \
  '{environment:"staging",commit:$commit,frontend_digest:$frontend,backend_digest:$backend}' \
  > staging-deployment/release-evidence.json

refused() {
  if bash "$script" "$@" >/dev/null 2>&1; then
    echo "Expected the $1 gate to reject this case." >&2
    exit 1
  fi
}

refused review
refused production staging-deployment/release-evidence.json "$frontend" "$backend"
review=$(jq -n --arg revision "$GITHUB_SHA" '
  {commit:$revision,run_id:"413",run_attempt:"2",record_id:"SEC/2026-17",
   staff_email_enrollment:"verified",administrator_recovery:"verified",independent_authenticators:"verified"}
')
export TAYYAR_PRIVILEGED_REVIEW
TAYYAR_PRIVILEGED_REVIEW=$(jq '.run_attempt="1"' <<< "$review")
refused review
TAYYAR_PRIVILEGED_REVIEW=$(jq '.administrator_recovery="pending"' <<< "$review")
refused attest
test ! -e release-evidence.json

TAYYAR_PRIVILEGED_REVIEW=$review
bash "$script" review
test ! -e release-evidence.json
bash "$script" attest
bash "$script" production release-evidence.json "$frontend" "$backend"
refused production release-evidence.json "$backend" "$frontend"
STAGING_RUN_ID=999 refused production release-evidence.json "$frontend" "$backend"
STAGING_RUN_ATTEMPT=3 refused production release-evidence.json "$frontend" "$backend"
echo 'PASS staging evidence binds review and smoke to the release digests and workflow attempt.'
