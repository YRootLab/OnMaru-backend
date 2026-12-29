#!/usr/bin/env bash
# Leave existing runner caches untouched. Later steps may reuse files from this job only.
set -euo pipefail
root=$(mktemp -d "${RUNNER_TEMP:?}/onmaru-cold.XXXXXXXX")
{
  echo "GRADLE_USER_HOME=$root/gradle"
  echo "PIP_CACHE_DIR=$root/pip"
  echo "UV_CACHE_DIR=$root/uv"
  echo "npm_config_cache=$root/npm"
} >> "${GITHUB_ENV:?}"
if [[ -n "${CI_LANE:-}" || "${GITHUB_JOB:-}" == database ]]; then
  test ! -d .gradle
  test ! -d build-logic/.gradle
  docker image ls --format '{{.Repository}}:{{.Tag}}' > "$root/images.txt"
  if grep -E '^(postgis/postgis|testcontainers/ryuk|redis):' "$root/images.txt"; then
    echo 'Preloaded test images detected. Cannot certify cold run.' >&2
    exit 1
  fi
fi
echo "New project cache directories for ${GITHUB_JOB:-local}"
