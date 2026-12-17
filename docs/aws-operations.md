# Tayyar AWS operations

The Terraform under [infra/aws](../infra/aws) targets isolated staging and production deployments. Frankfurt remains a proposal pending cost and data-residency approval. The [cost estimate](aws-cost-estimate.md) is an on-demand scenario. The runtime boundary is described in [trusted ingress](trusted-ingress.md).

## Deployment runbook

1. Obtain approval for both account IDs, the primary and recovery regions, spending, domain ownership, certificate and protected GitHub environments. Bootstrap versioned encrypted S3 state buckets and approved SNS alert topics using separate environment identities. Restrict state reads and writes. Configure SNS policies for the approved CloudWatch and EventBridge publishers.
2. Copy the environment's example backend configuration and tfvars to ignored local files. Set the actual account, ACM certificate, private CIDR, RDS version and class, backup vault, and Secrets Manager ARNs. Provision a GitHub OIDC provider in each account and set its ARN. Configure protected GitHub environments for staging, staging-candidate, staging-verification and production. Require independent reviewers for verification and production, restrict deployments to reviewed branches, and disable self-approval. Populate the environment variables from the Terraform outputs. Never use a production account or state file for a staging plan.
3. Run Terraform formatting, provider lock verification and mocked tests. For a live plan, initialize the correct state backend in a fresh checkout and review the planned account, region, routing, database, data-retention and replacement actions. The first plan keeps enable_services false and creates foundational resources without application traffic. Obtain explicit approval before applying a live plan.
4. Bootstrap PostgreSQL through an authorized private workload using the RDS-managed bootstrap principal. Create the distinct migration and runtime roles using the environment secrets. Keep the migration role as schema owner. Grant runtime application and session DML and require TLS. After migrating, verify that the ordinary application role lacks Flyway history writes. Stage may receive synthetic fixtures. Use no production data in staging.
5. Run the protected AWS staging image candidate workflow. Use its immutable ECR digests to prepare the task definitions with Terraform. For initial setup, keep services disabled until the private one-off migration succeeds. Then enable services with the same definitions. For subsequent revisions the rollout workflow owns ECS service task-definition changes, while Terraform preserves previous task-definition revisions.
6. Review the schema compatibility of the previous and proposed application. V20 introduces notification and audit values that older readers cannot interpret after new writes. Drain incompatible readers before enabling those writes or use a separately rehearsed cutover. For V21–V22, check that existing promotion definitions contain their selected amounts. Resolve invalid legacy definitions after the approved data decision. Keep applied Flyway migration files unchanged.
7. Set the protected environment's TAYYAR_RELEASE_RESOURCES to the reviewed Terraform release_resources output. The phased workflow checks the environment and images, scans the release candidates, runs migrations, and updates the ECS services. After staging reaches a healthy state, the workflow pauses at the staging-verification environment for independent approval.
8. Rehearse staff email enrollment and administrator recovery on the deployed staging revision. Verify email delivery, permission changes and revocation, two independently usable authenticators, assisted approval and recovery, and the applicable offline procedure. Record observations and timestamps under a restricted operational record ID. Set TAYYAR_PRIVILEGED_REVIEW using the current commit, run ID and attempt, the record ID, and the verified checks below. A verification reviewer checks that record before approving the job.
9. Prepare short-lived synthetic owner, driver, and two administrator sessions in separate browser contexts. Complete fresh password and passkey verification in one administrator session, and stop the other immediately after the password. Use TAYYAR_SMOKE_SESSIONS for these four sessions. Approve staging verification while the proof is fresh. The smoke checks direct password-only denial, fresh Admin access, checkout replay, restaurant fulfillment, driver cash delivery, and customer notification. Retire all four sessions after verification.
10. Promote the exact verified images into the separate production repositories with an approved publishing identity. Review the production task definitions and migration compatibility, supply the staging run ID, and obtain production environment approval. Production requires the successful staging attempt, its review and smoke evidence, and matching source revision and image digests.
### Variables for protected GitHub environments

| Environment | Variables or secrets |
| --- | --- |
| staging-candidate | AWS_REGION, AWS_STAGING_ACCOUNT_ID, AWS_RELEASE_ROLE_ARN from the staging publishing role |
| staging | AWS_REGION, AWS_RELEASE_ROLE_ARN from the staging deploy role, TAYYAR_RELEASE_RESOURCES |
| staging-verification | TAYYAR_STAGING_ORIGIN, TAYYAR_SMOKE_FIXTURE, TAYYAR_PRIVILEGED_REVIEW, and protected TAYYAR_SMOKE_SESSIONS. This job needs no AWS credentials. |
| production | AWS_REGION, AWS_RELEASE_ROLE_ARN from the production deploy role, TAYYAR_RELEASE_RESOURCES |

The synthetic staging fixture identifies restaurantId, branchId, menuItemId, zoneId, ownerId, driverId and adminId. The staging sessions secret contains owner, driver, admin and adminPasswordOnly tokens for those exact accounts. Keep the fixture branch open and its test driver available. Do not seed known admin passwords into an exposed staging service.

TAYYAR_PRIVILEGED_REVIEW has the following shape. Enter verified values only after
recording the observations in the restricted operations record. Refresh the run
attempt and prepare fresh browser sessions if verification must be retried.

```json
{
  "commit": "<staged Git SHA>",
  "run_id": "<staging workflow run ID>",
  "run_attempt": "<staging workflow attempt>",
  "record_id": "<restricted verification record ID>",
  "staff_email_enrollment": "verified",
  "administrator_recovery": "verified",
  "independent_authenticators": "verified"
}
```
## Application rollback runbook

The migration profile sets a two-second PostgreSQL lock wait and a two-minute
statement timeout on Flyway connections. These are initial release budgets.
Rehearse each migration against projected tables with concurrent reads and writes.
Record statement and lock durations, errors, and Flyway versions before and after
the rehearsal. If a budget is exceeded, stop before the service rollout, inspect
blockers and committed versions, then retry only after reviewing the cause. A
migration batch can have previously committed versions even if a later version
fails. Change the two settings together through `spring.flyway.init-sqls` only
after the release review has approved and rehearsed the new budget. Keep applied
migrations immutable.

ECS deployment circuit breakers stop an unhealthy service update and return it to its prior verified task definition. Verify both services afterward because they update separately. The phased workflow captures prior service revisions before migration and checks that the expected revisions reached steady state. Keep approved prior task definitions and images available in ECR.

If manual rollback is needed, record the failed revision, migration outcome and current service state. Select the last healthy schema-compatible task definitions for both services. Update the ECS services to those revisions, wait for each service to stabilize, and check frontend availability, API readiness, auth, and the affected order/payment telemetry. The target is 15 minutes from decision to restored healthy application traffic. If the database has received values incompatible with the prior code, deploy a compatible reader or use the approved controlled cutover. Application failure does not trigger a database restore.

### Mixed-version compatibility rehearsal

Record the current and candidate backend/frontend revisions, image digests and
schema versions. ECS rolling replacement can overlap two task revisions. Before
approving `migration_compatibility_reviewed`, run against the candidate schema and
exercise both the active previous tasks and the candidate tasks, including server
reads, frontend clients and existing sessions. [ECS rolling deployments](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/deployment-type-ecs.html)

Use synthetic rows that include `DELIVERY_FAILED`, `VOIDED`, failed assignments,
`ORDER_DELIVERY_FAILED` and the V20 `ORDER_CANCELLED` notification and admin audit
values. Read them through customer and support order detail, assignment history,
notifications and admin audit. Include a new early cancellation and rejection,
staff and administrator session checks against current policy, and a previous
frontend loading after the new API has served traffic. The GitHub integration
baseline `fcf1177` cannot deserialize the V17/V18 values. The original audited
revision `691c399` predates the V20 cancellation notification value.

If either previous reader fails, block rolling overlap. Rehearse a compatible
reader-first deployment or an approved controlled cutover with incompatible tasks
drained before enabling the new writes. Rehearse rollback after the new writes
exist, using a reader proven against the persisted values and the current schema.
Record request results, permitted sessions, restore and rollback timing, and
evidence for the exact image pair in the release record.

## PostgreSQL backup and restore runbook

Staging has seven days of PITR and production has 35. Both have weekly AWS Backup jobs with 90-day retention. Production requires an approved encrypted secondary recovery vault and deletion protection. Before a high-risk migration, authorize and record a manual snapshot and its recovery procedure.

1. Record the incident reference, affected environment, selected target timestamp, last restorable timestamp, snapshot and vault IDs, and authorized restore owner.
2. Restore into isolated private database subnets with a separate security group and credentials. Never overwrite the active database or point production tasks at the restored instance during validation.
3. Verify version, extensions and Flyway checksums. Check orders, payments, assignments, checkout receipt uniqueness, promotions and restorations, notifications, account identity and grants, and representative referential and count invariants. Perform application smoke with isolated synthetic records. Verify the restored runtime role still cannot write Flyway history.
4. Measure actual transaction loss against a known watermark, plus elapsed incident and restore time. Compare recoverable scenarios to the 15-minute RPO and four-hour RTO. Obtain separate cutover approval if incident recovery requires using the restored instance. Record traffic fencing, write handling and reconciliation before any cutover.
5. Keep monthly PITR restore and quarterly disaster recovery evidence. Dispose of recovery resources only after authorized review of the retained evidence and data handling policy.

## Regional disaster recovery

Review the proposed secondary region with the residency and cost owners before enabling copies. Rehearse retrieval with separate authorized credentials, validate key access and restore permissions, and document DNS and certificate changes, image availability, and controlled activation. The regional RTO and RPO are separate objectives and stay unverified until measured.

## Monitoring and escalation

Watch frontend and API target health, API p95 and 5xx, login failures, throttling, checkout and delivery failures, admin denials, task CPU and memory, RDS CPU/storage/connections, migration and deployment failures, and backup events. A scheduled AWS control-plane check publishes the latest restorable age and alarms above 15 minutes or on missing evidence. Verify alarm delivery in staging, including the SNS resource policy and service metric filters. Retain CloudWatch logs with environment-specific access and redact credentials, invitation tokens, and private payloads before logging.

| Evidence | Current result |
| --- | --- |
| Terraform local checks | Format, provider schema validation and mocked plans for staging, production placement and production vault requirements. |
| Container build, image scan and GitHub release workflow | Configured for a protected GitHub workflow. Local Docker is unavailable. Workflow execution and image scans remain unverified. |
| Staging ingress, release, rollback and recovery | Pending approved AWS accounts, DNS, domains, protected environments, credentials and synthetic staging fixtures. No live AWS plan, deploy, rollback or restore ran during local remediation. |
