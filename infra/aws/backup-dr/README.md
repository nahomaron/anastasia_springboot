# Backup/DR Infrastructure

This Terraform module manages repository-owned Backup/DR controls for existing Anastasia AWS data stores.

It intentionally does not create or recreate the application RDS database or S3 assets bucket. Those resources must already exist, and operators should import or review any pre-existing bucket configuration before applying this module.

## Managed Controls

- S3 bucket versioning for the backend assets bucket.
- S3 default server-side encryption using either AES256 or a provided KMS key.
- S3 lifecycle retention for noncurrent object versions.
- AWS Backup vault.
- AWS Backup plan with daily schedule and retention lifecycle.
- AWS Backup selection for the existing RDS resource and assets bucket.
- IAM role used by AWS Backup, including the S3-specific AWS Backup managed policies required for S3 backup and restore.

## Not Managed

- RDS instance creation.
- RDS storage encryption setting for an existing database.
- RDS backup retention setting on the database itself.
- S3 object lock or cross-region replication.
- GitHub OIDC evidence role creation.

RDS encryption and native RDS backup retention should be configured on the database resource itself. Use `scripts/dr/check_rds_backup_controls.sh` and the `Backup DR Evidence` workflow to verify those controls until the database resource is also managed by IaC.

## Example

Create an environment-specific `.tfvars` file outside source control or from a secure deployment system:

```hcl
aws_region              = "us-east-2"
environment             = "production"
rds_instance_identifier = "anastasis-production"
rds_resource_arn        = "arn:aws:rds:us-east-2:123456789012:db:anastasis-production"
s3_bucket_name          = "anastasis-production-assets"

backup_delete_after_days                 = 35
s3_noncurrent_version_expiration_days    = 90
s3_abort_incomplete_multipart_upload_days = 7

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

## Safety Notes

- Review current S3 bucket versioning, encryption, and lifecycle settings before first apply.
- If the bucket already has lifecycle rules, merge them into this module or import the existing configuration to avoid accidental replacement.
- AWS Backup for S3 requires bucket versioning. This module enables versioning before creating lifecycle configuration, and the backup selection points AWS Backup at the bucket ARN.
- Run `scripts/dr/generate_backup_dr_evidence.sh` after apply and archive the generated report in the operational evidence store.
