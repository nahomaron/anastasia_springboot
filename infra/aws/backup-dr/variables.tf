variable "aws_region" {
  description = "AWS region containing the application data stores."
  type        = string
  default     = "us-east-2"
}

variable "environment" {
  description = "Environment name, such as staging or production."
  type        = string

  validation {
    condition     = contains(["staging", "production"], var.environment)
    error_message = "environment must be staging or production."
  }
}

variable "rds_resource_arn" {
  description = "ARN of the RDS database instance or cluster to protect with AWS Backup."
  type        = string
}

variable "rds_instance_identifier" {
  description = "RDS DB instance identifier used by evidence scripts. This module does not create or import the database."
  type        = string
}

variable "s3_bucket_name" {
  description = "Existing S3 bucket used by the backend for uploaded and generated objects."
  type        = string
}

variable "backup_vault_name" {
  description = "AWS Backup vault name."
  type        = string
  default     = null
}

variable "backup_plan_name" {
  description = "AWS Backup plan name."
  type        = string
  default     = null
}

variable "daily_backup_schedule" {
  description = "AWS Backup cron expression for daily backups."
  type        = string
  default     = "cron(0 7 * * ? *)"
}

variable "backup_start_window_minutes" {
  description = "Minutes after scheduled time that AWS Backup may start the backup job."
  type        = number
  default     = 60
}

variable "backup_completion_window_minutes" {
  description = "Minutes after backup start by which AWS Backup must complete the job."
  type        = number
  default     = 240
}

variable "backup_cold_storage_after_days" {
  description = "Days before recovery points transition to cold storage. Set null to disable cold storage transition."
  type        = number
  default     = null
}

variable "backup_delete_after_days" {
  description = "Days before AWS Backup recovery points are deleted."
  type        = number
  default     = 35

  validation {
    condition     = var.backup_delete_after_days >= 7
    error_message = "backup_delete_after_days must be at least 7."
  }
}

variable "enable_continuous_backup" {
  description = "Enable AWS Backup continuous backup where supported by the protected resource."
  type        = bool
  default     = true
}

variable "create_kms_key" {
  description = "Create a KMS key for S3 default encryption and AWS Backup vault encryption when explicit key ARNs are not provided."
  type        = bool
  default     = false
}

variable "s3_kms_key_arn" {
  description = "Optional existing KMS key ARN for S3 default encryption. When null and create_kms_key is true, this module creates a key. When null and create_kms_key is false, S3-managed AES256 encryption is used."
  type        = string
  default     = null
}

variable "backup_vault_kms_key_arn" {
  description = "Optional existing KMS key ARN for AWS Backup vault encryption. When null, the module-created key or S3 KMS key is reused when available."
  type        = string
  default     = null
}

variable "s3_noncurrent_version_expiration_days" {
  description = "Days to retain noncurrent object versions."
  type        = number
  default     = 90

  validation {
    condition     = var.s3_noncurrent_version_expiration_days >= 30
    error_message = "s3_noncurrent_version_expiration_days must be at least 30."
  }
}

variable "s3_abort_incomplete_multipart_upload_days" {
  description = "Days before incomplete multipart uploads are aborted."
  type        = number
  default     = 7
}

variable "tags" {
  description = "Tags applied to managed Backup/DR resources."
  type        = map(string)
  default     = {}
}

variable "create_github_oidc_provider" {
  description = "Create the GitHub Actions OIDC provider. Set false if the AWS account already has one."
  type        = bool
  default     = true
}

variable "github_oidc_provider_arn" {
  description = "Existing GitHub Actions OIDC provider ARN, required when create_github_oidc_provider is false and create_github_evidence_role is true."
  type        = string
  default     = null
}

variable "github_oidc_thumbprints" {
  description = "Thumbprints for the GitHub Actions OIDC provider."
  type        = list(string)
  default     = ["6938fd4d98bab03faadb97b34396831e3780aea1"]
}

variable "create_github_evidence_role" {
  description = "Create a read-only IAM role assumable by the Backup DR Evidence GitHub workflow."
  type        = bool
  default     = true
}

variable "github_owner" {
  description = "GitHub organization or user that owns the repository."
  type        = string
  default     = null
}

variable "github_repository" {
  description = "GitHub repository name."
  type        = string
  default     = null
}

variable "github_environment_names" {
  description = "GitHub Environment names allowed to assume the evidence role."
  type        = list(string)
  default     = ["staging", "production"]
}
