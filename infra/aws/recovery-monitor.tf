locals {
  recovery_namespace = "Tayyar/${var.environment}"
  recovery_monitor   = "${local.name}-recovery-age"
}

data "archive_file" "recovery_monitor" {
  type        = "zip"
  source_file = "${path.module}/recovery_monitor.py"
  output_path = "${path.module}/.terraform/recovery-monitor.zip"
}

data "aws_iam_policy_document" "recovery_monitor_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["lambda.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "recovery_monitor" {
  name               = local.recovery_monitor
  assume_role_policy = data.aws_iam_policy_document.recovery_monitor_assume.json
}

resource "aws_cloudwatch_log_group" "recovery_monitor" {
  name              = "/aws/lambda/${local.recovery_monitor}"
  retention_in_days = 30
}

resource "aws_iam_role_policy" "recovery_monitor" {
  name = "read-rds-recovery-age"
  role = aws_iam_role.recovery_monitor.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect   = "Allow"
        Action   = ["rds:DescribeDBInstances"]
        Resource = [aws_db_instance.application.arn]
      },
      {
        Effect    = "Allow"
        Action    = ["cloudwatch:PutMetricData"]
        Resource  = "*"
        Condition = { StringEquals = { "cloudwatch:namespace" = local.recovery_namespace } }
      },
      {
        Effect   = "Allow"
        Action   = ["logs:CreateLogStream", "logs:PutLogEvents"]
        Resource = "${aws_cloudwatch_log_group.recovery_monitor.arn}:*"
      }
    ]
  })
}

resource "aws_lambda_function" "recovery_monitor" {
  function_name    = local.recovery_monitor
  role             = aws_iam_role.recovery_monitor.arn
  runtime          = "python3.13"
  handler          = "recovery_monitor.handler"
  filename         = data.archive_file.recovery_monitor.output_path
  source_code_hash = data.archive_file.recovery_monitor.output_base64sha256
  timeout          = 20
  environment {
    variables = {
      DATABASE_INSTANCE = aws_db_instance.application.identifier
      METRIC_NAMESPACE  = local.recovery_namespace
    }
  }
}

resource "aws_cloudwatch_event_rule" "recovery_sample" {
  name                = "${local.name}-sample-restorable-time"
  schedule_expression = "rate(5 minutes)"
}

resource "aws_lambda_permission" "recovery_sample" {
  statement_id  = "AllowRecoverySchedule"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.recovery_monitor.function_name
  principal     = "events.amazonaws.com"
  source_arn    = aws_cloudwatch_event_rule.recovery_sample.arn
}

resource "aws_cloudwatch_event_target" "recovery_sample" {
  rule = aws_cloudwatch_event_rule.recovery_sample.name
  arn  = aws_lambda_function.recovery_monitor.arn
}

resource "aws_cloudwatch_metric_alarm" "recovery_age" {
  alarm_name          = "${local.name}-latest-restorable-time"
  namespace           = local.recovery_namespace
  metric_name         = "LatestRestorableAge"
  statistic           = "Maximum"
  threshold           = 900
  comparison_operator = "GreaterThanThreshold"
  evaluation_periods  = 2
  period              = 300
  treat_missing_data  = "breaching"
  dimensions          = { DBInstanceIdentifier = aws_db_instance.application.identifier }
  alarm_actions       = [var.alarm_topic_arn]
}
