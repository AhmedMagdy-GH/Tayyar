#!/usr/bin/env bash
set -euo pipefail

case "${1:-}" in
  production)
    jq -e --arg commit "$GITHUB_SHA" --arg frontend "$3" --arg backend "$4" \
      --arg run "${STAGING_RUN_ID:-}" --arg attempt "${STAGING_RUN_ATTEMPT:-}" \
      '.environment == "staging" and .commit == $commit and
       .frontend_digest == $frontend and .backend_digest == $backend and .workflow_smoke == "passed" and
       .privileged_identity == "verified" and ($run | test("^[0-9]+$")) and .identity_review.run_id == $run and
       ($attempt | test("^[1-9][0-9]*$")) and .identity_review.run_attempt == $attempt and
       (.identity_review.record_id | test("^[A-Za-z0-9][A-Za-z0-9._/-]{4,119}$"))' "$2" >/dev/null
    exit
    ;;
  review|attest) ;;
  *) echo "Use review, attest or production." >&2; exit 1 ;;
esac

deployment=staging-deployment/release-evidence.json
jq -e --arg revision "$GITHUB_SHA" '
  .environment == "staging" and .commit == $revision and
  (.frontend_digest | test("^sha256:[0-9a-f]{64}$")) and
  (.backend_digest | test("^sha256:[0-9a-f]{64}$"))
' "$deployment" >/dev/null

if ! jq -e --arg revision "$GITHUB_SHA" --arg run "$GITHUB_RUN_ID" --arg attempt "$GITHUB_RUN_ATTEMPT" '
  type == "object" and .commit == $revision and .run_id == $run and .run_attempt == $attempt and
  (.record_id | type == "string" and test("^[A-Za-z0-9][A-Za-z0-9._/-]{4,119}$")) and
  .staff_email_enrollment == "verified" and .administrator_recovery == "verified" and
  .independent_authenticators == "verified"
' <<< "${TAYYAR_PRIVILEGED_REVIEW:-null}" >/dev/null; then
  echo "Supply the approved staging identity review for this revision, run and attempt." >&2
  exit 1
fi

if [[ "$1" == attest ]]; then
  record=$(jq -er .record_id <<< "$TAYYAR_PRIVILEGED_REVIEW")
  jq --arg run "$GITHUB_RUN_ID" --arg attempt "$GITHUB_RUN_ATTEMPT" --arg record "$record"     '. + {workflow_smoke:"passed",privileged_identity:"verified",identity_review:{run_id:$run,run_attempt:$attempt,record_id:$record}}'     "$deployment" > release-evidence.json
fi
