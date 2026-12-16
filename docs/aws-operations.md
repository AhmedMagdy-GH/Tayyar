# Tayyar AWS operations

The Terraform under [infra/aws](../infra/aws) targets isolated staging and production deployments. Frankfurt remains a proposal pending cost and data-residency approval. The [cost estimate](aws-cost-estimate.md) is an on-demand scenario. The runtime boundary is described in [trusted ingress](trusted-ingress.md).

## Deployment runbook

1. Obtain approval for both account IDs, the primary and recovery regions, spending, domain ownership, certificate and protected GitHub environments. Bootstrap versioned encrypted S3 state buckets and approved SNS alert topics using separate environment identities. Restrict state reads and writes. Configure SNS policies for the approved CloudWatch and EventBridge publishers.
2. Copy the environment's example backend configuration and tfvars to ignored local files. Set the actual account, ACM certificate, private CIDR, RDS version and class, backup vault, and Secrets Manager ARNs. Provision a GitHub OIDC provider in each account and set its ARN. Configure protected GitHub environments for staging, staging-candidate and production, with production reviewers, protected branches and self-approval disabled. Populate the environment variables from the Terraform outputs. Never use a production account or state file for a staging plan.
3. Run Terraform formatting, provider lock verification and mocked tests. For a live plan, initialize the correct state backend in a fresh checkout and review the planned account, region, routing, database, data-retention and replacement actions. The first plan keeps enable_services false and creates foundational resources without application traffic. Obtain explicit approval before applying a live plan.
4. Bootstrap PostgreSQL through an authorized private workload using the RDS-managed bootstrap principal. Create the distinct migration and runtime roles using the environment secrets. Keep the migration role as schema owner. Grant runtime application and session DML and require TLS. After migrating, verify that the ordinary application role lacks Flyway history writes. Stage may receive synthetic fixtures. Use no production data in staging.
5. Run the protected AWS staging image candidate workflow. Use its immutable ECR digests to prepare the task definitions with Terraform. For initial setup, keep services disabled until the private one-off migration succeeds. Then enable services with the same definitions. For subsequent revisions the rollout workflow owns ECS service task-definition changes, while Terraform preserves previous task-definition revisions.
6. Review the schema compatibility of the previous and proposed application. V20 introduces notification and audit values that older readers cannot interpret after new writes. Drain incompatible readers before enabling those writes or use a separately rehearsed cutover. For V21–V22, check that existing promotion definitions contain their selected amounts. Resolve invalid legacy definitions after the approved data decision. Keep applied Flyway migration files unchanged.
7. Set the protected environment's TAYYAR_RELEASE_RESOURCES to the reviewed Terraform release_resources output. The phased workflow checks that the staged digest and source commit match, scans the actual images, runs the migration task, and only then updates ECS services. The staging business smoke requires isolated fixture IDs in TAYYAR_SMOKE_FIXTURE and short-lived synthetic owner, driver and MFA-authenticated admin sessions in TAYYAR_SMOKE_SESSIONS. Issue them for the approved staging host and retire them after the run. The smoke creates an independent customer and verifies checkout replay, restaurant preparation, admin assignment, driver cash delivery and customer notification.
8. After a successful staging run, promote the exact images into the separate production repositories with an approved publishing identity, preserving and verifying their content digests. Review the production Terraform task definition output and approve the production environment job. Supply the staging run ID. The pipeline checks the staging evidence against the production image digests and requires a compatible migration review. It requires staging evidence that privileged identity has been verified. The current staging smoke does not produce that evidence while staff invitations and administrator MFA remain unfinished.

### Variables for protected GitHub environments

| Environment | Variables or secrets |
| --- | --- |
| staging-candidate | AWS_REGION, AWS_STAGING_ACCOUNT_ID, AWS_RELEASE_ROLE_ARN from the staging publishing role |
| staging | AWS_REGION, AWS_RELEASE_ROLE_ARN from the staging deploy role, TAYYAR_RELEASE_RESOURCES, TAYYAR_STAGING_ORIGIN, TAYYAR_SMOKE_FIXTURE, and protected TAYYAR_SMOKE_SESSIONS |
| production | AWS_REGION, AWS_RELEASE_ROLE_ARN from the production deploy role, TAYYAR_RELEASE_RESOURCES |

The synthetic staging fixture identifies restaurantId, branchId, menuItemId, zoneId, ownerId, driverId and adminId. The staging sessions secret contains owner, driver and admin tokens for those exact accounts. Keep the fixture branch open and its test driver available. Do not seed known admin passwords into an exposed staging service.

## Application rollback runbook

ECS deployment circuit breakers stop an unhealthy service update and return it to its prior verified task definition. Verify both services afterward because they update separately. The phased workflow captures prior service revisions before migration and checks that the expected revisions reached steady state. Keep approved prior task definitions and images available in ECR.

If manual rollback is needed, record the failed revision, migration outcome and current service state. Select the last healthy schema-compatible task definitions for both services. Update the ECS services to those revisions, wait for each service to stabilize, and check frontend availability, API readiness, auth, and the affected order/payment telemetry. The target is 15 minutes from decision to restored healthy application traffic. If the database has received values incompatible with the prior code, deploy a compatible reader or use the approved controlled cutover. Application failure does not trigger a database restore.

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
