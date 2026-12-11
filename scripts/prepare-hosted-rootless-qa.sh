#!/usr/bin/env bash
# Provision only the disposable GitHub-hosted main-push runner.
set -Eeuo pipefail
umask 077
fail() { echo "Hosted rootless QA provisioning failed: $*" >&2; exit 1; }
[[ ${GITHUB_ACTIONS:-} == true && ${RUNNER_ENVIRONMENT:-} == github-hosted &&
   ${RUNNER_OS:-} == Linux && ${GITHUB_EVENT_NAME:-} == push &&
   ${GITHUB_REF:-} == refs/heads/main && ${GITHUB_REPOSITORY:-} == tayde-vaibhav/clearshelf ]] || fail 'requires the hosted ClearShelf main-push runner'
(( EUID != 0 )) || fail 'requires non-root runner account'
[[ -n ${GITHUB_ENV:-} && -f $GITHUB_ENV ]] || fail 'missing workflow environment file'
. /etc/os-release
[[ $ID == ubuntu && $VERSION_ID == 24.04 ]] || fail 'unexpected runner OS'
uid=$(id -u)
user=$(id -un)
runtime=/run/user/$uid
# Use the runner's existing signed apt sources. Do not replace the engine.
engine=$(dpkg-query -W -f='${Version}' docker-ce) || fail 'Docker CE package missing'
[[ -n $engine ]] || fail 'Docker CE version unavailable'
base_engine=$(docker --host unix:///var/run/docker.sock info --format '{{.ID}} {{.ServerVersion}}')
sudo apt-get update -o APT::Update::Error-Mode=any
packages=("docker-ce-rootless-extras=$engine" uidmap slirp4netns dbus-user-session)
plan=$(sudo apt-get -s --no-remove --no-install-recommends install "${packages[@]}")
printf '%s\n' "$plan"
if grep -Eq '^Remv |^Inst [^ ]+ \[' <<< "$plan"; then
  fail 'package plan would remove or replace an installed package'
fi
sudo env DEBIAN_FRONTEND=noninteractive apt-get -y --no-remove --no-install-recommends install "${packages[@]}"
[[ $(dpkg-query -W -f='${Version}' docker-ce) == "$engine" ]] || fail 'engine version changed'
[[ $(docker --host unix:///var/run/docker.sock info --format '{{.ID}} {{.ServerVersion}}') == "$base_engine" ]] || fail 'baseline Docker identity changed'
for tool in docker dockerd-rootless.sh rootlesskit newuidmap newgidmap slirp4netns git setsid systemctl timeout findmnt lsns sha256sum tee mkfifo flock; do
  command -v "$tool" >/dev/null || fail "missing prerequisite: $tool"
done
[[ $(realpath "$(command -v rootlesskit)") == /usr/bin/rootlesskit ]] || fail 'unexpected RootlessKit path; review AppArmor profile'
for mapping in /etc/subuid /etc/subgid; do
  awk -F: -v name="$user" -v uid="$uid" '($1==name || $1==uid) && $2 ~ /^[0-9]+$/ && $3 ~ /^[0-9]+$/ && $3>=65536 {ok=1} END {exit !ok}' "$mapping" || fail "insufficient existing mapping: $mapping"
done
# Use the genuine systemd user manager, not a fabricated session bus.
sudo systemctl start "user@$uid.service"
export XDG_RUNTIME_DIR="$runtime" DBUS_SESSION_BUS_ADDRESS="unix:path=$runtime/bus"
for ((i=0; i<20; i++)); do
  if [[ -S $runtime/bus ]] && timeout 5 systemctl --user show-environment >/dev/null 2>&1; then break; fi
  sleep 1
done
[[ $(realpath -- "$runtime") == "$runtime" && $(stat -c '%u:%a' "$runtime") == "$uid:700" &&
   -S $runtime/bus && ! -L $runtime/bus && $(stat -c '%u' "$runtime/bus") == "$uid" &&
   $(stat -fc %T /sys/fs/cgroup) == cgroup2fs ]] || fail 'invalid user session or cgroup v2'
timeout 5 systemctl --user show-environment >/dev/null || fail 'user manager unavailable'
[[ $(systemctl show "user@$uid.service" -p Delegate --value) == yes ]] || fail 'user manager lacks delegation'
cg=$(systemctl show "user@$uid.service" -p ControlGroup --value)
[[ $cg == /user.slice/* && -r /sys/fs/cgroup$cg/cgroup.controllers ]] || fail 'missing user cgroup'
for controller in memory pids; do
  grep -qw "$controller" "/sys/fs/cgroup$cg/cgroup.controllers" || fail "missing delegated controller: $controller"
done
# Exercise actual user namespace creation with packaged AppArmor policy intact.
timeout 30 rootlesskit --net=none --propagation=rprivate /bin/true || fail 'RootlessKit namespace probe failed'
# The verifier creates its own private daemon, storage and network.
storage=$HOME/.csqa
[[ ! -L $storage ]] || fail 'scratch parent is a symlink'
mkdir -p -m 0700 -- "$storage"
[[ $(realpath -- "$storage") == "$storage" && $(stat -c '%u:%a' "$storage") == "$uid:700" ]] || fail 'invalid scratch parent'
case $(findmnt -n -o FSTYPE --target "$storage") in ''|tmpfs|ramfs) fail 'scratch must be persistent';; esac
df -h "$storage"
dpkg-query -W docker-ce docker-ce-rootless-extras uidmap slirp4netns dbus-user-session
printf 'XDG_RUNTIME_DIR=%s\nDBUS_SESSION_BUS_ADDRESS=%s\nCLEARSHELF_QA_DATA_PARENT=%s\n' "$runtime" "$DBUS_SESSION_BUS_ADDRESS" "$storage" >> "$GITHUB_ENV"
echo 'Hosted rootless prerequisites ready; full guarded QA still mandatory.'
