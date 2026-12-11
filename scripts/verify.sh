#!/usr/bin/env bash

set -Eeuo pipefail

ROOT_DIR="$(CDPATH= cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd -P)"
BACKEND_DIR="$ROOT_DIR/backend/springreactdemo"
FRONTEND_DIR="$ROOT_DIR/frontend"
RUN_BACKEND=1
RUN_FRONTEND=1
RUN_E2E=0
RUN_UAT=0

usage() {
  cat <<'EOF'
Usage: scripts/verify.sh [--backend-only | --frontend-only] [--e2e] [--uat]
       bash scripts/verify-docker.sh (complete isolated rootless suite)

Runs backend verification, then frontend lint, typecheck, unit tests and build.
Use --e2e to add the standard Playwright suite after the frontend build.
Use --uat to add the persona-based UAT suite after the frontend build.
EOF
}

fail() {
  printf 'VERIFY FAILED: %s\n' "$*" >&2
  exit 1
}

run_step() {
  local label="$1"
  shift
  printf '\n==> %s\n' "$label"
  "$@" || fail "$label"
}

check_command() {
  command -v "$1" >/dev/null 2>&1 || fail "required command '$1' is missing"
}

check_http_service() {
  local label="$1"
  local url="$2"
  if ! curl --fail --silent --show-error --max-time 10 -o /dev/null "$url"; then
    fail "$label is unavailable at $url; start the service and retry"
  fi
}

for arg in "$@"; do
  case "$arg" in
    --backend-only)
      RUN_FRONTEND=0
      ;;
    --frontend-only)
      RUN_BACKEND=0
      ;;
    --e2e)
      RUN_E2E=1
      ;;
    --uat)
      RUN_UAT=1
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      usage >&2
      fail "unknown option '$arg'"
      ;;
  esac
done

if (( ! RUN_BACKEND && ! RUN_FRONTEND )); then
  fail '--backend-only and --frontend-only are mutually exclusive'
fi
if (( ! RUN_FRONTEND && (RUN_E2E || RUN_UAT) )); then
  fail '--e2e and --uat require the frontend stage'
fi

check_command bash

if (( RUN_BACKEND )); then
  [[ -x "$BACKEND_DIR/mvnw" ]] || fail "backend Maven wrapper is missing or not executable"
  run_step 'backend verify' bash -c "cd \"$BACKEND_DIR\" && ./mvnw clean verify"
fi

if (( RUN_FRONTEND )); then
  [[ -f "$FRONTEND_DIR/package.json" ]] || fail 'frontend package.json is missing'
  [[ -d "$FRONTEND_DIR/node_modules" ]] || fail "frontend dependencies are missing; run npm ci in $FRONTEND_DIR"
  check_command npm
  run_step 'frontend lint' bash -c "cd \"$FRONTEND_DIR\" && npm run lint"
  run_step 'frontend test typecheck' bash -c "cd \"$FRONTEND_DIR\" && npm run typecheck:test"
  run_step 'frontend E2E typecheck' bash -c "cd \"$FRONTEND_DIR\" && npm run typecheck:e2e"
  run_step 'frontend tests and coverage' bash -c "cd \"$FRONTEND_DIR\" && npm run test:coverage"
  run_step 'frontend build' bash -c "cd \"$FRONTEND_DIR\" && npm run build"
fi

if (( RUN_E2E )); then
  [[ -n "${DEV_ADMIN_PASSWORD:-}" ]] || fail 'DEV_ADMIN_PASSWORD is missing; export it without reading .env'
  [[ -n "${DEV_USER_PASSWORD:-}" ]] || fail 'DEV_USER_PASSWORD is missing; export it without reading .env'
  check_command curl
  check_http_service 'frontend service' 'http://localhost:5173/'
  check_http_service 'backend service' 'http://localhost:8080/actuator/health'
  run_step 'frontend E2E tests' bash -c "cd \"$FRONTEND_DIR\" && npm run test:e2e"
fi

if (( RUN_UAT )); then
  [[ -n "${DEV_ADMIN_PASSWORD:-}" ]] || fail 'DEV_ADMIN_PASSWORD is missing; export it without reading .env'
  [[ -n "${DEV_USER_PASSWORD:-}" ]] || fail 'DEV_USER_PASSWORD is missing; export it without reading .env'
  check_command curl
  check_http_service 'frontend service' 'http://localhost:5173/'
  check_http_service 'backend service' 'http://localhost:8080/actuator/health'
  run_step 'frontend UAT tests' bash -c "cd \"$FRONTEND_DIR\" && npm run test:uat"
fi

printf '\nVERIFY PASSED\n'
