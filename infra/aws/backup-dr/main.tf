locals {
  name_prefix             = "anastasis-${var.environment}"
  backup_vault_name       = coalesce(var.backup_vault_name, "${local.name_prefix}-backup-vault")
  backup_plan_name        = coalesce(var.backup_plan_name, "${local.name_prefix}-backup-plan")
  s3_encryption_algorithm = var.s3_kms_key_arn == null ? "AES256" : "aws:kms"
}

data "aws_partition" "current" {}

resource "aws_s3_bucket_versioning" "assets" {
  bucket = var.s3_bucket_name

  versioning_configuration {
    status = "Enabled"
  }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "assets" {
  bucket = var.s3_bucket_name

  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm     = local.s3_encryption_algorithm
      kms_master_key_id = var.s3_kms_key_arn
    }
  }
}

resource "aws_s3_bucket_lifecycle_configuration" "assets" {
  bucket = var.s3_bucket_name

  rule {
    id     = "backup-dr-retention"
    status = "Enabled"

    filter {
      prefix = ""
    }

    noncurrent_version_expiration {
      noncurrent_days = var.s3_noncurrent_version_expiration_days
    }

    abort_incomplete_multipart_upload {
      days_after_initiation = var.s3_abort_incomplete_multipart_upload_days
    }
  }

  depends_on = [aws_s3_bucket_versioning.assets]
}

resource "aws_backup_vault" "main" {
  name = local.backup_vault_name
}

resource "aws_iam_role" "backup" {
  name = "${local.name_prefix}-aws-backup-role"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect = "Allow"
        Principal = {
          Service = "backup.amazonaws.com"
        }
        Action = "sts:AssumeRole"
      }
    ]
  })
}

resource "aws_iam_role_policy_attachment" "backup_service" {
  role       = aws_iam_role.backup.name
  policy_arn = "arn:${data.aws_partition.current.partition}:iam::aws:policy/service-role/AWSBackupServiceRolePolicyForBackup"
}

resource "aws_iam_role_policy_attachment" "restore_service" {
  role       = aws_iam_role.backup.name
  policy_arn = "arn:${data.aws_partition.current.partition}:iam::aws:policy/service-role/AWSBackupServiceRolePolicyForRestores"
}

resource "aws_iam_role_policy_attachment" "s3_backup_service" {
  role       = aws_iam_role.backup.name
  policy_arn = "arn:${data.aws_partition.current.partition}:iam::aws:policy/AWSBackupServiceRolePolicyForS3Backup"
}

resource "aws_iam_role_policy_attachment" "s3_restore_service" {
  role       = aws_iam_role.backup.name
  policy_arn = "arn:${data.aws_partition.current.partition}:iam::aws:policy/AWSBackupServiceRolePolicyForS3Restore"
}

resource "aws_backup_plan" "main" {
  name = local.backup_plan_name

  rule {
    rule_name                = "daily-retention"
    target_vault_name        = aws_backup_vault.main.name
    schedule                 = var.daily_backup_schedule
    start_window             = var.backup_start_window_minutes
    completion_window        = var.backup_completion_window_minutes
    enable_continuous_backup = var.enable_continuous_backup

    lifecycle {
      cold_storage_after = var.backup_cold_storage_after_days
      delete_after       = var.backup_delete_after_days
    }
  }
}

resource "aws_backup_selection" "main" {
  iam_role_arn = aws_iam_role.backup.arn
  name         = "${local.name_prefix}-backup-selection"
  plan_id      = aws_backup_plan.main.id

  resources = [
    var.rds_resource_arn,
    "arn:${data.aws_partition.current.partition}:s3:::${var.s3_bucket_name}"
  ]
}
