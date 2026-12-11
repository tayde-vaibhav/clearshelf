#!/usr/bin/env bash
# No Docker daemon or host session required. The copied verifier uses a fake
# session path and shims; never run these substitutions on the real verifier.
set -euo pipefail
umask 077
fixture=$(mktemp -d)
trap 'rm -rf -- "$fixture"' EXIT
here=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)

test_source_freeze() (
  local_work=$fixture/source-freeze
  mkdir -p "$local_work"
  awk '/^snapshot_qa_sources\(\) \{/{copy=1} copy {print} copy && /^\}$/{exit}' \
    "$here/verify-docker.sh" > "$local_work/function.sh"
  # Source the exact function used before Docker startup; no daemon is started.
  source "$local_work/function.sh"
  fail() { printf '%s\n' "$*" >&2; exit 1; }
  freeze_case() (
    source_root=$1
    scratch=$2
    mkdir -p "$scratch"/{web,backend}
    snapshot_qa_sources
  )

  # Real worktree, real Git selection, no mocked paths.
  freeze_case "$(cd "$here/.." && pwd -P)" "$local_work/actual"
  for file in frontend/e2e/support/required-label.mjs frontend/e2e/support/required-label.d.mts \
    frontend/package-lock.json backend/springreactdemo/.mvn/wrapper/maven-wrapper.properties \
    backend/springreactdemo/src/test/resources/META-INF/spring.factories; do
    grep -Fq "  $file" "$local_work/actual/source.sha256"
  done

  source="$local_work/repo"
  mkdir -p "$source/frontend/e2e/support" "$source/elsewhere"
  printf 'export const fixture = true\n' > "$source/frontend/e2e/support/required-label.mjs"
  printf 'export declare const fixture: boolean\n' > "$source/frontend/e2e/support/required-label.d.mts"
  git() {
    printf '%s\0' frontend/e2e/support/form-label.ts frontend/e2e/support/required-label.mjs
    if [[ ${omit_declaration:-0} == 0 ]]; then printf '%s\0' frontend/e2e/support/required-label.d.mts; fi
  }
  freeze_case "$source" "$local_work/retired"
  if grep -q 'form-label.ts' "$local_work/retired/source.sha256"; then exit 1; fi

  rejects() {
    local scenario=$1 expected=$2 root=${3:-$source}
    if freeze_case "$root" "$local_work/$scenario" > "$local_work/$scenario.log" 2>&1; then
      printf 'unexpected source-freeze acceptance: %s\n' "$scenario" >&2
      return 1
    fi
    grep -Fxq "$expected" "$local_work/$scenario.log"
  }
  omit_declaration=1 rejects omitted-replacement 'missing replacement verification input: frontend/e2e/support/required-label.d.mts'
  mv "$source/frontend/e2e/support/required-label.d.mts" "$source/elsewhere/"
  rejects missing 'missing verification input: frontend/e2e/support/required-label.d.mts'
  ln -s ../../../elsewhere/required-label.d.mts "$source/frontend/e2e/support/required-label.d.mts"
  rejects symlink 'verification input is a symlink: frontend/e2e/support/required-label.d.mts'
  mv "$source/frontend/e2e/support" "$source/elsewhere/support"
  ln -s ../../elsewhere/support "$source/frontend/e2e/support"
  rejects parent-symlink 'verification input resolves through a symlink: frontend/e2e/support/form-label.ts'
  rejects invalid-path 'invalid verification input path: frontend/e2e/support/form-label.ts' "$source/."
  printf 'PASS: real source freeze plus retired, missing, omitted-replacement, symlink, parent-symlink and invalid-path fixtures\n'
)

if [[ ${1:-} == --source-freeze-only && $# == 1 ]]; then
  test_source_freeze
  exit
fi
(( $# == 0 )) || { printf 'usage: verify-docker-fixtures.sh [--source-freeze-only]\n' >&2; exit 1; }

mkdir "$fixture"/{scripts,bin,session,storage,frontend}
sed 's@^runtime=/run/user/\$uid$@runtime=$XDG_RUNTIME_DIR@' "$here/verify-docker.sh" > "$fixture/scripts/verify-docker.sh"
cp "$here/verify-frontend.Dockerfile" "$fixture/scripts/"
touch "$fixture/scripts/verify-backend.Dockerfile"
for name in newuidmap newgidmap slirp4netns; do
  printf '#!/bin/bash\nexit 0\n' > "$fixture/bin/$name"
done
cat > "$fixture/bin/shim" <<'SH'
#!/usr/bin/env bash
set -eu
fixture=$(cd -- "$(dirname -- "$0")/.." && pwd)
mode=$(cat "$fixture/mode")
case "${0##*/}" in
  git) printf 'frontend/package.json\0' ;;
  timeout)
    if [[ "$1" == --kill-after=5s ]]; then
      [[ "$2" == 180s ]]
      echo pull-deadline >> "$fixture/trace"
    fi
    exec /usr/bin/timeout "$@" ;;
  sleep)
    if [[ "$1" == 5 || "$1" == 10 ]]; then
      echo "backoff-$1" >> "$fixture/trace"
    else
      exec /usr/bin/sleep "$@"
    fi ;;
  systemctl)
    if [[ $1 != --user ]]; then echo yes; fi ;;
  stat)
    case "${*: -1}" in
      /sys/fs/cgroup) echo cgroup2fs ;;
      /proc/self/ns/user) echo 100 ;;
      /proc/*/ns/user) echo 200 ;;
      *) exec /usr/bin/stat "$@" ;;
    esac ;;
  readlink)
    case "${*: -1}" in
      /proc/self/ns/net) echo 'net:[100]' ;;
      /proc/*/ns/net) echo 'net:[200]' ;;
      *) exec /usr/bin/readlink "$@" ;;
    esac ;;
  lsns) echo 100 ;;
  findmnt) if [[ "$*" == *--target* ]]; then echo ext4; else exec /usr/bin/findmnt "$@"; fi ;;
  dockerd-rootless.sh)
    [[ $DOCKERD_ROOTLESS_ROOTLESSKIT_PORT_DRIVER == none && " $* " == *' --ip 127.0.0.1 '* ]]
    while (($#)); do
      case "$1" in
        --host) socket=${2#unix://}; shift ;;
        --data-root) data=$2; shift ;;
      esac
      shift
    done
    mkdir -p "$data" "$DOCKERD_ROOTLESS_ROOTLESSKIT_STATE_DIR"
    printf '%s\n' "$$" > "$DOCKERD_ROOTLESS_ROOTLESSKIT_STATE_DIR/child_pid"
    printf '%s\n' "$data" > "$fixture/data"
    exec node -e 'require("node:net").createServer().listen(process.argv[1])' "$socket" ;;
  docker)
    if [[ "$*" == 'context show' ]]; then echo default; exit 0; fi
    if [[ $1 == --host && $2 == unix:///var/run/docker.sock ]]; then
      [[ "$3" == ps || "$3" == image || "$3" == volume || "$3" == network ]]
      exit
    fi
    [[ $1 == --host && $2 == unix://"$fixture"/session/csq.*/docker.sock ]]
    shift 2
    case "$1" in
      info)
        if [[ $# == 1 ]]; then exit 0; fi
        data=$(cat "$fixture/data")
        [[ "$mode" != bad-daemon ]] || data=/var/lib/docker
        printf '%s ["name=rootless"] ["io.clearshelf.verify=%s"] systemd 2\n' "$data" "$(basename "$(dirname "$(cat "$fixture/data")")")" ;;
      ps)
        if [[ -f "$fixture/probe-id" ]]; then cat "$fixture/probe-id"; fi ;;
      pull)
        [[ "$2" == docker.io/library/node:*@sha256:* ]]
        echo pull >> "$fixture/trace"
        if [[ "$mode" == source-drift ]]; then echo changed > "$fixture/frontend/package.json"; fi
        if [[ "$mode" == guard-drift ]]; then printf 'exit 99\n' > "$fixture/scripts/verify-docker.sh"; fi
        if [[ "$mode" == pull-exhausted ]]; then exit 124; fi
        if [[ "$mode" == pull-retry && $(grep -cFx pull "$fixture/trace") == 1 ]]; then exit 124; fi ;;
      image)
        [[ "$2" == inspect ]]
        image=${*: -1}
        if [[ "$mode" == wrong-digest ]]; then echo 'node@sha256:wrong'
        else printf 'node@%s\n' "${image##*@}"; fi ;;
      port)
        [[ "$2" == "$(cat "$fixture/probe-id")" ]]
        if [[ "$mode" == wrong-binding ]]; then echo '0.0.0.0:49152'
        else echo '127.0.0.1:49152'; fi ;;
      stop)
        [[ " $* " == *' --time 3 '* && "${*: -1}" == "$(cat "$fixture/probe-id")" ]]
        echo probe-stopped >> "$fixture/trace" ;;
      rm)
        [[ "${*: -1}" == "$(cat "$fixture/probe-id")" ]]
        if [[ "$mode" == removal-race && ! -e "$fixture/removal-raced" ]]; then
          touch "$fixture/removal-raced"
          echo removal-raced >> "$fixture/trace"
          exit 1
        fi
        rm -- "$fixture/probe-id"
        echo probe-removed >> "$fixture/trace" ;;
      create)
        [[ ! -e "$fixture/probe-id" && "$*" == *'process.once("SIGTERM"'* ]]
        while (($#)); do
          case "$1" in
            --cidfile) cidfile=$2; shift ;;
            --name) name=$2; shift ;;
          esac
          shift
        done
        echo "$name" >> "$fixture/trace"
        printf '%064x\n' "$(grep -c '^clearshelf-port-probe-' "$fixture/trace")" > "$fixture/probe-id"
        cp "$fixture/probe-id" "$cidfile" ;;
      start) [[ "$2" == "$(cat "$fixture/probe-id")" ]] ;;
      build)
        echo build >> "$fixture/trace"
        if [[ "$mode" == source-drift && "${*: -1}" == */web ]]; then
          [[ $(cat "${*: -1}/package.json") == original ]]
        fi ;;
      run)
        case "$*" in
          *memory.max*)
            [[ " $* " == *' --pull never '* ]]
            echo probe >> "$fixture/trace"
            if [[ "$mode" == runtime-fail ]]; then exit 42; fi
            if [[ "$mode" == interrupt ]]; then
              kill -TERM "$(cat "$fixture/runner-pid")"
              exit 143
            fi
            echo 'net:[200]' ;;
          *AbortSignal.timeout*)
            [[ "${*: -3:1}" == 'net:[200]' && "${*: -2:1}" == 49152 ]]
            echo round-trip >> "$fixture/trace"
            if [[ "$mode" == unreachable ]]; then exit 44; fi ;;
          *clean\ verify*)
            [[ " $* " == *' --env TESTCONTAINERS_HOST_OVERRIDE=127.0.0.1 '* ]]
            [[ $(grep -cFx round-trip "$fixture/trace") == 2 ]]
            echo suite >> "$fixture/trace" ;;
          *lint:security*) [[ "$mode" != lint-fail ]];;
          *) echo suite >> "$fixture/trace" ;;
        esac ;;
      *) exit 99 ;;
    esac ;;
  rootlesskit)
    echo mapped-cleanup >> "$fixture/trace"
    [[ "$mode" != cleanup-fail ]] || exit 23
    while [[ "$1" != -- ]]; do shift; done
    shift
    exec "$@" ;;
esac
SH
for name in git systemctl stat readlink lsns findmnt timeout sleep dockerd-rootless.sh docker rootlesskit; do
  ln -s shim "$fixture/bin/$name"
done
chmod +x "$fixture/bin/"*
node -e 'require("node:net").createServer().listen(process.argv[1])' "$fixture/session/bus" &
bus_pid=$!
trap 'kill "$bus_pid" 2>/dev/null || true; wait "$bus_pid" 2>/dev/null || true; rm -rf -- "$fixture"' EXIT
for ((i=0; i<50; i++)); do
  [[ -S "$fixture/session/bus" ]] && break
  sleep 0.02
done
export PATH="$fixture/bin:$PATH" XDG_RUNTIME_DIR="$fixture/session" CLEARSHELF_QA_DATA_PARENT="$fixture/storage"
export DBUS_SESSION_BUS_ADDRESS="unix:path=$XDG_RUNTIME_DIR/bus"
run_case() {
  local mode=$1 expected=$2 rc=0
  shift 2
  printf '%s\n' "$mode" > "$fixture/mode"
  printf 'original\n' > "$fixture/frontend/package.json"
  : > "$fixture/trace"
  bash -c 'fixture=$1; shift; echo "$$" > "$fixture/runner-pid"; exec bash "$fixture/scripts/verify-docker.sh" "$@"' _ "$fixture" "$@" > "$fixture/log" 2>&1 || rc=$?
  if [[ "$rc" != "$expected" ]]; then cat "$fixture/log" >&2; return 1; fi
  if (( expected == 0 )); then
    if [[ ${1:-} == --preflight-only ]]; then grep -q 'DOCKER PREFLIGHT PASSED' "$fixture/log"
    else grep -q 'DOCKER VERIFY PASSED' "$fixture/log"; fi
  else ! grep -Eq 'DOCKER (VERIFY|PREFLIGHT) PASSED' "$fixture/log"; fi
}
DBUS_SESSION_BUS_ADDRESS=tcp:host=invalid run_case bad-session 1
test ! -s "$fixture/trace"
run_case bad-daemon 1
! grep -q 'pull\|probe\|build' "$fixture/trace"
run_case pull-retry 0
[[ $(grep -cFx pull "$fixture/trace") == 2 && $(grep -cFx pull-deadline "$fixture/trace") == 2 ]]
grep -Fxq backoff-5 "$fixture/trace"
! grep -Fxq backoff-10 "$fixture/trace"
run_case pull-exhausted 124
[[ $(grep -cFx pull "$fixture/trace") == 3 && $(grep -cFx pull-deadline "$fixture/trace") == 3 ]]
grep -Fxq backoff-10 "$fixture/trace"
! grep -Eq '^probe$|^build$' "$fixture/trace"
grep -Fxq mapped-cleanup "$fixture/trace"
run_case wrong-digest 1
! grep -Eq '^probe$|^build$' "$fixture/trace"
grep -Fxq mapped-cleanup "$fixture/trace"
run_case preflight 0 --preflight-only
[[ $(grep -cFx round-trip "$fixture/trace") == 2 ]]
[[ $(grep -cFx probe-removed "$fixture/trace") == 2 ]]
[[ $(grep '^clearshelf-port-probe-' "$fixture/trace" | sort -u | wc -l) == 2 ]]
! grep -Eq '^build$|^suite$' "$fixture/trace"
! grep -q 'DOCKER VERIFY PASSED' "$fixture/log"
run_case removal-race 0 --preflight-only
grep -Fxq removal-raced "$fixture/trace"
[[ $(grep -cFx probe-removed "$fixture/trace") == 2 ]]
run_case source-drift 0
[[ $(cat "$fixture/frontend/package.json") == changed ]]
run_case runtime-fail 42
! grep -q build "$fixture/trace"
grep -Fxq mapped-cleanup "$fixture/trace"
run_case interrupt 143
grep -Fxq mapped-cleanup "$fixture/trace"
run_case wrong-binding 1
! grep -q 'round-trip\|build' "$fixture/trace"
grep -Fxq probe-stopped "$fixture/trace"
grep -Fxq probe-removed "$fixture/trace"
run_case unreachable 44
! grep -q build "$fixture/trace"
grep -Fxq probe-stopped "$fixture/trace"
grep -Fxq probe-removed "$fixture/trace"
run_case lint-fail 1
grep -Fxq suite "$fixture/trace"
run_case success 0
test -z "$(find "$fixture/storage" -mindepth 1 -print -quit)"
# Use a fresh fixture storage parent for the guarded run.
mkdir "$fixture"/{guard-storage,evidence}
(
  cd "$fixture"
  sha256sum scripts/verify-docker.sh scripts/verify-{backend,frontend}.Dockerfile > fixture.sha256
)
awk -v fixture="$fixture" '
  /^runtime=\/run\/user\/\$uid$/ { print "runtime=$XDG_RUNTIME_DIR"; next }
  /^evidence_parent=/ { print "evidence_parent=" fixture "/evidence"; next }
  /<<.SUMS.$/ {
    print
    while ((getline line < (fixture "/fixture.sha256")) > 0) print line
    skip = 1
    next
  }
  /^SUMS$/ { skip = 0 }
  !skip
' "$here/verify-docker-guarded.sh" > "$fixture/scripts/guarded.sh"
printf 'guard-drift\n' > "$fixture/mode"
: > "$fixture/trace"
CLEARSHELF_QA_DATA_PARENT="$fixture/guard-storage" \
  bash "$fixture/scripts/guarded.sh" --preflight-only > "$fixture/guard.log" 2>&1 ||
  { cat "$fixture/guard.log" >&2; exit 1; }
grep -Fxq 'DOCKER PREFLIGHT PASSED (QA suites not run)' "$fixture/guard.log"
grep -Fxq 'Frozen integrity: 0' "$fixture/guard.log"
grep -Fxq 'Worktree drift (informational): 1' "$fixture/guard.log"
sed 's@^runtime=/run/user/\$uid$@runtime=$XDG_RUNTIME_DIR@' "$here/verify-docker.sh" > "$fixture/scripts/verify-docker.sh"
run_case cleanup-fail 1
grep -q 'CLEANUP FAILED' "$fixture/log"
printf 'PASS: sixteen rootless orchestration fixtures (pull, TCP and namespace cleanup simulated)\n'
