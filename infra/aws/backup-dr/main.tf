locals {
  name_prefix                     = "anastasis-${var.environment}"
  backup_vault_name               = coalesce(var.backup_vault_name, "${local.name_prefix}-backup-vault")
  backup_plan_name                = coalesce(var.backup_plan_name, "${local.name_prefix}-backup-plan")
  module_kms_key_arn              = var.create_kms_key ? aws_kms_key.backup_dr[0].arn : null
  effective_s3_kms_key_arn        = coalesce(var.s3_kms_key_arn, local.module_kms_key_arn)
  effective_backup_kms_key_arn    = coalesce(var.backup_vault_kms_key_arn, local.effective_s3_kms_key_arn)
  s3_encryption_algorithm         = local.effective_s3_kms_key_arn == null ? "AES256" : "aws:kms"
  github_oidc_provider_arn        = var.create_github_oidc_provider ? aws_iam_openid_connect_provider.github_actions[0].arn : coalesce(var.github_oidc_provider_arn, "__missing_github_oidc_provider_arn__")
  github_environment_sub_patterns = var.create_github_evidence_role ? [
    for name in var.github_environment_names : "repo:${coalesce(var.github_owner, "__missing_owner__")}/${coalesce(var.github_repository, "__missing_repository__")}:environment:${name}"
  ] : []
}

data "aws_partition" "current" {}

resource "aws_kms_key" "backup_dr" {
  count = var.create_kms_key ? 1 : 0

  description             = "Anastasis ${var.environment} Backup/DR encryption key"
  deletion_window_in_days = 30
  enable_key_rotation     = true
}

resource "aws_kms_alias" "backup_dr" {
  count = var.create_kms_key ? 1 : 0

  name          = "alias/${local.name_prefix}-backup-dr"
  target_key_id = aws_kms_key.backup_dr[0].key_id
}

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
      kms_master_key_id = local.effective_s3_kms_key_arn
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
  name        = local.backup_vault_name
  kms_key_arn = local.effective_backup_kms_key_arn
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

resource "aws_iam_openid_connect_provider" "github_actions" {
  count = var.create_github_oidc_provider ? 1 : 0

  url             = "https://token.actions.githubusercontent.com"
  client_id_list  = ["sts.amazonaws.com"]
  thumbprint_list = var.github_oidc_thumbprints
}

data "aws_iam_policy_document" "github_evidence_assume_role" {
  count = var.create_github_evidence_role ? 1 : 0

  statement {
    effect  = "Allow"
    actions = ["sts:AssumeRoleWithWebIdentity"]

    principals {
      type        = "Federated"
      identifiers = [local.github_oidc_provider_arn]
    }

    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:aud"
      values   = ["sts.amazonaws.com"]
    }

    condition {
      test     = "StringLike"
      variable = "token.actions.githubusercontent.com:sub"
      values   = local.github_environment_sub_patterns
    }
  }
}

resource "aws_iam_role" "github_evidence" {
  count = var.create_github_evidence_role ? 1 : 0

  name               = "${local.name_prefix}-backup-dr-evidence"
  assume_role_policy = data.aws_iam_policy_document.github_evidence_assume_role[0].json

  lifecycle {
    precondition {
      condition     = var.github_owner != null && var.github_repository != null
      error_message = "github_owner and github_repository are required when create_github_evidence_role is true."
    }

    precondition {
      condition     = local.github_oidc_provider_arn != "__missing_github_oidc_provider_arn__"
      error_message = "github_oidc_provider_arn is required when create_github_oidc_provider is false and create_github_evidence_role is true."
    }
  }
}

data "aws_iam_policy_document" "github_evidence_read" {
  count = var.create_github_evidence_role ? 1 : 0

  statement {
    sid       = "ReadRdsBackupEvidence"
    actions   = ["rds:DescribeDBInstances"]
    resources = ["*"]
  }

  statement {
    sid = "ReadS3BackupEvidence"
    actions = [
      "s3:GetBucketEncryption",
      "s3:GetBucketLifecycleConfiguration",
      "s3:GetBucketLocation",
      "s3:GetBucketVersioning"
    ]
    resources = ["arn:${data.aws_partition.current.partition}:s3:::${var.s3_bucket_name}"]
  }

  statement {
    sid = "ReadAwsBackupEvidence"
    actions = [
      "backup:DescribeBackupVault",
      "backup:GetBackupPlan",
      "backup:ListProtectedResources"
    ]
    resources = ["*"]
  }
}

resource "aws_iam_role_policy" "github_evidence_read" {
  count = var.create_github_evidence_role ? 1 : 0

  name   = "${local.name_prefix}-backup-dr-evidence-read"
  role   = aws_iam_role.github_evidence[0].id
  policy = data.aws_iam_policy_document.github_evidence_read[0].json
}
