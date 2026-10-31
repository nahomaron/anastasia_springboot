#!/usr/bin/env bash
set -euo pipefail

usage() {
  echo "Usage: $0 <deploy|rollback|diagnostics> <staging|production> [image-ref git-sha]" >&2
  exit 2
}

ACTION="${1:-}"
TARGET_ENV="${2:-}"
IMAGE_REF="${3:-}"
GIT_SHA="${4:-}"

case "${ACTION}" in
  deploy|rollback|diagnostics) ;;
  *) usage ;;
esac

case "${TARGET_ENV}" in
  staging|production) ;;
  *) usage ;;
esac

if [[ "${ACTION}" == "deploy" && ( -z "${IMAGE_REF}" || -z "${GIT_SHA}" ) ]]; then
  usage
fi
if [[ "${ACTION}" == "deploy" ]]; then
  [[ "${IMAGE_REF}" =~ ^ghcr\.io/nahomaron/anastasia-backend@sha256:[0-9a-f]{64}$ ]] || {
    echo "Deployment requires the expected public GHCR repository and an immutable SHA-256 digest." >&2
    exit 1
  }
  [[ "${GIT_SHA}" =~ ^[0-9a-f]{40}$ ]] || {
    echo "Deployment requires a full lowercase Git commit SHA." >&2
    exit 1
  }
fi

AWS_REGION="${AWS_REGION:-us-east-2}"
DIAGNOSTICS_DIR="${DIAGNOSTICS_DIR:-diagnostics}"
mkdir -p "${DIAGNOSTICS_DIR}"

read -r -a INSTANCE_IDS <<< "$(aws ec2 describe-instances \
  --region "${AWS_REGION}" \
  --filters \
    "Name=tag:Application,Values=Anastasis" \
    "Name=tag:Environment,Values=${TARGET_ENV}" \
    "Name=instance-state-name,Values=running" \
  --query 'Reservations[].Instances[].InstanceId' \
  --output text)"

if [[ "${#INSTANCE_IDS[@]}" -ne 1 ]]; then
  echo "Expected exactly one running Anastasis ${TARGET_ENV} instance; found ${#INSTANCE_IDS[@]}." >&2
  exit 1
fi

INSTANCE_ID="${INSTANCE_IDS[0]}"
REMOTE_COMMAND="sudo /usr/local/sbin/anastasis-backend-deploy ${ACTION} ${TARGET_ENV}"
if [[ "${ACTION}" == "deploy" ]]; then
  REMOTE_COMMAND+=" ${IMAGE_REF} ${GIT_SHA}"
fi

COMMAND_ID="$(aws ssm send-command \
  --region "${AWS_REGION}" \
  --instance-ids "${INSTANCE_ID}" \
  --document-name AWS-RunShellScript \
  --comment "Anastasis ${TARGET_ENV} ${ACTION} from GitHub run ${GITHUB_RUN_ID:-local}" \
  --parameters "commands=[\"${REMOTE_COMMAND}\"]" \
  --cloud-watch-output-config "CloudWatchOutputEnabled=true,CloudWatchLogGroupName=/anastasis/${TARGET_ENV}/ssm-run-command" \
  --query 'Command.CommandId' \
  --output text)"

echo "SSM command ${COMMAND_ID} sent to ${INSTANCE_ID}."
if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
  echo "command_id=${COMMAND_ID}" >> "${GITHUB_OUTPUT}"
  echo "instance_id=${INSTANCE_ID}" >> "${GITHUB_OUTPUT}"
fi

STATUS="Pending"
for _ in $(seq 1 120); do
  STATUS="$(aws ssm get-command-invocation \
    --region "${AWS_REGION}" \
    --command-id "${COMMAND_ID}" \
    --instance-id "${INSTANCE_ID}" \
    --query 'Status' \
    --output text 2>/dev/null || true)"
  case "${STATUS}" in
    Success|Cancelled|TimedOut|Failed|Cancelling) break ;;
  esac
  sleep 5
done

aws ssm get-command-invocation \
  --region "${AWS_REGION}" \
  --command-id "${COMMAND_ID}" \
  --instance-id "${INSTANCE_ID}" \
  --query 'StandardOutputContent' \
  --output text > "${DIAGNOSTICS_DIR}/ssm-${ACTION}-stdout.txt" || true
aws ssm get-command-invocation \
  --region "${AWS_REGION}" \
  --command-id "${COMMAND_ID}" \
  --instance-id "${INSTANCE_ID}" \
  --query 'StandardErrorContent' \
  --output text > "${DIAGNOSTICS_DIR}/ssm-${ACTION}-stderr.txt" || true

if [[ "${STATUS}" != "Success" ]]; then
  echo "SSM command ${COMMAND_ID} finished with status ${STATUS}." >&2
  sed -n '1,200p' "${DIAGNOSTICS_DIR}/ssm-${ACTION}-stderr.txt" >&2 || true
  exit 1
fi

echo "SSM command ${COMMAND_ID} completed successfully."
