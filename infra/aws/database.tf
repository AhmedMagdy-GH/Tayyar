resource "aws_kms_key" "data" {
  description         = "Encryption for ${local.name} PostgreSQL and backups"
  enable_key_rotation = true
}

resource "aws_db_subnet_group" "application" {
  name       = local.name
  subnet_ids = [for subnet in aws_subnet.database : subnet.id]
}

resource "aws_db_parameter_group" "application" {
  name   = "${local.name}-postgres18"
  family = "postgres18"
  parameter {
    name  = "rds.force_ssl"
    value = "1"
  }
}

resource "aws_db_instance" "application" {
  identifier                      = local.name
  engine                          = "postgres"
  engine_version                  = var.database_engine_version
  instance_class                  = var.database_instance_class
  db_name                         = "tayyar"
  username                        = "tayyar_bootstrap"
  manage_master_user_password     = true
  allocated_storage               = var.database_storage_gib
  storage_type                    = "gp3"
  storage_encrypted               = true
  kms_key_id                      = aws_kms_key.data.arn
  db_subnet_group_name            = aws_db_subnet_group.application.name
  parameter_group_name            = aws_db_parameter_group.application.name
  vpc_security_group_ids          = [aws_security_group.boundary["database"].id]
  multi_az                        = local.production
  publicly_accessible             = false
  backup_retention_period         = local.production ? 35 : 7
  backup_window                   = "01:00-01:30"
  maintenance_window              = "sun:02:00-sun:03:00"
  deletion_protection             = local.production
  copy_tags_to_snapshot           = true
  skip_final_snapshot             = false
  final_snapshot_identifier       = "${local.name}-final"
  enabled_cloudwatch_logs_exports = ["postgresql", "upgrade"]
}

data "aws_iam_policy_document" "backup_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["backup.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "backup" {
  name               = "${local.name}-backup"
  assume_role_policy = data.aws_iam_policy_document.backup_assume.json
}

resource "aws_iam_role_policy_attachment" "backup" {
  role       = aws_iam_role.backup.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSBackupServiceRolePolicyForBackup"
}

resource "aws_backup_vault" "application" {
  name        = local.name
  kms_key_arn = aws_kms_key.data.arn
}

resource "aws_backup_vault_lock_configuration" "production" {
  count              = local.production ? 1 : 0
  backup_vault_name  = aws_backup_vault.application.name
  min_retention_days = 90
  max_retention_days = 365
}

resource "aws_backup_plan" "weekly" {
  name = "${local.name}-weekly"
  rule {
    rule_name         = "weekly"
    target_vault_name = aws_backup_vault.application.name
    schedule          = "cron(0 4 ? * SUN *)"
    recovery_point_tags = {
      Environment = var.environment
    }
    lifecycle {
      delete_after = 90
    }
    dynamic "copy_action" {
      for_each = var.backup_copy_vault_arn == null ? [] : [var.backup_copy_vault_arn]
      content {
        destination_vault_arn = copy_action.value
        lifecycle {
          delete_after = 90
        }
      }
    }
  }

  lifecycle {
    precondition {
      condition     = !local.production || var.backup_copy_vault_arn != null
      error_message = "Production requires an encrypted cross-region recovery vault approved for data residency."
    }
  }
}

resource "aws_backup_selection" "postgres" {
  name         = "${local.name}-postgres"
  plan_id      = aws_backup_plan.weekly.id
  iam_role_arn = aws_iam_role.backup.arn
  resources    = [aws_db_instance.application.arn]
}
