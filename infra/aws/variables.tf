variable "environment" {
  type = string
  validation {
    condition     = contains(["staging", "production"], var.environment)
    error_message = "Use staging or production."
  }
}

variable "account_id" {
  type        = string
  description = "Approved AWS account ID for this state."
  validation {
    condition     = can(regex("^[0-9]{12}$", var.account_id))
    error_message = "Supply a twelve-digit AWS account ID."
  }
}

variable "region" {
  type        = string
  description = "Explicitly approved primary AWS region. Frankfurt is proposed."
}

variable "availability_zones" {
  type        = list(string)
  description = "Two distinct Availability Zones in the approved region."
  validation {
    condition     = length(var.availability_zones) == 2 && length(distinct(var.availability_zones)) == 2
    error_message = "Supply exactly two different Availability Zones."
  }
}

variable "network_cidr" {
  type        = string
  description = "Dedicated IPv4 VPC CIDR with space for eight subnets."
  validation {
    condition     = can(cidrsubnet(var.network_cidr, 3, 7))
    error_message = "Supply a sufficiently large VPC CIDR."
  }
}

variable "certificate_arn" {
  type        = string
  description = "Existing AWS ACM certificate validated for the application hostname."
}

variable "runtime_secret_arn" {
  type        = string
  description = "Secrets Manager JSON with DB_USERNAME and DB_PASSWORD for the runtime role."
}

variable "migration_secret_arn" {
  type        = string
  description = "Secrets Manager JSON with DB_USERNAME and DB_PASSWORD for the separate Flyway owner."
}

variable "staff_email_secret_arn" {
  type        = string
  description = "Dedicated Secrets Manager JSON with RESEND_API_KEY, readable only by the backend execution role."
}

variable "staff_email_origin" {
  type        = string
  description = "Approved HTTPS application origin for links sent to staff."
  validation {
    condition     = can(regex("^https://[a-zA-Z0-9.-]+$", var.staff_email_origin))
    error_message = "Supply an HTTPS staff invitation origin without a path."
  }
}

variable "staff_email_from" {
  type        = string
  description = "Staff invitation sender on the verified Resend sending domain."
  validation {
    condition     = can(regex("^[^@[:space:]]+@[^@[:space:]]+$", var.staff_email_from))
    error_message = "Supply an email address on the verified sender domain."
  }
}

variable "admin_mfa_platform_owner_id" {
  type        = string
  description = "Account ID of the independently designated platform owner."
  validation {
    condition     = can(regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$", var.admin_mfa_platform_owner_id))
    error_message = "Supply the approved platform owner's account UUID."
  }
}

variable "admin_mfa_security_approver_ids" {
  type        = list(string)
  description = "Approved security approver account IDs. An empty list requires the offline procedure for a sole administrator."
  default     = []
  validation {
    condition = alltrue([
      for id in var.admin_mfa_security_approver_ids :
      can(regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$", id))
    ])
    error_message = "Supply security approver account UUIDs."
  }
}

variable "database_instance_class" {
  type        = string
  description = "Operator-sized supported RDS PostgreSQL instance class."
}

variable "database_storage_gib" {
  type    = number
  default = 30
}

variable "database_engine_version" {
  type        = string
  description = "Approved RDS PostgreSQL 18 minor supported in the chosen region."
}

variable "workload_digests" {
  description = "Both digests from verified images, or null for registry and infrastructure bootstrap."
  type        = object({ frontend = string, backend = string })
  default     = null
  validation {
    condition = var.workload_digests == null ? true : alltrue([
      for digest in values(var.workload_digests) : can(regex("^sha256:[a-f0-9]{64}$", digest))
    ])
    error_message = "Deploy only verified image digests."
  }
}

variable "alarm_topic_arn" {
  type        = string
  description = "Existing environment-specific SNS topic for operational alarms."
}

variable "backup_copy_vault_arn" {
  type        = string
  description = "Preprovisioned encrypted backup vault in an approved recovery region."
  default     = null
}

variable "enable_services" {
  type        = bool
  description = "Enable first-time services only after the isolated migration workload succeeds."
  default     = false
  validation {
    condition     = !var.enable_services || var.workload_digests != null
    error_message = "Supply verified images before enabling the services."
  }
}

variable "database_connection_alarm" {
  type        = number
  description = "Alert threshold below max_connections for the approved DB class."
  default     = 75
}

variable "api_latency_alarm_seconds" {
  type        = number
  description = "Provisional p95 target latency threshold, calibrated in staging."
  default     = 1.5
}
