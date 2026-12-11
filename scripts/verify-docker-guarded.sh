#!/usr/bin/env bash
# Owner-run entry point. The existing daemon is inventoried read-only.
set -Eeuo pipefail
umask 077
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
worktree=$(pwd -P)

fail() { printf 'Guard failed: %s\n' "$*" >&2; exit 1; }
(( EUID != 0 )) || fail 'run as the logged-in user, not with sudo'
mode=full
if [[ $# == 1 && $1 == --preflight-only ]]; then mode=preflight
elif (( $# )); then fail 'usage: verify-docker-guarded.sh [--preflight-only]'; fi
for tool in docker dockerd-rootless.sh rootlesskit newuidmap newgidmap slirp4netns git setsid systemctl timeout findmnt lsns sha256sum tee mkfifo flock; do
  command -v "$tool" >/dev/null || fail "missing prerequisite: $tool"
done

uid=$(id -u)
runtime=/run/user/$uid
[[ ${XDG_RUNTIME_DIR:-} == "$runtime" &&
   ${DBUS_SESSION_BUS_ADDRESS:-} == "unix:path=$runtime/bus" &&
   "$(realpath -- "$runtime")" == "$runtime" &&
   "$(stat -c '%u:%a' "$runtime")" == "$uid:700" &&
   -S "$runtime/bus" && ! -L "$runtime/bus" &&
   "$(stat -c '%u' "$runtime/bus")" == "$uid" &&
   "$(stat -fc %T /sys/fs/cgroup)" == cgroup2fs ]] || fail 'requires the active local systemd session and cgroup v2'
timeout 5 systemctl --user show-environment >/dev/null || fail 'user systemd is unavailable'
[[ "$(timeout 5 systemctl show "user@$uid.service" -p Delegate --value)" == yes ]] ||
  fail 'systemd user service has no cgroup delegation'

# Serialize guarded runs for this user without changing Docker's active context.
exec {lock_fd}<"$runtime"
flock -n "$lock_fd" || fail 'another guarded run holds the session lock'

storage=${CLEARSHELF_QA_DATA_PARENT:-$HOME/.csqa}
[[ "$storage" =~ ^/[a-zA-Z0-9_./-]+$ && "$(realpath -m -- "$storage")" == "$storage" ]] ||
  fail 'invalid persistent scratch parent'
evidence_parent=$HOME/OCI/phase7-evidence
mkdir -p -- "$evidence_parent"
evidence=$(mktemp -d "$evidence_parent/item-3.1-rerun.XXXXXXXX")
printf 'Evidence: %s\n' "$evidence"

cat > "$evidence/expected.sha256" <<'SUMS'
658bcd03c58b00521fad7d7b358c111396ac9111f370c660192d4b5785af4193  scripts/verify-docker.sh
0eb89fc44939ee9a23ac66d3bfee114f3b4c2c526409c7d778ca703e91e9ef26  scripts/verify-docker-fixtures.sh
4cd34177082e908eae1093c944cd6dd29508b366bebe9a12a261c40018f216a6  scripts/verify-backend.Dockerfile
e67d14d5b2daa7119ee45b534f93d300c14e750e88f5eb682ae8a52b4c3ecd5e  scripts/verify-frontend.Dockerfile
SUMS
integrity() {
  local directory=$1
  local file
  while read -r _ file; do
    [[ -f "$directory/$file" && ! -L "$directory/$file" ]] || return 1
  done < "$evidence/expected.sha256"
  (cd -- "$directory" && sha256sum --check --strict "$evidence/expected.sha256")
}
inventory=(timeout 30 env -u DOCKER_CONTEXT -u DOCKER_HOST -u DOCKER_TLS -u DOCKER_TLS_VERIFY -u DOCKER_CERT_PATH docker --host unix:///var/run/docker.sock)
scratch_snapshot() {
  local path
  for path in "$storage"/csverify.* "$runtime"/csq.*; do
    if [[ -e "$path" || -L "$path" ]]; then printf '%s\n' "$path"; fi
  done | LC_ALL=C sort
}
docker_snapshot() {
  local ids id
  printf '[context]\n'
  timeout 10 env -u DOCKER_CONTEXT -u DOCKER_HOST docker context show || return
  printf '[containers]\n'
  ids=$("${inventory[@]}" ps -aq --no-trunc | LC_ALL=C sort) || return
  while IFS= read -r id; do
    [[ -n "$id" ]] || continue
    "${inventory[@]}" inspect --type container --format '{{.Id}} {{.State.Status}} {{.State.StartedAt}} {{.RestartCount}} {{if .State.Health}}{{.State.Health.Status}}{{end}}' "$id" || return
  done <<< "$ids"
  printf '[images]\n'
  "${inventory[@]}" image ls -q --no-trunc | LC_ALL=C sort -u || return
  printf '[volumes]\n'
  "${inventory[@]}" volume ls -q | LC_ALL=C sort || return
  printf '[networks]\n'
  "${inventory[@]}" network ls -q --no-trunc | LC_ALL=C sort
}

frozen=$evidence/frozen
mkdir -p -- "$frozen/scripts"
integrity "$worktree" > "$evidence/worktree-before.log" 2>&1 || fail 'reviewed input checksums do not match'
while read -r _ file; do
  cp -P -- "$file" "$frozen/$file"
done < "$evidence/expected.sha256"
integrity "$frozen" > "$evidence/integrity-before.log" 2>&1 || fail 'reviewed inputs changed during snapshot'
scratch_snapshot > "$evidence/scratch-before.txt"
[[ ! -s "$evidence/scratch-before.txt" ]] || fail 'prior scratch/control residues exist; review the inventory without deleting them'
docker_snapshot > "$evidence/docker-before.txt" 2> "$evidence/docker-before.err" || fail 'cannot capture the baseline Docker inventory'

# Wait for verifier and logger independently so a logging error cannot replace
# the verifier's exit code. Forward interrupts and allow verifier cleanup.
fifo=$evidence/verify.pipe
mkfifo -- "$fifo"
signal=0
verifier_pid=
forward_signal() {
  signal=$1
  if [[ -n "$verifier_pid" ]]; then kill -TERM "$verifier_pid" 2>/dev/null || true; fi
}
trap 'forward_signal 130' INT
trap 'forward_signal 143' TERM
tee -i "$evidence/verify.log" < "$fifo" &
logger_pid=$!
CLEARSHELF_QA_SOURCE_ROOT="$worktree" CLEARSHELF_QA_INPUT_MANIFEST="$evidence/source.sha256" \
  bash "$frozen/scripts/verify-docker.sh" "$@" > "$fifo" 2>&1 &
verifier_pid=$!
if (( signal )); then kill -TERM "$verifier_pid" 2>/dev/null || true; fi
verifier_rc=0
wait "$verifier_pid" || verifier_rc=$?
if (( signal && verifier_rc >= 128 )); then
  resumed_rc=0
  wait "$verifier_pid" || resumed_rc=$?
  if (( resumed_rc != 127 )); then verifier_rc=$resumed_rc; fi
fi
verifier_pid=
trap '' INT TERM
logger_rc=0
wait "$logger_pid" || logger_rc=$?
unlink -- "$fifo"

integrity_rc=0
integrity "$frozen" > "$evidence/integrity-after.log" 2>&1 || integrity_rc=$?
worktree_rc=0
integrity "$worktree" > "$evidence/worktree-after.log" 2>&1 || worktree_rc=$?
if [[ -f "$evidence/source.sha256" ]]; then
  (cd -- "$worktree" && sha256sum --check --strict "$evidence/source.sha256") \
    > "$evidence/source-worktree-after.log" 2>&1 || worktree_rc=1
fi
docker_rc=0
if docker_snapshot > "$evidence/docker-after.txt" 2> "$evidence/docker-after.err"; then
  diff -u "$evidence/docker-before.txt" "$evidence/docker-after.txt" > "$evidence/docker.diff" || docker_rc=$?
else
  docker_rc=2
fi
scratch_rc=0
if scratch_snapshot > "$evidence/scratch-after.txt"; then
  diff -u "$evidence/scratch-before.txt" "$evidence/scratch-after.txt" > "$evidence/scratch.diff" || scratch_rc=$?
else
  scratch_rc=2
fi

rc=$verifier_rc
if (( rc == 0 )); then
  if (( signal )); then rc=$signal
  elif (( logger_rc )); then rc=$logger_rc
  elif (( integrity_rc || docker_rc || scratch_rc )); then rc=1
  fi
fi
result=PASS
if (( rc )); then result=FAIL; fi
printf 'Result: %s\nMode: %s\nVerifier: %s\nLog capture: %s\nFrozen integrity: %s\nWorktree drift (informational): %s\nDocker reconciliation: %s\nScratch reconciliation: %s\nSignal: %s\nFinal exit: %s\nEvidence: %s\n' \
  "$result" "$mode" "$verifier_rc" "$logger_rc" "$integrity_rc" "$worktree_rc" "$docker_rc" "$scratch_rc" "$signal" "$rc" "$evidence" |
  tee "$evidence/summary.txt" || { if (( rc == 0 )); then rc=1; fi; }
exit "$rc"
