#!/usr/bin/env bash
set -euo pipefail

if [[ "$DEPLOY_TARGET" != staging && "$DEPLOY_TARGET" != production ]]; then
  echo "Select staging or production." >&2
  exit 1
fi

cluster=$(jq -er '.cluster_arn' <<< "$AWS_RELEASE_RESOURCES")
account=$(aws sts get-caller-identity --query Account --output text)
if [[ "$cluster" != "arn:aws:ecs:$AWS_REGION:$account:cluster/tayyar-$DEPLOY_TARGET" ]]; then
  echo "The selected AWS account, cluster, region, and environment disagree." >&2
  exit 1
fi

frontend=$(jq -er '.task_definitions.frontend' <<< "$AWS_RELEASE_RESOURCES")
backend=$(jq -er '.task_definitions.backend' <<< "$AWS_RELEASE_RESOURCES")
migration=$(jq -er '.task_definitions.migration' <<< "$AWS_RELEASE_RESOURCES")
frontend_service=$(jq -er '.desired_service_names.frontend' <<< "$AWS_RELEASE_RESOURCES")
backend_service=$(jq -er '.desired_service_names.backend' <<< "$AWS_RELEASE_RESOURCES")

image() {
  aws ecs describe-task-definition --task-definition "$1" --query 'taskDefinition.containerDefinitions[0].image' --output text
}

frontend_image=$(image "$frontend")
backend_image=$(image "$backend")
migration_image=$(image "$migration")
if [[ ! "$frontend_image" =~ @sha256:[0-9a-f]{64}$ ||
      ! "$backend_image" =~ @sha256:[0-9a-f]{64}$ ||
      "$migration_image" != "$backend_image" ]]; then
  echo "Use digest-pinned images and the same backend image for migrations." >&2
  exit 1
fi

registry="$account.dkr.ecr.$AWS_REGION.amazonaws.com"
if [[ "$frontend_image" != "$registry/tayyar-$DEPLOY_TARGET/frontend@"* ||
      "$backend_image" != "$registry/tayyar-$DEPLOY_TARGET/backend@"* ]]; then
  echo "Release images must come from the target environment's registries." >&2
  exit 1
fi

frontend_digest=${frontend_image##*@}
backend_digest=${backend_image##*@}
if [[ "$DEPLOY_TARGET" == production ]]; then
  jq -e --arg commit "$GITHUB_SHA" --arg frontend "$frontend_digest" --arg backend "$backend_digest" \
    '.environment == "staging" and .commit == $commit and
     .frontend_digest == $frontend and .backend_digest == $backend and .workflow_smoke == "passed" and .privileged_identity == "verified"' \
    "$STAGING_EVIDENCE" >/dev/null
fi

if [[ "${1:-}" == prepare ]]; then
  printf 'registry=%s\nfrontend_image=%s\nbackend_image=%s\n' "$registry" "$frontend_image" "$backend_image" >> "$GITHUB_OUTPUT"
  exit 0
fi

aws ecs describe-services --cluster "$cluster" --services "$frontend_service" "$backend_service" > previous-services.json
jq -e '.failures | length == 0' previous-services.json >/dev/null
jq -e '.services | length == 2' previous-services.json >/dev/null

network=$(jq -c '{
  awsvpcConfiguration: {
    subnets: .private_subnets, securityGroups: [.migration_security_group], assignPublicIp: "DISABLED"
  }
}' <<< "$AWS_RELEASE_RESOURCES")

task=$(aws ecs run-task --cluster "$cluster" --task-definition "$migration" \
  --launch-type FARGATE --network-configuration "$network" \
  --query 'tasks[0].taskArn' --output text)
if [[ "$task" != arn:aws:ecs:*:task/* ]]; then
  echo "No migration task was started." >&2
  exit 1
fi
aws ecs wait tasks-stopped --cluster "$cluster" --tasks "$task"
aws ecs describe-tasks --cluster "$cluster" --tasks "$task" |
  jq -e '[.tasks[0].containers[] | select(.name=="migration")] | length == 1 and .[0].exitCode == 0' >/dev/null

aws ecs update-service --cluster "$cluster" --service "$backend_service" --task-definition "$backend" >/dev/null
aws ecs wait services-stable --cluster "$cluster" --services "$backend_service"
test "$(aws ecs describe-services --cluster "$cluster" --services "$backend_service" --query 'services[0].taskDefinition' --output text)" = "$backend"

aws ecs update-service --cluster "$cluster" --service "$frontend_service" --task-definition "$frontend" >/dev/null
aws ecs wait services-stable --cluster "$cluster" --services "$frontend_service"
test "$(aws ecs describe-services --cluster "$cluster" --services "$frontend_service" --query 'services[0].taskDefinition' --output text)" = "$frontend"

jq -n --arg commit "$GITHUB_SHA" --arg target "$DEPLOY_TARGET" \
  --arg frontend "$frontend_digest" --arg backend "$backend_digest" \
  '{environment:$target,commit:$commit,frontend_digest:$frontend,backend_digest:$backend}' > release-evidence.json
