#!/usr/bin/env bash
set -euo pipefail
umask 077

usage() {
  echo "Usage: $0 <deploy|rollback|diagnostics> <staging|production> [image-ref git-sha]" >&2
  exit 2
}

ACTION="${1:-}"
TARGET_ENV="${2:-}"
IMAGE_REF="${3:-}"
GIT_SHA="${4:-}"

case "${TARGET_ENV}" in
  staging)
    REMOTE_ROOT=/opt/anastasis-staging
    COMPOSE_PROJECT_NAME=anastasis-staging
    BACKEND_HOST_PORT=8081
    ;;
  production)
    REMOTE_ROOT=/opt/anastasis-production
    COMPOSE_PROJECT_NAME=anastasis-production
    BACKEND_HOST_PORT=8080
    ;;
  *) usage ;;
esac

case "${ACTION}" in
  deploy|rollback|diagnostics) ;;
  *) usage ;;
esac

PARAMETER_ROOT="/anastasis/${TARGET_ENV}"
RUNTIME_PATH="${PARAMETER_ROOT}/runtime/"
REPOSITORY_RAW_URL="https://raw.githubusercontent.com/nahomaron/anastasia_springboot"

mkdir -p "${REMOTE_ROOT}/releases" "${REMOTE_ROOT}/diagnostics"

render_runtime_environment() {
  local destination="${REMOTE_ROOT}/.env.${TARGET_ENV}"
  local temporary
  temporary="$(mktemp "${REMOTE_ROOT}/.env.${TARGET_ENV}.XXXXXX")"

  aws ssm get-parameters-by-path \
    --path "${RUNTIME_PATH}" \
    --recursive \
    --with-decryption \
    --query 'Parameters[].[Name,Value]' \
    --output text |
    while IFS=$'\t' read -r parameter_name parameter_value; do
      key="${parameter_name##*/}"
      if [[ ! "${key}" =~ ^[A-Z][A-Z0-9_]*$ ]]; then
        echo "Invalid runtime parameter leaf name: ${key}" >&2
        exit 1
      fi
      if [[ "${parameter_value}" == *$'\n'* || "${parameter_value}" == *$'\r'* ]]; then
        echo "Runtime parameter ${parameter_name} contains a newline and cannot be rendered safely." >&2
        exit 1
      fi
      printf '%s=%s\n' "${key}" "${parameter_value}"
    done > "${temporary}"

  printf 'BACKEND_HOST_PORT=%s\n' "${BACKEND_HOST_PORT}" >> "${temporary}"

  chmod 600 "${temporary}"
  mv "${temporary}" "${destination}"

  for required in DB_HOST DB_NAME DB_USER DB_PASSWORD AWS_REGION AWS_S3_BUCKET; do
    if ! grep -q "^${required}=" "${destination}"; then
      echo "Required runtime parameter ${required} is missing." >&2
      exit 1
    fi
  done

  if grep -q '=PENDING_MANUAL_CONFIGURATION$' "${destination}"; then
    echo "One or more runtime parameters still contain the bootstrap sentinel." >&2
    exit 1
  fi
}

download_release_bundle() {
  local release_dir="${REMOTE_ROOT}/releases/${GIT_SHA}"
  mkdir -p "${release_dir}"
  curl --fail --silent --show-error --location \
    "${REPOSITORY_RAW_URL}/${GIT_SHA}/compose.yaml" \
    --output "${release_dir}/compose.yaml"
  curl --fail --silent --show-error --location \
    "${REPOSITORY_RAW_URL}/${GIT_SHA}/docker-compose.${TARGET_ENV}.yml" \
    --output "${release_dir}/docker-compose.${TARGET_ENV}.yml"
  printf '%s' "${release_dir}"
}

compose_for_release() {
  local release_env="$1"
  local source_env="$2"
  local release_sha release_dir
  release_sha="$(sed -n 's/^GIT_SHA=//p' "${release_env}")"
  release_dir="${REMOTE_ROOT}/releases/${release_sha}"
  test -f "${release_dir}/compose.yaml"
  test -f "${release_dir}/docker-compose.${TARGET_ENV}.yml"
  ln -sfn "${source_env}" "${release_dir}/.env.${TARGET_ENV}"

  docker compose -p "${COMPOSE_PROJECT_NAME}" \
    --env-file "${release_env}" \
    --env-file "${source_env}" \
    -f "${release_dir}/compose.yaml" \
    -f "${release_dir}/docker-compose.${TARGET_ENV}.yml" \
    up -d --no-deps backend
}

health_check() {
  local attempts=0
  until curl --fail --silent --show-error \
    "http://127.0.0.1:${BACKEND_HOST_PORT}/actuator/health" \
    --output "${REMOTE_ROOT}/diagnostics/health.json"; do
    attempts=$((attempts + 1))
    if [[ "${attempts}" -ge 30 ]]; then
      return 1
    fi
    sleep 5
  done
}

case "${ACTION}" in
  deploy)
    [[ -n "${IMAGE_REF}" && -n "${GIT_SHA}" ]] || usage
    [[ "${IMAGE_REF}" =~ ^ghcr\.io/nahomaron/anastasia-backend@sha256:[0-9a-f]{64}$ ]] || {
      echo "Deployment requires an immutable public Anastasis GHCR digest." >&2
      exit 1
    }
    [[ "${GIT_SHA}" =~ ^[0-9a-f]{40}$ ]] || {
      echo "Deployment requires a full Git commit SHA." >&2
      exit 1
    }

    render_runtime_environment
    release_dir="$(download_release_bundle)"
    if [[ -f "${REMOTE_ROOT}/releases/current.env" ]]; then
      cp "${REMOTE_ROOT}/releases/current.env" "${REMOTE_ROOT}/releases/previous.env"
    fi
    printf '%s\n' \
      "BACKEND_IMAGE=${IMAGE_REF}" \
      "GIT_SHA=${GIT_SHA}" \
      "DEPLOYED_AT=$(date -u +%Y-%m-%dT%H:%M:%SZ)" \
      > "${REMOTE_ROOT}/releases/current.env"

    docker pull "${IMAGE_REF}"
    compose_for_release \
      "${REMOTE_ROOT}/releases/current.env" \
      "${REMOTE_ROOT}/.env.${TARGET_ENV}"
    health_check
    echo "Deployed ${IMAGE_REF} from ${release_dir}."
    ;;

  rollback)
    test -f "${REMOTE_ROOT}/releases/previous.env"
    render_runtime_environment
    cp "${REMOTE_ROOT}/releases/previous.env" "${REMOTE_ROOT}/releases/current.env"
    rollback_image="$(sed -n 's/^BACKEND_IMAGE=//p' "${REMOTE_ROOT}/releases/current.env")"
    docker pull "${rollback_image}"
    compose_for_release \
      "${REMOTE_ROOT}/releases/current.env" \
      "${REMOTE_ROOT}/.env.${TARGET_ENV}"
    health_check
    echo "Rolled back to ${rollback_image}."
    ;;

  diagnostics)
    echo "Disk usage:"
    df -h /
    echo
    echo "Docker usage:"
    docker system df
    echo
    echo "Backend container:"
    docker ps --filter "name=${COMPOSE_PROJECT_NAME}-backend" --format 'table {{.Names}}\t{{.Image}}\t{{.Status}}'
    echo
    echo "Recent backend logs:"
    docker logs --tail 150 "${COMPOSE_PROJECT_NAME}-backend-1" 2>&1 || true
    ;;
esac
