locals {
  database_alarms = {
    cpu         = { metric = "CPUUtilization", threshold = 80, comparison = "GreaterThanThreshold" }
    storage     = { metric = "FreeStorageSpace", threshold = 5368709120, comparison = "LessThanThreshold" }
    connections = { metric = "DatabaseConnections", threshold = var.database_connection_alarm, comparison = "GreaterThanThreshold" }
  }
  ecs_alarms = tomap({
    for pair in setproduct(keys(aws_ecs_service.application), ["CPUUtilization", "MemoryUtilization"]) :
    "${pair[0]}-${pair[1]}" => { service = pair[0], metric = pair[1] }
  })
  application_signals = {
    rate-limit = { pattern = "\"status=429\"", threshold = 20 }
    authentication = {
      pattern   = "{ ($.httpPath = \"/api/v1/auth/session\") && ($.message = \"*status=401*\") }"
      threshold = 25
    }
    checkout-errors = {
      pattern   = "{ ($.httpPath = \"/api/v1/checkout*\") && ($.message = \"*status=5*\" ) }"
      threshold = 3
    }
    payment-errors = {
      pattern   = "{ ($.httpPath = \"/api/v1/driver/orders/*\") && ($.message = \"*status=5*\") }"
      threshold = 3
    }
    privileged-denials = {
      pattern   = "{ ($.httpPath = \"/api/v1/admin/*\") && ($.message = \"*status=403*\") }"
      threshold = 10
    }
    migration-errors = {
      pattern   = "{ ($.level = \"ERROR\") }"
      threshold = 1
    }
  }
}

resource "aws_cloudwatch_metric_alarm" "database" {
  for_each            = local.database_alarms
  alarm_name          = "${local.name}-database-${each.key}"
  namespace           = "AWS/RDS"
  metric_name         = each.value.metric
  comparison_operator = each.value.comparison
  threshold           = each.value.threshold
  evaluation_periods  = 3
  period              = 60
  statistic           = "Average"
  treat_missing_data  = "missing"
  dimensions          = { DBInstanceIdentifier = aws_db_instance.application.identifier }
  alarm_actions       = [var.alarm_topic_arn]
  ok_actions          = [var.alarm_topic_arn]
}

resource "aws_cloudwatch_metric_alarm" "healthy_targets" {
  for_each            = aws_ecs_service.application
  alarm_name          = "${local.name}-${each.key}-healthy-targets"
  namespace           = "AWS/ApplicationELB"
  metric_name         = "HealthyHostCount"
  comparison_operator = "LessThanThreshold"
  threshold           = local.production ? 2 : 1
  evaluation_periods  = 3
  period              = 60
  statistic           = "Maximum"
  treat_missing_data  = "breaching"
  dimensions = {
    LoadBalancer = aws_lb.application.arn_suffix
    TargetGroup  = aws_lb_target_group.service[each.key].arn_suffix
  }
  alarm_actions = [var.alarm_topic_arn]
}

resource "aws_cloudwatch_metric_alarm" "api_latency" {
  alarm_name                            = "${local.name}-api-p95"
  namespace                             = "AWS/ApplicationELB"
  metric_name                           = "TargetResponseTime"
  extended_statistic                    = "p95"
  threshold                             = var.api_latency_alarm_seconds
  comparison_operator                   = "GreaterThanThreshold"
  evaluation_periods                    = 3
  period                                = 60
  evaluate_low_sample_count_percentiles = "ignore"
  treat_missing_data                    = "notBreaching"
  dimensions = {
    LoadBalancer = aws_lb.application.arn_suffix
    TargetGroup  = aws_lb_target_group.service["backend"].arn_suffix
  }
  alarm_actions = [var.alarm_topic_arn]
}

resource "aws_cloudwatch_metric_alarm" "api_5xx" {
  alarm_name          = "${local.name}-api-5xx"
  namespace           = "AWS/ApplicationELB"
  metric_name         = "HTTPCode_Target_5XX_Count"
  statistic           = "Sum"
  threshold           = 5
  comparison_operator = "GreaterThanOrEqualToThreshold"
  evaluation_periods  = 2
  period              = 60
  treat_missing_data  = "notBreaching"
  dimensions = {
    LoadBalancer = aws_lb.application.arn_suffix
    TargetGroup  = aws_lb_target_group.service["backend"].arn_suffix
  }
  alarm_actions = [var.alarm_topic_arn]
}

resource "aws_cloudwatch_metric_alarm" "ecs_usage" {
  for_each            = local.ecs_alarms
  alarm_name          = "${local.name}-${lower(each.key)}"
  namespace           = "AWS/ECS"
  metric_name         = each.value.metric
  statistic           = "Average"
  threshold           = 80
  comparison_operator = "GreaterThanThreshold"
  evaluation_periods  = 3
  period              = 60
  treat_missing_data  = "missing"
  dimensions = {
    ClusterName = aws_ecs_cluster.application.name
    ServiceName = aws_ecs_service.application[each.value.service].name
  }
  alarm_actions = [var.alarm_topic_arn]
}

resource "aws_cloudwatch_log_metric_filter" "signals" {
  for_each       = local.application_signals
  name           = each.key
  pattern        = each.value.pattern
  log_group_name = aws_cloudwatch_log_group.workload[each.key == "migration-errors" ? "migration" : "backend"].name
  metric_transformation {
    name          = each.key
    namespace     = "Tayyar/${var.environment}"
    value         = "1"
    default_value = 0
  }
}

resource "aws_cloudwatch_metric_alarm" "signals" {
  for_each            = local.application_signals
  alarm_name          = "${local.name}-${each.key}"
  namespace           = "Tayyar/${var.environment}"
  metric_name         = aws_cloudwatch_log_metric_filter.signals[each.key].metric_transformation[0].name
  statistic           = "Sum"
  threshold           = each.value.threshold
  comparison_operator = "GreaterThanOrEqualToThreshold"
  evaluation_periods  = 1
  period              = 300
  treat_missing_data  = "notBreaching"
  alarm_actions       = [var.alarm_topic_arn]
}

resource "aws_cloudwatch_event_rule" "deployment_failure" {
  name = "${local.name}-deployment-failure"
  event_pattern = jsonencode({
    source      = ["aws.ecs"]
    detail-type = ["ECS Deployment State Change"]
    resources   = [{ prefix = "arn:aws:ecs:${var.region}:${var.account_id}:service/${aws_ecs_cluster.application.name}/" }]
    detail      = { eventName = ["SERVICE_DEPLOYMENT_FAILED"] }
  })
  state = var.enable_services ? "ENABLED" : "DISABLED"
}

resource "aws_cloudwatch_event_target" "deployment_failure" {
  rule = aws_cloudwatch_event_rule.deployment_failure.name
  arn  = var.alarm_topic_arn
}

resource "aws_cloudwatch_event_rule" "backup_failure" {
  name = "${local.name}-backup-failure"
  event_pattern = jsonencode({
    source      = ["aws.backup"]
    detail-type = ["Backup Job State Change", "Copy Job State Change"]
    detail = {
      resourceArn = [aws_db_instance.application.arn]
      state       = ["FAILED", "ABORTED", "EXPIRED", "PARTIAL"]
    }
  })
}

resource "aws_cloudwatch_event_target" "backup_failure" {
  rule = aws_cloudwatch_event_rule.backup_failure.name
  arn  = var.alarm_topic_arn
}
