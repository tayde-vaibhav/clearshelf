#!/usr/bin/env bash
set -euo pipefail

[[ $(uname -m) == aarch64 && ${RUNNER_ENVIRONMENT:-} == github-hosted ]]
scratch=$(mktemp -d)
compose=(docker compose --env-file /dev/null -p "release-smoke-$GITHUB_RUN_ID-$GITHUB_RUN_ATTEMPT"
  -f deploy/compose.prod.yml -f deploy/compose.local-test.yml)
cleanup() {
  local status=0
  "${compose[@]}" down --volumes --timeout 10 || status=$?
  rm -rf "$scratch"
  return "$status"
}
trap 'rm -rf "$scratch"' EXIT
for component in backend frontend; do
  mkdir "$scratch/$component"
  tar -xf "$component.tar" -C "$scratch/$component" image.tar
  docker load -i "$scratch/$component/image.tar"
done
export CLEARSHELF_BACKEND_IMAGE=candidate-backend:review CLEARSHELF_WEB_IMAGE=candidate-frontend:review
export CLEARSHELF_ORIGIN=https://catalogue.test CLEARSHELF_EDGE_NETWORK=release-smoke CLEARSHELF_EDGE_ALIAS=release-smoke
CLEARSHELF_DB_APP_PASSWORD=$(openssl rand -hex 32)
export CLEARSHELF_DB_APP_PASSWORD
CLEARSHELF_DB_ROOT_PASSWORD=$(openssl rand -hex 32)
export CLEARSHELF_DB_ROOT_PASSWORD
CLEARSHELF_JWT_SECRET=$(openssl rand -hex 32)
export CLEARSHELF_JWT_SECRET
trap cleanup EXIT
"${compose[@]}" up -d --no-build --wait --wait-timeout 180
binding=$("${compose[@]}" port web 3000)
[[ $binding =~ ^127\.0\.0\.1:[0-9]+$ ]]
curl --fail --silent --show-error --max-time 10 "http://$binding/login" >/dev/null
