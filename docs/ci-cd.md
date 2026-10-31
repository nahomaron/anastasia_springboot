# Backend CI/CD and AWS Deployment Runbook

Status: application/workflow implementation only. The required AWS roles, EC2 host, SSM parameters, log groups, and infrastructure do not exist yet and no deployment has been run.

## Release flow

1. CI and Security validate a staging commit.
2. `build-image.yml` builds one immutable GHCR manifest for `linux/amd64` and `linux/arm64`.
3. A native `ubuntu-24.04-arm` runner pulls the public manifest and verifies the ARM64 architecture, JVM, and application JAR.
4. A successful Build Image workflow triggers `deploy-staging.yml`.
5. Staging assumes its AWS deploy role through GitHub OIDC and deploys the exact digest through SSM Run Command.
6. K6 validates the staged commit.
7. `promote-production.yml` is manual, uses the protected production GitHub environment, verifies staging/K6 gates, and deploys the same digest through the production SSM role.
8. `rollback.yml` is manual and restores the previously recorded immutable digest through SSM.

The backend package `ghcr.io/nahomaron/anastasia-backend` was verified as anonymously pullable on 2026-10-30. EC2 therefore does not receive a GitHub PAT. Publishing still uses the workflow `GITHUB_TOKEN`.

## Why the image workflow changed

The old workflow produced only an AMD64 image because no platforms were declared. The new build:

- enables QEMU for cross-build support;
- publishes `linux/amd64,linux/arm64` under one digest;
- records both platforms in `release-manifest.json`;
- validates the ARM variant on native ARM hardware before the overall workflow can succeed.

Terraform must continue selecting an AMD64 instance until this workflow succeeds in GitHub. After a successful native ARM run, Graviton (`t4g`) can be selected deliberately; a failed ARM gate cannot implicitly change production architecture.

The repository `.dockerignore` prevents ignored environment files, keys, local AWS material, build output, and documentation from entering the Docker build context.

## Why SSM Run Command replaces SSH

The previous workflows required a public SSH port, target hostname, SSH private key, host-key fingerprint, SCP uploads, and a complete secret-bearing `APP_ENV_FILE` in GitHub. The new model removes all of them.

GitHub now sends only:

- deployment action (`deploy`, `rollback`, or `diagnostics`);
- target environment;
- immutable public GHCR digest;
- full Git commit SHA.

Secrets never appear in the Run Command parameters. The instance uses its own IAM role to retrieve runtime configuration and the RDS-managed credential.

### Workflow-side helper

[`scripts/ssm_run_command.sh`](../scripts/ssm_run_command.sh):

- resolves exactly one running EC2 instance tagged `Application=Anastasis` and `Environment=<environment>`;
- submits `AWS-RunShellScript` through SSM;
- sends command output to `/anastasis/<environment>/ssm-run-command` in CloudWatch Logs;
- polls the exact instance/command until completion;
- stores stdout/stderr as GitHub diagnostic artifacts;
- fails closed when zero or multiple instances match.

### Host-side helper

[`scripts/ssm_host_deploy.sh`](../scripts/ssm_host_deploy.sh) is installed by Terraform/cloud-init as `/usr/local/sbin/anastasis-backend-deploy`. It:

- accepts only `staging` or `production` and a digest from the public Anastasis GHCR package;
- renders a root-only environment file from `/anastasis/<environment>/runtime/*`;
- reads a dedicated least-privilege application database login from environment-scoped SSM SecureStrings;
- downloads Compose definitions from the exact Git commit in the public backend repository;
- pulls and starts the immutable image;
- binds the container to host loopback so only Nginx is public;
- checks the local actuator endpoint;
- retains `current.env` and `previous.env` release metadata for rollback;
- emits diagnostics without printing the runtime environment file.

## AWS prerequisites Terraform must create

The workflows intentionally fail until Terraform supplies:

- an SSM-managed EC2 instance with tags `Application=Anastasis` and `Environment=staging|production`;
- the host helper at `/usr/local/sbin/anastasis-backend-deploy`, owned by root and not writable by the application user;
- Docker, Compose, AWS CLI v2, and `curl`;
- CloudWatch log groups `/anastasis/<environment>/ssm-run-command`;
- an instance profile that can read only its environment parameter path and RDS secret;
- an environment-specific GitHub OIDC deploy role;
- SSM agent connectivity over outbound HTTPS;
- Nginx/origin TLS configuration and a loopback backend port.

The GitHub deploy role needs narrowly scoped permissions for:

- `ec2:DescribeInstances`;
- `ssm:SendCommand` on the AWS-managed Run Shell Script document and the tagged target instance;
- `ssm:GetCommandInvocation` and `ssm:ListCommandInvocations` for submitted commands.

It does not need SSM parameter values, Secrets Manager values, S3 data, SSH, or general EC2 mutation permissions.

The EC2 instance role needs:

- Systems Manager managed-instance permissions;
- `ssm:GetParameter`/`ssm:GetParametersByPath` only below its environment path;
- `kms:Decrypt` only when the SSM SecureString key requires it;
- environment bucket object permissions;
- SES sending from the approved environment identity;
- CloudWatch log/metric publishing required by the host configuration.

## GitHub environment configuration

Staging and production environments each require non-secret variables:

- `AWS_REGION=us-east-2`
- `AWS_DEPLOY_ROLE_ARN=<environment-specific OIDC role ARN>`
- `PUBLIC_BASE_URL=https://staging-api.anastasisapp.com` or `https://api.anastasisapp.com`

Production smoke checks retain `SMOKE_EMAIL` and `SMOKE_PASSWORD` as protected GitHub environment secrets. Production requires reviewers. There are no `DEPLOY_HOST`, `DEPLOY_USER`, `DEPLOY_SSH_KEY`, `DEPLOY_HOST_KEY_FINGERPRINT`, `DEPLOY_PORT`, `APP_ENV_FILE`, AWS access-key, or GHCR PAT secrets.

OIDC trust must restrict the backend deployment roles to this repository and the exact GitHub environment subject. Production trust must not include staging or arbitrary branches.

## Runtime parameter contract

Runtime parameters use one SSM parameter per environment variable:

```text
/anastasis/staging/runtime/DB_HOST
/anastasis/staging/runtime/DB_NAME
/anastasis/staging/runtime/DB_USER
/anastasis/staging/runtime/DB_PASSWORD
/anastasis/staging/runtime/AWS_REGION
/anastasis/staging/runtime/AWS_S3_BUCKET
/anastasis/staging/runtime/ANASTASIA_JWT_CURRENT_SECRET
...
```

Parameter leaf names must match `^[A-Z][A-Z0-9_]*$`; the host helper rejects unsafe names, multiline values, and any unresolved `PENDING_MANUAL_CONFIGURATION` sentinel. Non-secrets use `String`; runtime secrets use `SecureString`.

`DB_USER` and `DB_PASSWORD` identify a dedicated application role, not the RDS master user. The RDS-managed master secret is limited to an approved database bootstrap/rotation procedure that creates or rotates this role. Terraform owns the SSM parameter metadata but never receives the real password; GitHub receives neither credential.

## SES API configuration

Mail is sent with the AWS SDK SES v2 API through the instance role. SMTP host/user/password variables are obsolete.

Relevant variables:

- `APP_EMAIL_FROM_NAME=Anastasis`
- `APP_EMAIL_FROM_ADDRESS=noreply@anastasisapp.com` in production
- `NOTIFICATION_EMAIL_ENABLED=true|false`
- `NOTIFICATION_EMAIL_RECIPIENT_ALLOWLIST=address1,address2` in non-production when email is enabled
- `SES_SNS_TOPIC_ARNS=<exact environment feedback topic ARNs>`

Dev and staging default to email disabled. Startup validation rejects enabled dev/staging email without a recipient allowlist. Production may use an empty allowlist after SES production access is approved.

## Asset delivery contract

New S3 uploads are private by default:

- upload-intent responses contain no durable/direct object URL;
- finalization verifies object key, media type, and size;
- an authorized read generates a five-minute presigned GET URL;
- signed URLs are not cached;
- self, shared-group relationship, or explicit staff/admin permissions are evaluated server-side.

This is the secure backend foundation, not the end of the migration. Before production, durable DTO/form fields must store an opaque asset reference rather than a URL. Parent response mappers must issue an authorized short-lived delivery URL, and Angular must stop reconstructing URLs from S3 keys/CDN bases or persisting expiring URLs. Public branding/event assets require a separate explicit-public prefix and policy. Membership-card objects remain private.

## Rollback and diagnostics

Rollback copies `previous.env` to `current.env`, pulls that immutable digest, starts it with the current runtime secrets/configuration, and performs a local health check. Database migrations must therefore remain backward compatible across one release; image rollback does not reverse Flyway migrations.

On failure, workflows request diagnostics through SSM and upload command stdout/stderr. They do not open SSH or copy secret-bearing host files. Production automatically attempts the previous image after a failed deployment/smoke check.

## Operational cautions

- The host helper is infrastructure bootstrap code. Changes require both backend review and Terraform/bootstrap rollout planning.
- A public GHCR visibility change will break anonymous pulls; fix visibility instead of adding a broad PAT by default.
- SSM command success proves the host action completed, not that Cloudflare/public traffic works; public health checks remain required.
- Do not run multiple application instances with the same environment tag until the workflow is deliberately redesigned for rolling deployment.
- Application deployment and Terraform apply remain separate authorities.
