output "backup_dr_environment_variables" {
  description = "Values to configure on the matching GitHub Environment for the Backup DR Evidence workflow."
  value = {
    AWS_REGION                    = var.aws_region
    BACKUP_DR_AWS_ROLE_ARN        = try(aws_iam_role.github_evidence[0].arn, null)
    BACKUP_DR_DB_INSTANCE_ID      = var.rds_instance_identifier
    BACKUP_DR_S3_BUCKET           = var.s3_bucket_name
    BACKUP_DR_BACKUP_VAULT_NAME   = aws_backup_vault.main.name
    BACKUP_DR_BACKUP_PLAN_ID      = aws_backup_plan.main.id
    BACKUP_DR_BACKUP_RESOURCE_ARN = var.rds_resource_arn
  }
}

output "backup_vault_arn" {
  description = "AWS Backup vault ARN."
  value       = aws_backup_vault.main.arn
}

output "backup_plan_id" {
  description = "AWS Backup plan id."
  value       = aws_backup_plan.main.id
}

output "backup_role_arn" {
  description = "IAM role used by AWS Backup."
  value       = aws_iam_role.backup.arn
}

output "backup_dr_kms_key_arn" {
  description = "KMS key ARN created by the module, if create_kms_key is true."
  value       = try(aws_kms_key.backup_dr[0].arn, null)
}

output "github_evidence_role_arn" {
  description = "GitHub Actions OIDC role ARN for the Backup DR Evidence workflow, if created."
  value       = try(aws_iam_role.github_evidence[0].arn, null)
}
