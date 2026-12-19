locals {
  images = var.workload_digests == null ? {} : {
    frontend  = "${aws_ecr_repository.application["frontend"].repository_url}@${var.workload_digests.frontend}"
    backend   = "${aws_ecr_repository.application["backend"].repository_url}@${var.workload_digests.backend}"
    migration = "${aws_ecr_repository.application["backend"].repository_url}@${var.workload_digests.backend}"
  }

  backend_env = {
    DB_URL                          = "jdbc:postgresql://${aws_db_instance.application.endpoint}/tayyar?sslmode=verify-full&sslrootcert=/opt/tayyar/rds-global-bundle.pem"
    TAYYAR_TRUSTED_ALB_SUBNET_CIDRS = join(",", [for subnet in aws_subnet.ingress : subnet.cidr_block])
  }
  runtime_secrets = {
    DB_USERNAME = "${var.runtime_secret_arn}:DB_USERNAME::"
    DB_PASSWORD = "${var.runtime_secret_arn}:DB_PASSWORD::"
  }
  staff_email_secrets = {
    RESEND_API_KEY = "${var.staff_email_secret_arn}:RESEND_API_KEY::"
  }
  flyway_secrets = {
    DB_MIGRATION_USERNAME = "${var.migration_secret_arn}:DB_USERNAME::"
    DB_MIGRATION_PASSWORD = "${var.migration_secret_arn}:DB_PASSWORD::"
  }
  secret_arns = {
    frontend  = []
    backend   = [var.runtime_secret_arn, var.staff_email_secret_arn]
    migration = [var.runtime_secret_arn, var.migration_secret_arn]
  }
}

resource "aws_ecr_repository" "application" {
  for_each             = toset(["frontend", "backend"])
  name                 = "${local.name}/${each.value}"
  image_tag_mutability = "IMMUTABLE"
  force_delete         = false
  image_scanning_configuration {
    scan_on_push = true
  }
}

resource "aws_ecs_cluster" "application" {
  name = local.name
  setting {
    name  = "containerInsights"
    value = "enabled"
  }
}

resource "aws_cloudwatch_log_group" "workload" {
  for_each          = toset(["frontend", "backend", "migration"])
  name              = "/ecs/${local.name}/${each.value}"
  retention_in_days = local.production ? 90 : 30
}

data "aws_iam_policy_document" "ecs_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "execution" {
  for_each           = aws_cloudwatch_log_group.workload
  name               = "${local.name}-${each.key}-execution"
  assume_role_policy = data.aws_iam_policy_document.ecs_assume.json
}

resource "aws_iam_role_policy_attachment" "execution" {
  for_each   = aws_iam_role.execution
  role       = each.value.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

resource "aws_iam_role_policy" "secrets" {
  for_each = { for name, arns in local.secret_arns : name => arns if length(arns) > 0 }
  role     = aws_iam_role.execution[each.key].name
  name     = "load-application-secrets"
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["secretsmanager:GetSecretValue"]
      Resource = each.value
    }]
  })
}

resource "aws_ecs_task_definition" "workload" {
  for_each                 = local.images
  skip_destroy             = true
  family                   = "${local.name}-${each.key}"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = each.key == "frontend" ? 256 : 512
  memory                   = each.key == "frontend" ? 512 : 1024
  execution_role_arn       = aws_iam_role.execution[each.key].arn
  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }
  volume { name = "tmp" }

  container_definitions = jsonencode([{
    name                   = each.key
    image                  = each.value
    essential              = true
    readonlyRootFilesystem = true
    stopTimeout            = 45
    environment = [
      for key, value in(
        each.key == "frontend" ? tomap({}) :
        merge(local.backend_env, {
          SPRING_PROFILES_ACTIVE = each.key == "migration" ? "migrate,container-migrate" : "production"
          }, each.key == "backend" ? {
          STAFF_EMAIL_FROM             = var.staff_email_from
          STAFF_EMAIL_ORIGIN           = var.staff_email_origin
          ADMIN_MFA_ORIGIN             = var.staff_email_origin
          ADMIN_MFA_PLATFORM_OWNER     = var.admin_mfa_platform_owner_id
          ADMIN_MFA_SECURITY_APPROVERS = join(",", var.admin_mfa_security_approver_ids)
        } : {})
      ) : { name = key, value = value }
    ]
    secrets = [
      for key, reference in(
        each.key == "frontend" ? tomap({}) :
        each.key == "migration" ? merge(local.runtime_secrets, local.flyway_secrets) :
        merge(local.runtime_secrets, local.staff_email_secrets)
      ) : { name = key, valueFrom = reference }
    ]
    portMappings = each.key == "migration" ? [] : [{ containerPort = 8080, protocol = "tcp" }]
    mountPoints  = [{ sourceVolume = "tmp", containerPath = "/tmp", readOnly = false }]
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.workload[each.key].name
        awslogs-region        = var.region
        awslogs-stream-prefix = "task"
      }
    }
  }])

  lifecycle {
    precondition {
      condition     = length(distinct([var.runtime_secret_arn, var.migration_secret_arn, var.staff_email_secret_arn])) == 3
      error_message = "Flyway, the application database role, and transactional email require separate Secrets Manager entries."
    }
    precondition {
      condition = !contains(
        [for id in var.admin_mfa_security_approver_ids : lower(id)],
        lower(var.admin_mfa_platform_owner_id)
      )
      error_message = "Assisted recovery requires a security approver distinct from the platform owner."
    }
  }
}

resource "aws_ecs_service" "application" {
  for_each                           = { for name, task in aws_ecs_task_definition.workload : name => task if var.enable_services && name != "migration" }
  name                               = "${local.name}-${each.key}"
  cluster                            = aws_ecs_cluster.application.arn
  task_definition                    = each.value.arn
  launch_type                        = "FARGATE"
  desired_count                      = local.production ? 2 : 1
  health_check_grace_period_seconds  = 60
  deployment_minimum_healthy_percent = 100
  deployment_maximum_percent         = 200

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  network_configuration {
    subnets          = [for subnet in aws_subnet.workload : subnet.id]
    security_groups  = [aws_security_group.boundary[each.key].id]
    assign_public_ip = false
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.service[each.key].arn
    container_name   = each.key
    container_port   = 8080
  }

  depends_on = [aws_lb_listener.https, aws_lb_listener_rule.api, aws_iam_role_policy_attachment.execution]

  lifecycle {
    ignore_changes = [task_definition]
  }
}

output "release_resources" {
  value = {
    cluster_arn              = aws_ecs_cluster.application.arn
    repositories             = { for name, repo in aws_ecr_repository.application : name => repo.repository_url }
    desired_service_names    = { for name, service in aws_ecs_service.application : name => service.name }
    task_definitions         = { for name, task in aws_ecs_task_definition.workload : name => task.arn }
    private_subnets          = [for subnet in aws_subnet.workload : subnet.id]
    migration_security_group = aws_security_group.boundary["migration"].id
    load_balancer_hostname   = aws_lb.application.dns_name
    database_instance        = aws_db_instance.application.identifier
  }
}
