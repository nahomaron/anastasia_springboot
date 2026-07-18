# Backup/DR Infrastructure

This Terraform module manages repository-owned Backup/DR controls for existing Anastasia AWS data stores.

It intentionally does not create or recreate the application RDS database or S3 assets bucket. Those resources must already exist, and operators should import or review any pre-existing bucket configuration before applying this module.

## Managed Controls

- S3 bucket versioning for the backend assets bucket.
- S3 default server-side encryption using either a module-created KMS key, a provided KMS key, or AES256.
- S3 lifecycle retention for noncurrent object versions.
- Optional KMS key for S3 default encryption and AWS Backup vault encryption.
- AWS Backup vault.
- AWS Backup plan with daily schedule and retention lifecycle.
- AWS Backup selection for the existing RDS resource and assets bucket.
- IAM role used by AWS Backup, including the S3-specific AWS Backup managed policies required for S3 backup and restore.
- Optional GitHub Actions OIDC provider and read-only evidence role used by `.github/workflows/backup-dr-evidence.yml`.

## Not Managed

- RDS instance creation.
- RDS storage encryption setting for an existing database.
- RDS backup retention setting on the database itself.
- S3 object lock or cross-region replication.
- Existing GitHub Actions OIDC provider import when one already exists in the AWS account.

RDS encryption and native RDS backup retention should be configured on the database resource itself. Use `scripts/dr/check_rds_backup_controls.sh` and the `Backup DR Evidence` workflow to verify those controls until the database resource is also managed by IaC.

## Example

Create an environment-specific `.tfvars` file outside source control or from a secure deployment system:

```hcl
aws_region              = "us-east-2"
environment             = "production"
rds_instance_identifier = "anastasis-production"
rds_resource_arn        = "arn:aws:rds:us-east-2:123456789012:db:anastasis-production"
s3_bucket_name          = "anastasis-production-assets"
github_owner            = "nahomaron"
github_repository       = "anastasia_springboot"

backup_delete_after_days                 = 35
s3_noncurrent_version_expiration_days    = 90
s3_abort_incomplete_multipart_upload_days = 7
create_kms_key                            = false

tags = {
  Application = "Anastasis"
  Environment = "production"
  ManagedBy   = "terraform"
}
```

Then run:

```bash
terraform -chdir=infra/aws/backup-dr init
terraform -chdir=infra/aws/backup-dr plan -var-file=/path/to/production.tfvars
terraform -chdir=infra/aws/backup-dr apply -var-file=/path/to/production.tfvars
```

After apply, copy the `backup_dr_environment_variables` output into the matching GitHub Environment variables used by `.github/workflows/backup-dr-evidence.yml`.

If the AWS account already has a GitHub Actions OIDC provider, set:

```hcl
create_github_oidc_provider = false
github_oidc_provider_arn    = "arn:aws:iam::123456789012:oidc-provider/token.actions.githubusercontent.com"
```

## Safety Notes

- Review current S3 bucket versioning, encryption, and lifecycle settings before first apply.
- If the bucket already has lifecycle rules, merge them into this module or import the existing configuration to avoid accidental replacement.
- If the AWS account already has a GitHub Actions OIDC provider, do not create another one.
- If `create_kms_key=true` or `s3_kms_key_arn` is set, confirm the backend runtime role can use that KMS key before applying S3 bucket encryption changes.
- AWS Backup for S3 requires bucket versioning. This module enables versioning before creating lifecycle configuration, and the backup selection points AWS Backup at the bucket ARN.
- Run `scripts/dr/generate_backup_dr_evidence.sh` after apply and archive the generated report in the operational evidence store.
