#!/usr/bin/env bash
# Local QA only. Never select, modify, or mount an existing Docker daemon.
set -Eeuo pipefail
umask 077
root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd -P)
source_root=${CLEARSHELF_QA_SOURCE_ROOT:-$root}

fail() { printf 'DOCKER VERIFY FAILED: %s\n' "$*" >&2; exit 1; }
mode=full
if [[ $# == 1 && $1 == --preflight-only ]]; then mode=preflight
elif (( $# )); then fail 'usage: verify-docker.sh [--preflight-only]'; fi
(( EUID != 0 )) || fail 'run as an unprivileged user'
for command in docker dockerd-rootless.sh rootlesskit newuidmap newgidmap slirp4netns git setsid timeout systemctl findmnt lsns; do
  command -v "$command" >/dev/null || fail "missing rootless prerequisite: $command"
done

uid=$(id -u)
runtime=/run/user/$uid
[[ ${XDG_RUNTIME_DIR:-} == "$runtime" && ${DBUS_SESSION_BUS_ADDRESS:-} == "unix:path=$runtime/bus" &&
   -S "$runtime/bus" && ! -L "$runtime/bus" && "$(realpath -- "$runtime")" == "$runtime" &&
   "$(stat -c '%u:%a' -- "$runtime")" == "$uid:700" && "$(stat -c '%u' -- "$runtime/bus")" == "$uid" &&
   "$(stat -fc '%T' /sys/fs/cgroup)" == cgroup2fs ]] || fail 'requires an active local systemd user session and cgroup v2'
timeout 5 systemctl --user show-environment >/dev/null || fail 'user systemd is unavailable'
[[ "$(timeout 5 systemctl show "user@$uid.service" -p Delegate --value)" == yes ]] ||
  fail 'systemd user service has no cgroup delegation'

storage_parent=${CLEARSHELF_QA_DATA_PARENT:-$HOME/.csqa}
[[ "$storage_parent" =~ ^/[a-zA-Z0-9_./-]+$ && "$(realpath -m -- "$storage_parent")" == "$storage_parent" ]] ||
  fail 'storage parent must be a canonical absolute path without symlinks'
mkdir -p -- "$storage_parent"
[[ "$(stat -c '%u:%a' -- "$storage_parent")" == "$uid:700" ]] || fail 'storage parent must be user-owned and mode 0700'
case "$(findmnt -n -o FSTYPE --target "$storage_parent")" in
  ''|tmpfs|ramfs) fail 'QA storage must be on persistent disk' ;;
esac
scratch=$(mktemp -d "$storage_parent/csverify.XXXXXXXX")
control=
daemon_pid=
child_pid=
user_namespace=
daemon_verified=0
active_pid=
probe_cidfile=
stage=setup
cleanup() {
  local rc=$? cleanup_rc=0 mounts
  trap - EXIT
  trap '' INT TERM
  if [[ -n "$active_pid" ]]; then
    kill -TERM "$active_pid" 2>/dev/null || true
  fi
  if [[ -n "$daemon_pid" ]]; then
    if (( daemon_verified )) && kill -0 "$daemon_pid" 2>/dev/null; then
      if [[ -n "$probe_cidfile" && -s "$probe_cidfile" ]]; then
        remove_port_probe || cleanup_rc=1
      fi
      local running
      if running=$(timeout 10 env -i "PATH=$PATH" "DOCKER_CONFIG=$control/client" docker --host "unix://$socket" ps -q); then
        if [[ -n "$running" ]]; then
          local -a containers
          mapfile -t containers <<< "$running"
          timeout 30 env -i "PATH=$PATH" "DOCKER_CONFIG=$control/client" docker --host "unix://$socket" stop -- "${containers[@]}" >&2 || cleanup_rc=1
        fi
      else
        cleanup_rc=1
      fi
    fi
    if [[ -z "$child_pid" && -f "$control/rootlesskit/child_pid" ]]; then
      child_pid=$(cat "$control/rootlesskit/child_pid") || cleanup_rc=1
    fi
    kill -TERM -- "-$daemon_pid" 2>/dev/null || true
    for ((i=0; i<80; i++)); do
      kill -0 -- "-$daemon_pid" 2>/dev/null || break
      sleep 0.25
    done
    if kill -0 -- "-$daemon_pid" 2>/dev/null; then
      kill -KILL -- "-$daemon_pid" 2>/dev/null || true
      cleanup_rc=1
    fi
    wait "$daemon_pid" 2>/dev/null || true
    if [[ -n "$child_pid" ]] && { [[ ! "$child_pid" =~ ^[1-9][0-9]*$ ]] || [[ -d "/proc/$child_pid" ]]; }; then
      cleanup_rc=1
    fi
    if [[ -n "$user_namespace" ]]; then
      local namespaces
      namespaces=$(lsns --type user --noheadings --output NS) || cleanup_rc=1
      if grep -Eq "^[[:space:]]*$user_namespace[[:space:]]*$" <<< "$namespaces"; then cleanup_rc=1; fi
    fi
  fi
  if (( rc != 0 )) && [[ -n "$control" && -f "$control/daemon.log" ]]; then
    tail -25 "$control/daemon.log" >&2
  fi
  if [[ -n "$active_pid" ]]; then
    wait "$active_pid" 2>/dev/null || true
  fi
  mounts=$(findmnt -rn -o TARGET) || cleanup_rc=1
  for path in "$scratch" "$control"; do
    [[ -n "$path" ]] || continue
    if [[ -L "$path" || "$(realpath -- "$path")" != "$path" || "$(stat -c '%u' -- "$path")" != "$uid" ||
      $'\n'"$mounts"$'\n' == *$'\n'"$path"$'\n'* || $'\n'"$mounts" == *$'\n'"$path/"* ]]; then
      cleanup_rc=1
    fi
  done
  if (( cleanup_rc == 0 )); then
    if [[ -d "$scratch/data" ]]; then
      timeout 90 rootlesskit --net=none --propagation=rprivate -- rm -rf --one-file-system -- "$scratch" || cleanup_rc=1
    else
      rm -rf --one-file-system -- "$scratch" || cleanup_rc=1
    fi
    [[ ! -e "$scratch" && ! -L "$scratch" ]] || cleanup_rc=1
  fi
  if (( cleanup_rc == 0 )) && [[ -n "$control" ]]; then
    rm -rf --one-file-system -- "$control" || cleanup_rc=1
  fi
  if (( cleanup_rc != 0 )); then
    printf 'DOCKER VERIFY CLEANUP FAILED: review disposable paths %s %s\n' "$scratch" "$control" >&2
  fi
  if (( rc == 0 && cleanup_rc == 0 )); then
    if [[ "$mode" == preflight ]]; then printf '\nDOCKER PREFLIGHT PASSED (QA suites not run)\n'
    else printf '\nDOCKER VERIFY PASSED\n'; fi
  fi
  if (( rc != 0 )); then printf 'DOCKER VERIFY FAILED: %s (exit %s)\n' "$stage" "$rc" >&2; fi
  if (( rc == 0 )); then rc=$cleanup_rc; fi
  exit "$rc"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
control=$(mktemp -d "$runtime/csq.XXXXXX")
socket=$control/docker.sock
mkdir "$scratch"/{home,web,backend} "$control/client"
printf "{}\n" > "$control/daemon.json"
(( ${#socket} < 100 )) || fail 'temporary directory path is too long for a Unix socket'

docker_qa() {
  timeout 15 env -i "PATH=$PATH" "HOME=$scratch/home" "DOCKER_CONFIG=$control/client" \
    docker --host "unix://$socket" "$@"
}

remove_port_probe() {
  local cid listed attempt
  cid=$(cat -- "$probe_cidfile") || return 1
  [[ "$cid" =~ ^[a-f0-9]{64}$ ]] || return 1
  # Stop explicitly, then remove. A stopped ID can still be registered.
  docker_qa stop --time 3 -- "$cid" >&2 || true
  for attempt in 1 2 3 4 5; do
    listed=$(docker_qa ps -aq --no-trunc --filter "id=$cid") || return 1
    if [[ -z "$listed" ]]; then
      probe_cidfile=
      return 0
    fi
    [[ "$listed" == "$cid" ]] || return 1
    if (( attempt < 5 )); then
      docker_qa rm -- "$cid" >&2 || true
      sleep 0.25
    fi
  done
  printf 'Published-port probe remains registered: %s\n' "$cid" >&2
  return 1
}

run_qa() {
  stage=$1
  shift
  local -a deadline=()
  if [[ ${1:-} == --deadline ]]; then
    deadline=(timeout --kill-after=5s "$2")
    shift 2
  fi
  printf '\n==> %s\n' "$stage"
  "${deadline[@]}" env -i "PATH=$PATH" "HOME=$scratch/home" "DOCKER_CONFIG=$control/client" \
    docker --host "unix://$socket" "$@" &
  active_pid=$!
  local rc=0
  wait "$active_pid" || rc=$?
  active_pid=
  return "$rc"
}

acquire_probe_image() {
  local image=$1 digest=${1##*@} attempt rc=0 references reference
  for attempt in 1 2 3; do
    if run_qa "pull pinned Node probe image ($attempt/3; 180s limit)" --deadline 180s pull "$image"; then
      stage='verify the pulled Node probe digest'
      references=$(docker_qa image inspect --format '{{range .RepoDigests}}{{println .}}{{end}}' "$image") || return
      while IFS= read -r reference; do
        case "$reference" in
          "node@$digest"|"library/node@$digest"|"docker.io/library/node@$digest") return 0 ;;
        esac
      done <<< "$references"
      fail 'pulled Node image does not report the pinned repository digest'
    else
      rc=$?
    fi
    if (( attempt < 3 )); then
      printf 'Node image pull exited %s. Retrying in %s seconds.\n' "$rc" "$((5 * attempt))" >&2
      sleep "$((5 * attempt))"
    fi
  done
  return "$rc"
}

snapshot_qa_sources() {
  # Only full verification needs source inputs. Docker uses the copies, never the worktree.
  local file destination input resolved digest retired_label=0
  stage='freeze QA sources'
  git -C "$source_root" ls-files -z --cached --others --exclude-standard -- frontend backend/springreactdemo > "$scratch/inputs"
  : > "$scratch/source.sha256"
  while IFS= read -r -d '' file; do
    case "$file" in
      frontend/package.json|frontend/package-lock.json|frontend/index.html|frontend/*.config.*|frontend/tsconfig*.json|frontend/security-headers.ts|frontend/security-headers.test.ts|frontend/src/*|frontend/public/*|frontend/server/*|frontend/test/*|frontend/e2e/*)
        destination="$scratch/web/${file#frontend/}" ;;
      backend/springreactdemo/pom.xml|backend/springreactdemo/mvnw|backend/springreactdemo/.mvn/wrapper/maven-wrapper.properties|backend/springreactdemo/src/main/java/*.java|backend/springreactdemo/src/test/java/*.java|backend/springreactdemo/src/main/resources/application*.yml|backend/springreactdemo/src/main/resources/application.properties|backend/springreactdemo/src/test/resources/META-INF/spring.factories)
        destination="$scratch/backend/${file#backend/springreactdemo/}" ;;
      *) continue ;;
    esac
    case "/$file/" in
      */.*/*|*/node_modules/*|*/target/*|*/dist/*|*/coverage/*|*.pem/*|*.key/*|*.p12/*|*.jks/*)
        [[ "$file" == backend/springreactdemo/.mvn/wrapper/maven-wrapper.properties ]] || continue ;;
    esac
    case "$file" in
      *[[:cntrl:]]*|*\\*) fail 'unsupported filename in QA source manifest' ;;
    esac
    input="$source_root/$file"
    [[ "$(realpath -ms -- "$input" 2>/dev/null)" == "$input" ]] ||
      fail "invalid verification input path: $file"
    [[ ! -L "$input" ]] || fail "verification input is a symlink: $file"
    resolved=$(realpath -m -- "$input" 2>/dev/null) ||
      fail "cannot resolve verification input path: $file"
    [[ "$resolved" == "$input" ]] ||
      fail "verification input resolves through a symlink: $file"
    if [[ ! -e "$input" ]]; then
      # This exact helper was retired in favor of the literal-label module.
      # Git still lists its index entry until the working-tree deletion is staged.
      if [[ "$file" == frontend/e2e/support/form-label.ts ]]; then
        retired_label=1
        continue
      fi
      fail "missing verification input: $file"
    fi
    [[ -f "$input" ]] || fail "verification input is not a regular file: $file"
    [[ "$(realpath -e -- "$input" 2>/dev/null)" == "$input" ]] ||
      fail "cannot resolve verification input path: $file"
    mkdir -p -- "$(dirname -- "$destination")"
    cp --no-dereference -- "$input" "$destination"
    [[ -f "$destination" && ! -L "$destination" ]] ||
      fail "verification input changed while copying: $file"
    digest=$(sha256sum < "$destination")
    printf '%s  %s\n' "${digest%% *}" "$file" >> "$scratch/source.sha256"
  done < "$scratch/inputs"
  if (( retired_label )); then
    for file in frontend/e2e/support/required-label.mjs frontend/e2e/support/required-label.d.mts; do
      [[ -f "$scratch/web/${file#frontend/}" ]] || fail "missing replacement verification input: $file"
    done
    printf 'Retired verification input: frontend/e2e/support/form-label.ts\n'
  fi
  if [[ -s "$scratch/source.sha256" ]]; then
    (cd -- "$source_root" && sha256sum --check --strict --status "$scratch/source.sha256") ||
      fail 'selected source changed while copying; retry from a stable worktree'
  fi
  git -C "$source_root" ls-files -z --cached --others --exclude-standard -- frontend backend/springreactdemo > "$scratch/inputs-after"
  cmp -s "$scratch/inputs" "$scratch/inputs-after" || fail 'source selection changed while copying'
  if [[ -n ${CLEARSHELF_QA_INPUT_MANIFEST:-} ]]; then
    cp -- "$scratch/source.sha256" "$CLEARSHELF_QA_INPUT_MANIFEST"
  fi
  printf 'Frozen source manifest: '
  sha256sum < "$scratch/source.sha256"
}

if [[ "$mode" == full ]]; then snapshot_qa_sources; fi

# Inherit only the validated local user session, not Docker/client settings.
stage='daemon startup'
setsid env -i "PATH=$PATH" "HOME=$scratch/home" "USER=$(id -un)" \
  "XDG_RUNTIME_DIR=$runtime" "DBUS_SESSION_BUS_ADDRESS=unix:path=$runtime/bus" \
  "DOCKERD_ROOTLESS_ROOTLESSKIT_STATE_DIR=$control/rootlesskit" \
  DOCKERD_ROOTLESS_ROOTLESSKIT_NET=slirp4netns \
  DOCKERD_ROOTLESS_ROOTLESSKIT_PORT_DRIVER=none \
  DOCKERD_ROOTLESS_ROOTLESSKIT_DISABLE_HOST_LOOPBACK=true \
  dockerd-rootless.sh --config-file "$control/daemon.json" --host "unix://$socket" \
    --data-root "$scratch/data" --exec-root "$control/exec" --pidfile "$control/daemon.pid" \
    --storage-driver vfs --exec-opt native.cgroupdriver=systemd --ip 127.0.0.1 \
    --label "io.clearshelf.verify=$(basename "$scratch")" \
    > "$control/daemon.log" 2>&1 &
daemon_pid=$!

ready=0
for ((attempt=0; attempt<40; attempt++)); do
  [[ -S "$socket" ]] && timeout 2 env -i "PATH=$PATH" "HOME=$scratch/home" \
    "DOCKER_CONFIG=$control/client" docker --host "unix://$socket" info >/dev/null 2>&1 && { ready=1; break; }
  kill -0 "$daemon_pid" 2>/dev/null || fail 'rootless daemon exited'
  sleep 1
done
[[ "$ready" == 1 && -S "$socket" && ! -L "$socket" ]] || fail 'private daemon did not become ready'
child_pid=$(cat "$control/rootlesskit/child_pid")
[[ "$child_pid" =~ ^[1-9][0-9]*$ && -d "/proc/$child_pid" ]] || fail 'RootlessKit child identity unavailable'
user_namespace=$(stat -Lc '%i' "/proc/$child_pid/ns/user") || fail 'RootlessKit user namespace unavailable'
[[ "$user_namespace" != "$(stat -Lc '%i' /proc/self/ns/user)" ]] || fail 'daemon is in the caller user namespace'
stage='daemon identity and delegation'
info=$(docker_qa info --format '{{.DockerRootDir}} {{json .SecurityOptions}} {{json .Labels}} {{.CgroupDriver}} {{.CgroupVersion}}') \
  || fail 'private daemon is unavailable'
[[ "$info" == "$scratch/data "* && "$info" == *name=rootless* \
  && "$info" == *"\"io.clearshelf.verify=$(basename "$scratch")\""* && "$info" == *" systemd 2" ]] ||
  fail 'daemon isolation or cgroup check failed'
daemon_verified=1

# Owned Mongo tests require loopback. Verify that host networking here means the
# RootlessKit network, never the actual host network, before exposing the socket.
probe_image=$(awk 'NR==1 && $1=="FROM" {print $2}' "$root/scripts/verify-frontend.Dockerfile")
[[ "$probe_image" =~ ^docker.io/library/node:[a-zA-Z0-9.-]+@sha256:[a-f0-9]{64}$ ]] || fail 'runtime probe image must be digest pinned'
acquire_probe_image "$probe_image"
printf '\n==> pinned container runtime and network preflight\n'
run_qa 'pinned container runtime and network preflight' run --rm --pull never --network host --memory 64m --pids-limit 32 "$probe_image" sh -ec '
  test "$(cat /sys/fs/cgroup/memory.max)" = 67108864
  test "$(cat /sys/fs/cgroup/pids.max)" = 32
  readlink /proc/self/ns/net
' > "$control/probe"
namespace=$(tail -1 "$control/probe")
[[ "$namespace" == net:\[*\] && "$namespace" != "$(readlink /proc/self/ns/net)" &&
   "$namespace" == "$(readlink "/proc/$child_pid/ns/net")" ]] \
  || fail 'loopback namespace is not isolated from the host'
printf 'Runtime preflight passed: isolated loopback and enforced limits\n'

# Exercise both explicit (owned Mongo) and implicit (Ryuk) publications.
# The bridge binds inside RootlessKit; its parent-side port driver is off.
probe_sequence=0
for publication in 127.0.0.1::8080 8080; do
  probe_sequence=$((probe_sequence + 1))
  probe_name="clearshelf-port-probe-${scratch##*.}-$probe_sequence"
  probe_cidfile="$control/port-probe-$probe_sequence.cid"
  token=$(basename "$scratch")-$publication
  run_qa 'create disposable published-port service' create --pull never --name "$probe_name" --cidfile "$probe_cidfile" \
    --publish "$publication" --memory 64m --pids-limit 32 "$probe_image" node -e '
      const server = require("node:http").createServer((request, response) => response.end(process.argv[1]));
      process.once("SIGTERM", () => {
        server.close(() => process.exit(0));
        server.closeAllConnections();
      });
      server.listen(8080, "0.0.0.0");
    ' "$token"
  probe_id=$(cat -- "$probe_cidfile")
  [[ "$probe_id" =~ ^[a-f0-9]{64}$ ]] || fail 'invalid published-port container ID'
  run_qa 'start disposable published-port service' start "$probe_id"
  stage='verify private published endpoint'
  binding=$(docker_qa port "$probe_id" 8080/tcp)
  [[ "$binding" =~ ^127\.0\.0\.1:([1-9][0-9]{0,4})$ ]] || fail 'published endpoint is not a single IPv4 loopback address'
  port=${BASH_REMATCH[1]}
  (( port <= 65535 )) || fail 'invalid dynamically assigned probe port'
  run_qa 'published-port TCP round trip from the QA namespace' run --rm --pull never --network host \
    --memory 64m --pids-limit 32 "$probe_image" node -e '
      const fs = require("node:fs");
      const [namespace, port, token] = process.argv.slice(1);
      if (fs.readlinkSync("/proc/self/ns/net") !== namespace) process.exit(1);
      (async () => {
        for (let attempt = 0; attempt < 8; attempt++) {
          try {
            const response = await fetch("http://127.0.0.1:" + port, {
              signal: AbortSignal.timeout(1000), redirect: "error"
            });
            if (response.ok && await response.text() === token) return;
          } catch {}
          await new Promise(resolve => setTimeout(resolve, 250));
        }
        process.exitCode = 1;
      })();
    ' "$namespace" "$port" "$token"
  stage='remove disposable published-port service'
  remove_port_probe || fail 'cannot verify published-port probe removal'
done
printf 'Published-port preflight passed: explicit and implicit isolated loopback mappings\n'
if [[ "$mode" == preflight ]]; then exit 0; fi

run_qa 'backend QA image build' build -f "$root/scripts/verify-backend.Dockerfile" -t clearshelf-qa-backend "$scratch/backend"
run_qa 'frontend QA image build' build -f "$root/scripts/verify-frontend.Dockerfile" -t clearshelf-qa-frontend "$scratch/web"
run_qa 'backend clean verify' run --rm --network host \
  --mount "type=bind,src=$socket,dst=$socket" \
  --env "DOCKER_HOST=unix://$socket" --env "TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=$socket" \
  --env TESTCONTAINERS_HOST_OVERRIDE=127.0.0.1 \
  --env TESTCONTAINERS_RYUK_CONTAINER_PRIVILEGED=false \
  clearshelf-qa-backend ./mvnw --batch-mode --no-transfer-progress clean verify
run_qa 'frontend lint, types, coverage and build' run --rm clearshelf-qa-frontend sh -ec \
  'npm run lint && npm run typecheck:test && npm run typecheck:e2e && npm run test:coverage && npm run build'
run_qa 'frontend strict security lint' run --rm clearshelf-qa-frontend npm run lint:security
