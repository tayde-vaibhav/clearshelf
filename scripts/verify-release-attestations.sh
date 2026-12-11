#!/usr/bin/env bash
set -euo pipefail

check_cli() {
  local version help flag
  version=$(gh --version)
  if ! [[ $version =~ ^gh\ version\ (0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})([[:space:]]|$) ]] ||
    (( BASH_REMATCH[1] < 2 || (BASH_REMATCH[1] == 2 && BASH_REMATCH[2] < 102) )); then
    echo 'GitHub CLI v2.102.0 or newer (stable) is required.' >&2
    exit 1
  fi

  help=$(gh attestation verify --help)
  for flag in --repo --signer-workflow --source-digest --source-ref --predicate-type --deny-self-hosted-runners; do
    if ! grep -Eq -- "(^|[[:space:],])${flag}(\[=true\|false\])?([[:space:]=,]|$)" <<< "$help"; then
      echo "Required gh flag missing: $flag" >&2
      exit 1
    fi
  done
}

if [[ $# == 1 && $1 == --check-cli ]]; then
  check_cli
  exit 0
fi

[[ $# == 2 ]]
image=$1
commit=$2
[[ $image =~ ^ghcr\.io/tayde-vaibhav/clearshelf-(backend|frontend)@sha256:[0-9a-f]{64}$ ]]
[[ $commit =~ ^[0-9a-f]{40}$ ]]
check_cli
for predicate in https://slsa.dev/provenance/v1 https://spdx.dev/Document; do
  gh attestation verify "oci://$image" \
    --repo tayde-vaibhav/clearshelf \
    --signer-workflow tayde-vaibhav/clearshelf/.github/workflows/publish-release.yml \
    --source-digest "$commit" --source-ref refs/heads/main \
    --predicate-type "$predicate" --deny-self-hosted-runners
done
