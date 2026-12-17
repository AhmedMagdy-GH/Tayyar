mock_provider "aws" {
  mock_data "aws_iam_policy_document" {
    defaults = {
      json = "{\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\",\"Principal\":{\"Service\":\"ecs-tasks.amazonaws.com\"},\"Action\":[\"sts:AssumeRole\"]}]}"
    }
  }

  mock_resource "aws_vpc" {
    defaults = {
      ipv6_cidr_block = "2600:1f18:1234:1200::/56"
    }
  }
}

variables {
  environment                     = "staging"
  account_id                      = "111122223333"
  region                          = "eu-central-1"
  availability_zones              = ["eu-central-1a", "eu-central-1b"]
  network_cidr                    = "10.90.0.0/16"
  certificate_arn                 = "arn:aws:acm:eu-central-1:111122223333:certificate/00000000-0000-0000-0000-000000000001"
  runtime_secret_arn              = "arn:aws:secretsmanager:eu-central-1:111122223333:secret:tayyar/staging/runtime-test00"
  migration_secret_arn            = "arn:aws:secretsmanager:eu-central-1:111122223333:secret:tayyar/staging/migration-test00"
  staff_email_secret_arn          = "arn:aws:secretsmanager:eu-central-1:111122223333:secret:tayyar/staging/resend-test00"
  staff_email_origin              = "https://staging.tayyar.example"
  staff_email_from                = "invitations@staging.tayyar.example"
  admin_mfa_platform_owner_id     = "00000000-0000-4000-8000-000000000001"
  admin_mfa_security_approver_ids = ["00000000-0000-4000-8000-000000000002"]
  alarm_topic_arn                 = "arn:aws:sns:eu-central-1:111122223333:tayyar-stage-alarms"
  database_instance_class         = "db.t4g.medium"
  database_engine_version         = "18.1"
}

run "staging_bootstrap" {
  command = plan

  assert {
    condition     = length(aws_ecs_service.application) == 0 && length(aws_ecr_repository.application) == 2
    error_message = "Registry bootstrap must expose no application tasks."
  }

  assert {
    condition     = !aws_db_instance.application.multi_az && aws_db_instance.application.backup_retention_period == 7
    error_message = "Staging must use the approved Single-AZ and seven-day retention."
  }

  assert {
    condition     = length(aws_nat_gateway.workload) == 1 && !aws_db_instance.application.publicly_accessible
    error_message = "Staging should use one egress NAT and a private database."
  }
}

run "production_boundaries" {
  command = plan

  variables {
    github_oidc_provider_arn = "arn:aws:iam::111122223333:oidc-provider/token.actions.githubusercontent.com"
    environment              = "production"
    backup_copy_vault_arn    = "arn:aws:backup:eu-west-1:111122223333:backup-vault:tayyar-recovery"
    workload_digests = {
      frontend = "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
      backend  = "sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
    }
    enable_services = true
  }

  assert {
    condition     = length(aws_iam_role.github_release) == 2 && local.github_release_roles.deploy == "production"
    error_message = "Publishing and deployment must use separate roles in the approved production environment."
  }

  assert {
    condition     = aws_db_instance.application.multi_az && aws_db_instance.application.backup_retention_period == 35 && aws_db_instance.application.deletion_protection
    error_message = "Production must use Multi-AZ, 35-day PITR, and deletion protection."
  }

  assert {
    condition     = aws_lb.application.xff_header_processing_mode == "append" && !aws_lb.application.enable_xff_client_port
    error_message = "The trusted client identity implementation requires ALB append mode without client ports."
  }

  assert {
    condition     = alltrue([for service in aws_ecs_service.application : !service.network_configuration[0].assign_public_ip && service.deployment_circuit_breaker[0].rollback])
    error_message = "Application tasks must have private placement and deployment rollback enabled."
  }

  assert {
    condition     = length(aws_nat_gateway.workload) == 2 && length(aws_backup_vault_lock_configuration.production) == 1
    error_message = "Production must use per-zone NAT and protected backups."
  }
}

run "production_refuses_missing_secondary_vault" {
  command = plan

  variables {
    environment = "production"
  }

  expect_failures = [aws_backup_plan.weekly]
}
