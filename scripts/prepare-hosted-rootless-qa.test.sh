#!/usr/bin/env bash
# Offline fixtures for actual provisioning helpers. No sudo, network or Docker.
set -Eeuo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
source scripts/prepare-hosted-rootless-qa.sh
fixture=$(mktemp -d)
trap 'rm -rf -- "$fixture"' EXIT
count=0
expect() {
  local result=$1 label=$2 rc=0
  shift 2
  # A fresh shell with errexit avoids suppressing checks inside the target.
  set +e
  (set -e; "$@") >"$fixture/result" 2>&1
  rc=$?
  set -e
  if [[ $result == ok && $rc != 0 ]] ||
     [[ $result != ok && ( $rc == 0 || $(<"$fixture/result") != *"$result"* ) ]]; then
    printf 'FAIL: %s (exit %d)\n' "$label" "$rc"
    cat "$fixture/result"
    exit 1
  fi
  printf 'PASS: %s\n' "$label"
  count=$((count+1))
}

export GITHUB_ACTIONS=true RUNNER_ENVIRONMENT=github-hosted RUNNER_OS=Linux
export GITHUB_REPOSITORY=tayde-vaibhav/clearshelf
export GITHUB_SHA=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa
base=bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb
head=cccccccccccccccccccccccccccccccccccccccc
export GITHUB_EVENT_PATH=$fixture/event.json
git() {
  case "$1" in
    rev-parse) echo "${checkout:-$GITHUB_SHA}";;
    cat-file) printf 'tree d\nparent %s\nparent %s\n\nmessage\n' "${parent:-$base}" "$head";;
    *) return 99;;
  esac
}
export GITHUB_EVENT_NAME=push GITHUB_REF=refs/heads/main
printf '{"repository":{"full_name":"%s"},"ref":"%s","after":"%s","deleted":false}\n' \
  "$GITHUB_REPOSITORY" "$GITHUB_REF" "$GITHUB_SHA" > "$GITHUB_EVENT_PATH"
expect ok main-push validate_event
checkout=$base expect 'checkout SHA mismatch' wrong-checkout validate_event
GITHUB_REF=refs/heads/other expect 'requires main push' non-main validate_event
GITHUB_EVENT_NAME=workflow_dispatch expect 'unsupported GitHub event' unsupported-event validate_event
export GITHUB_EVENT_NAME=pull_request GITHUB_REF=refs/pull/12/merge APPROVED_PR_HEAD=$head
pr_payload() {
  jq -n --arg repo "$GITHUB_REPOSITORY" --arg base "$base" --arg head "$head" --arg headrepo "$1" '
    {repository:{full_name:$repo}, number:12, pull_request:{
      base:{ref:"main",repo:{full_name:$repo},sha:$base},
      head:{repo:{full_name:$headrepo},sha:$head}}}' > "$GITHUB_EVENT_PATH"
}
pr_payload "$GITHUB_REPOSITORY"
expect ok owner-approved-pr validate_event
APPROVED_PR_HEAD=$base expect 'PR head not owner-approved' changed-pr-head validate_event
APPROVED_PR_HEAD= expect 'missing exact owner-approved' unapproved-pr validate_event
parent=$head expect 'synthetic merge parents' wrong-merge-base validate_event
pr_payload fork/clearshelf
expect 'invalid PR metadata' fork validate_event

expect ok additive-package-plan validate_plan $'Inst uidmap (1 Ubuntu)\nInst docker-ce-rootless-extras (1 local)'
expect 'APT plan would' package-replacement validate_plan 'Inst docker-ce [1] (2 Docker)'
expect 'APT plan would' package-removal validate_plan 'Remv docker-ce [1]'
expect 'APT plan would' unrelated-install validate_plan 'Inst dbus-user-session (1 Ubuntu)'
uid=1001 user=runner
printf 'runner:100000:65536\n' > "$fixture/mapping"
expect ok valid-subordinate-mapping check_mappings "$fixture/mapping"
printf 'runner:100000:100\n' > "$fixture/mapping"
expect 'insufficient existing mapping' missing-subordinate-mapping check_mappings "$fixture/mapping"

runtime=$fixture/runtime
mkdir "$runtime"
realpath() { printf '%s\n' "${!#}"; }
stat() {
  case "$*" in
    '-fc %T /sys/fs/cgroup') echo cgroup2fs;;
    '-c %u:%a '*) echo "$uid:700";;
    '-c %u '*) echo "$uid";;
    *) return 99;;
  esac
}
# A real Unix socket is unnecessary: a missing one exercises the initial check.
expect 'invalid user session' missing-session check_session
printf 'memory pids\n' > "$fixture/controllers"
expect ok delegated-controllers check_controllers "$fixture/controllers"
printf 'pids\n' > "$fixture/controllers"
expect 'missing delegated controller: memory' missing-controller check_controllers "$fixture/controllers"

findmnt() { echo "${fs_type:-ext4}"; }
df() {
  if [[ $1 == -Pk ]]; then
    printf 'h\nfs 99999999 1 %s 1%% /\n' "${free_blocks:-13000000}"
  fi
}
expect ok sufficient-storage check_storage "$runtime"
free_blocks=1 expect 'less than 12 GiB' inadequate-storage check_storage "$runtime"
fs_type=tmpfs expect 'must be persistent' volatile-storage check_storage "$runtime"
timeout() {
  case "$*" in
    *rootlesskit*) [[ ${probe_ok:-yes} == yes ]];;
    *'curl '*) touch docker.asc;;
    *'apt-get update') [[ ${repo_ok:-yes} == yes ]];;
    *'apt-get download '*) [[ ${package_ok:-yes} == yes ]] && touch docker-ce-rootless-extras_fixture.deb;;
    *) return 99;;
  esac
}
expect ok namespace-probe probe_namespace
probe_ok=no expect 'namespace/network probe failed' namespace-probe-failed probe_namespace
gpg() { printf 'pub:::::::::\nfpr:::::::::%s:\n' "${key:-9DC858229FC7DD38854AE2D88D81803C0EBFCD88}"; }
dpkg-deb() {
  case "$*" in
    *' Package') echo docker-ce-rootless-extras;;
    *' Version') echo "${deb_version:-5:28.0.4-1~ubuntu.24.04~noble}";;
    *' Architecture') echo amd64;;
    '--control '*) mkdir control; if [[ ${hook:-no} == yes ]]; then touch control/postinst; fi;;
    *) return 99;;
  esac
}
archive_case() {
  mkdir "$fixture/download"
  download_extras "$fixture/download" '5:28.0.4-1~ubuntu.24.04~noble' amd64
}
run_archive() {
  expect "$1" "$2" archive_case
  mv "$fixture/download" "$fixture/$2"
}
run_archive ok matching-extras
key=wrong run_archive 'unexpected Docker signing key' wrong-key
repo_ok=no run_archive 'signed noble index unavailable' untrusted-repository
package_ok=no run_archive 'matching Docker rootless extras unavailable' package-unavailable
deb_version=bad run_archive 'wrong extras package identity' wrong-package
hook=yes run_archive 'unreviewed package hook' package-hook
printf 'Provisioning fixtures: %d/%d passed\n' "$count" "$count"
