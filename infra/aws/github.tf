variable "github_oidc_provider_arn" {
  type        = string
  description = "Existing GitHub Actions OIDC provider ARN in the approved AWS account."
  default     = null
}

variable "github_repository" {
  type        = string
  description = "GitHub organization or owner and repository name trusted by release roles."
  default     = "AhmedMagdy-GH/Tayyar"
}

locals {
  github_release_roles = var.github_oidc_provider_arn == null ? {} : {
    deploy  = var.environment
    publish = "${var.environment}-candidate"
  }
  ecs_prefix = "arn:aws:ecs:${var.region}:${var.account_id}"
}

data "aws_iam_policy_document" "github_assume" {
  for_each = local.github_release_roles
  statement {
    actions = ["sts:AssumeRoleWithWebIdentity"]
    principals {
      type        = "Federated"
      identifiers = [var.github_oidc_provider_arn]
    }
    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:aud"
      values   = ["sts.amazonaws.com"]
    }
    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:sub"
      values   = ["repo:${var.github_repository}:environment:${each.value}"]
    }
  }
}

resource "aws_iam_role" "github_release" {
  for_each           = local.github_release_roles
  name               = "${local.name}-github-${each.key}"
  assume_role_policy = data.aws_iam_policy_document.github_assume[each.key].json
}

resource "aws_iam_role_policy" "github_registry" {
  for_each = aws_iam_role.github_release
  role     = each.value.name
  name     = "release-image-registry"
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect = "Allow", Resource = "*", Action = ["ecr:GetAuthorizationToken"]
      },
      {
        Effect   = "Allow"
        Resource = [for repo in aws_ecr_repository.application : repo.arn]
        Action = concat(["ecr:BatchCheckLayerAvailability", "ecr:BatchGetImage", "ecr:GetDownloadUrlForLayer"], each.key == "publish" ? [
          "ecr:CompleteLayerUpload", "ecr:DescribeImages", "ecr:InitiateLayerUpload",
          "ecr:PutImage", "ecr:UploadLayerPart"
        ] : [])
      },
    ]
  })
}

resource "aws_iam_role_policy" "github_deploy" {
  for_each = { for role, value in aws_iam_role.github_release : role => value if role == "deploy" }
  role     = each.value.name
  name     = "roll-out-tayyar"
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect = "Allow", Resource = "*", Action = ["ecs:DescribeTaskDefinition"]
      },
      {
        Effect   = "Allow"
        Resource = [for component in ["frontend", "backend"] : "${local.ecs_prefix}:service/${local.name}/${local.name}-${component}"]
        Action   = ["ecs:DescribeServices", "ecs:UpdateService"]
      },
      {
        Effect    = "Allow"
        Resource  = "${local.ecs_prefix}:task-definition/${local.name}-migration:*"
        Action    = ["ecs:RunTask"]
        Condition = { ArnEquals = { "ecs:cluster" = aws_ecs_cluster.application.arn } }
      },
      {
        Effect   = "Allow"
        Resource = "${local.ecs_prefix}:task/${local.name}/*"
        Action   = ["ecs:DescribeTasks"]
      },
      {
        Effect    = "Allow"
        Resource  = aws_iam_role.execution["migration"].arn
        Action    = ["iam:PassRole"]
        Condition = { StringEquals = { "iam:PassedToService" = "ecs-tasks.amazonaws.com" } }
      }
    ]
  })
}

output "github_release_role_arns" {
  value = { for name, role in aws_iam_role.github_release : name => role.arn }
}
