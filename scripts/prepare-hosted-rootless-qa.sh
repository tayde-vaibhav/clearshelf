#!/usr/bin/env bash
# Only the disposable, owner-authorized GitHub runner may provision packages.
set -Eeuo pipefail
umask 077
export LC_ALL=C
fail() { echo "Hosted rootless QA provisioning failed: $*" >&2; exit 1; }

validate_event() {
  local head base parents
  [[ ${GITHUB_ACTIONS:-} == true && ${RUNNER_ENVIRONMENT:-} == github-hosted &&
     ${RUNNER_OS:-} == Linux && ${GITHUB_REPOSITORY:-} == tayde-vaibhav/clearshelf &&
     ${GITHUB_SHA:-} =~ ^[0-9a-f]{40}$ && -f ${GITHUB_EVENT_PATH:-} ]] ||
    fail 'requires an exact hosted ClearShelf checkout'
  [[ $(git rev-parse HEAD) == "$GITHUB_SHA" ]] || fail 'checkout SHA mismatch'
  case ${GITHUB_EVENT_NAME:-} in
    push)
      [[ ${GITHUB_REF:-} == refs/heads/main ]] || fail 'requires main push'
      jq -e --arg repo "$GITHUB_REPOSITORY" --arg sha "$GITHUB_SHA" '
        .repository.full_name == $repo and .ref == "refs/heads/main"
        and .after == $sha and .deleted == false' "$GITHUB_EVENT_PATH" >/dev/null ||
        fail 'invalid main-push metadata'
      ;;
    pull_request)
      [[ ${APPROVED_PR_HEAD:-} =~ ^[0-9a-f]{40}$ ]] || fail 'missing exact owner-approved PR head'
      read -r head base < <(jq -er --arg repo "$GITHUB_REPOSITORY" --arg ref "${GITHUB_REF:-}" '
        select(.repository.full_name == $repo and
          ("refs/pull/" + (.number | tostring) + "/merge") == $ref) | .pull_request |
        select(.base.ref == "main" and .base.repo.full_name == $repo and
          .head.repo.full_name == $repo and all(.head.sha, .base.sha; test("^[0-9a-f]{40}$"))) |
        [.head.sha, .base.sha] | @tsv' "$GITHUB_EVENT_PATH") || fail 'invalid PR metadata'
      [[ $head == "$APPROVED_PR_HEAD" ]] || fail 'PR head not owner-approved'
      parents=$(git cat-file commit "$GITHUB_SHA" | awk '/^$/ {exit} /^parent / {print $2}')
      [[ $parents == "$base"$'\n'"$head" ]] || fail 'synthetic merge parents do not match event'
      printf 'Verified PR head=%s base=%s checkout=%s\n' "$head" "$base" "$GITHUB_SHA"
      ;;
    *) fail 'unsupported GitHub event';;
  esac
}

download_extras() (
  # Isolate APT config, lists and trust; never change the runner's sources.
  # APT authenticates InRelease -> Packages -> the exact downloaded archive.
  cd -- "$1"
  local engine=$2 architecture=$3 fingerprint
  mkdir -m 0700 lists empty gnupg
  timeout 40 curl --proto '=https' --fail --silent --show-error --max-time 30 \
    https://download.docker.com/linux/ubuntu/gpg -o docker.asc
  fingerprint=$(gpg --homedir "$PWD/gnupg" --batch --show-keys --with-colons docker.asc |
    awk -F: '$1=="pub" {primary=1; next} $1=="fpr" && primary {print $10; primary=0}')
  [[ $fingerprint == 9DC858229FC7DD38854AE2D88D81803C0EBFCD88 ]] || fail 'unexpected Docker signing key'
  printf 'deb [arch=%s signed-by=%s/docker.asc] https://download.docker.com/linux/ubuntu noble stable\n' \
    "$architecture" "$PWD" > sources.list
  cat > isolated.conf <<EOF
Dir::Etc::main "/dev/null";
Dir::Etc::parts "$PWD/empty";
Dir::Etc::sourcelist "$PWD/sources.list";
Dir::Etc::sourceparts "$PWD/empty";
Dir::State::lists "$PWD/lists";
Dir::Cache::pkgcache "";
Dir::Cache::srcpkgcache "";
Acquire::AllowInsecureRepositories "false";
Acquire::AllowDowngradeToInsecureRepositories "false";
APT::Get::AllowUnauthenticated "false";
Acquire::Retries "1";
Acquire::https::Timeout "15";
APT::Update::Error-Mode "any";
EOF
  export APT_CONFIG=$PWD/isolated.conf
  timeout 90 apt-get update || fail 'Docker signed noble index unavailable'
  timeout 90 apt-get download "docker-ce-rootless-extras=$engine" ||
    fail "matching Docker rootless extras unavailable in signed noble repository: $engine"
  shopt -s nullglob
  debs=(docker-ce-rootless-extras_*.deb)
  [[ ${#debs[@]} == 1 && -f ${debs[0]} && ! -L ${debs[0]} ]] || fail 'unexpected download output'
  [[ $(dpkg-deb --field "${debs[0]}" Package) == docker-ce-rootless-extras &&
     $(dpkg-deb --field "${debs[0]}" Version) == "$engine" &&
     $(dpkg-deb --field "${debs[0]}" Architecture) == "$architecture" ]] || fail 'wrong extras package identity'
  dpkg-deb --control "${debs[0]}" control
  for hook in preinst postinst prerm postrm triggers; do
    [[ ! -e control/$hook && ! -L control/$hook ]] || fail "extras contains unreviewed package hook: $hook"
  done
  mv -- "${debs[0]}" extras.deb
  sha256sum extras.deb
)

validate_plan() {
  # Refuse every replacement/removal and anything outside the reviewed slots.
  awk '
    /^Remv |^Purg |^Inst [^ ]+ \[/ {bad=1}
    /^Inst / {
      name=$2; sub(/:amd64$/, "", name)
      if (name !~ /^(docker-ce-rootless-extras|uidmap|libsubid4|slirp4netns|libslirp0)$/) bad=1
    }
    END {exit bad}' <<< "$1" || fail 'APT plan would replace, remove, or install an unreviewed package'
}

baseline_snapshot() {
  local -a docker_base=(timeout 20 env -u DOCKER_CONTEXT -u DOCKER_HOST -u DOCKER_TLS -u DOCKER_TLS_VERIFY
    -u DOCKER_CERT_PATH docker --host unix:///var/run/docker.sock)
  timeout 5 systemctl show docker.service -p MainPID -p ExecMainStartTimestampMonotonic &&
    "${docker_base[@]}" info --format '{{.ID}} {{.ServerVersion}}' &&
    "${docker_base[@]}" ps -a --no-trunc --format '{{.ID}} {{.State}}' | sort &&
    "${docker_base[@]}" image ls --no-trunc --format '{{.ID}} {{.Repository}}:{{.Tag}}' | sort &&
    "${docker_base[@]}" network ls --no-trunc --format '{{.ID}} {{.Name}}' | sort &&
    "${docker_base[@]}" volume ls --format '{{.Name}} {{.Driver}}' | sort
}

check_mappings() {
  local mapping
  for mapping in "$@"; do
    awk -F: -v name="$user" -v uid="$uid" '
      ($1==name || $1==uid) && $2 ~ /^[0-9]+$/ && $3 ~ /^[0-9]+$/ &&
      $2>0 && $3>=65536 && $2+$3<=4294967295 {ok=1} END {exit !ok}' "$mapping" ||
      fail "insufficient existing mapping: $mapping"
  done
}

check_session() {
  local cg
  [[ $(realpath -- "$runtime") == "$runtime" && $(stat -c '%u:%a' "$runtime") == "$uid:700" &&
     -S $runtime/bus && ! -L $runtime/bus && $(stat -c '%u' "$runtime/bus") == "$uid" &&
     $(stat -fc %T /sys/fs/cgroup) == cgroup2fs ]] || fail 'invalid user session or cgroup v2'
  timeout 5 systemctl --user show-environment >/dev/null || fail 'user manager unavailable'
  [[ $(timeout 5 systemctl show "user@$uid.service" -p Delegate --value) == yes ]] ||
    fail 'user manager lacks delegation'
  cg=$(timeout 5 systemctl show "user@$uid.service" -p ControlGroup --value)
  [[ $cg == "/user.slice/user-$uid.slice/user@$uid.service" ]] || fail 'unexpected user cgroup'
  check_controllers "/sys/fs/cgroup$cg/cgroup.controllers"
}

check_controllers() {
  local controller
  for controller in memory pids; do
    grep -qw "$controller" "$1" ||
      fail "missing delegated controller: $controller"
  done
}

check_storage() {
  local available
  case $(findmnt -n -o FSTYPE --target "$1") in
    ''|tmpfs|ramfs) fail 'scratch must be persistent';;
  esac
  available=$(df -Pk -- "$1" | awk 'NR==2 {print $4}')
  [[ $available =~ ^[0-9]+$ ]] && (( available >= 12 * 1024 * 1024 )) ||
    fail 'VFS scratch has less than 12 GiB available'
  df -h -- "$1"
}

probe_namespace() {
  timeout --kill-after=5 30 rootlesskit --net=slirp4netns --disable-host-loopback \
    --port-driver=none --propagation=rprivate /bin/true || fail 'RootlessKit namespace/network probe failed'
}

main() {
  local uid user runtime architecture engine base_engine current_engine plan storage pkg tool helper i
  validate_event
  (( EUID != 0 )) || fail 'requires non-root runner account'
  [[ -n ${GITHUB_ENV:-} && -f $GITHUB_ENV ]] || fail 'missing workflow environment file'
  . /etc/os-release
  architecture=$(dpkg --print-architecture)
  [[ $ID == ubuntu && $VERSION_ID == 24.04 && $VERSION_CODENAME == noble && $architecture == amd64 ]] ||
    fail 'requires Ubuntu 24.04 noble amd64'
  uid=$(id -u)
  user=$(id -un)
  runtime=/run/user/$uid
  check_mappings /etc/subuid /etc/subgid
  [[ $(dpkg-query -W -f='${db:Status-Status}' dbus-user-session) == installed ]] ||
    fail 'runner must already provide dbus-user-session (no service package changes)'
  storage=$HOME/.csqa
  [[ ! -L $storage ]] || fail 'scratch parent is a symlink'
  mkdir -p -m 0700 -- "$storage"
  [[ $(realpath -- "$storage") == "$storage" && $(stat -c '%u:%a' "$storage") == "$uid:700" ]] ||
    fail 'invalid scratch parent'
  check_storage "$storage"

  engine=$(dpkg-query -W -f='${Version}' docker-ce) || fail 'Docker CE package missing'
  [[ $engine =~ ^5:[0-9.]+-([0-9]+)~ubuntu\.24\.04~noble$ ]] || fail 'unexpected Docker CE version'
  base_engine=$(baseline_snapshot) || fail 'baseline Docker unavailable'
  local -a packages=(uidmap slirp4netns)
  if [[ $(dpkg-query -W -f='${db:Status-Status}' docker-ce-rootless-extras 2>/dev/null) == installed ]]; then
    [[ $(dpkg-query -W -f='${Version}' docker-ce-rootless-extras) == "$engine" ]] ||
      fail 'installed extras do not match engine; no package replacement allowed'
  else
    apt_scratch=$(mktemp -d /tmp/clearshelf-hosted-apt.XXXXXXXX)
    trap 'rm -rf -- "$apt_scratch"' EXIT
    download_extras "$apt_scratch" "$engine" "$architecture"
    packages+=("$apt_scratch/extras.deb")
  fi
  local -a apt_install=(apt-get --no-remove --no-install-recommends
    -o APT::Get::AllowUnauthenticated=false -o Acquire::Retries=1 -o Acquire::http::Timeout=15
    -o Acquire::https::Timeout=15)
  # Use the runner's existing trusted dependency indexes. Do not start
  # services via needrestart or update the system APT configuration.
  plan=$(timeout 60 "${apt_install[@]}" -s install "${packages[@]}") ||
    fail 'cannot resolve prerequisites using the runner dependency indexes'
  printf '%s\n' "$plan"
  validate_plan "$plan"
  if grep -q '^Inst ' <<< "$plan"; then
    timeout --kill-after=15 180 sudo -n env LC_ALL=C DEBIAN_FRONTEND=noninteractive NEEDRESTART_MODE=l \
      "${apt_install[@]}" -y install "${packages[@]}"
  fi
  current_engine=$(baseline_snapshot) || fail 'cannot reconcile baseline Docker after installation'
  [[ $(dpkg-query -W -f='${Version}' docker-ce) == "$engine" &&
     $(dpkg-query -W -f='${Version}' docker-ce-rootless-extras) == "$engine" &&
     $current_engine == "$base_engine" ]] || fail 'Docker package or baseline identity changed'
  for tool in docker dockerd-rootless.sh rootlesskit newuidmap newgidmap slirp4netns git setsid systemctl timeout findmnt lsns sha256sum tee mkfifo flock; do
    command -v "$tool" >/dev/null || fail "missing prerequisite: $tool"
  done
  [[ $(realpath "$(command -v rootlesskit)") == /usr/bin/rootlesskit &&
     $(realpath "$(command -v dockerd-rootless.sh)") == /usr/bin/dockerd-rootless.sh ]] ||
    fail 'unexpected rootless executable path; review AppArmor/package identity'
  for helper in /usr/bin/newuidmap /usr/bin/newgidmap; do
    [[ -f $helper && ! -L $helper && -u $helper && $(stat -c '%u' "$helper") == 0 ]] ||
      fail "missing root-owned setuid helper: $helper"
  done

  timeout --kill-after=5 30 sudo -n systemctl start "user@$uid.service"
  export XDG_RUNTIME_DIR="$runtime" DBUS_SESSION_BUS_ADDRESS="unix:path=$runtime/bus"
  for ((i=0; i<20; i++)); do
    if [[ -S $runtime/bus ]] && timeout 5 systemctl --user show-environment >/dev/null 2>&1; then break; fi
    sleep 1
  done
  check_session
  [[ $(baseline_snapshot) == "$base_engine" ]] || fail 'baseline Docker changed during session setup'
  probe_namespace
  check_storage "$storage"
  for pkg in docker-ce docker-ce-rootless-extras uidmap slirp4netns dbus-user-session; do
    dpkg-query -W "$pkg"
  done
  printf 'XDG_RUNTIME_DIR=%s\nDBUS_SESSION_BUS_ADDRESS=%s\nCLEARSHELF_QA_DATA_PARENT=%s\n' \
    "$runtime" "$DBUS_SESSION_BUS_ADDRESS" "$storage" >> "$GITHUB_ENV"
  echo 'Hosted rootless prerequisites ready; full guarded QA still mandatory.'
}

if [[ ${BASH_SOURCE[0]} == "$0" ]]; then main "$@"; fi
