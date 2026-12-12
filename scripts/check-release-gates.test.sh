#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
fixture=$(mktemp -d)
trap 'rm -rf "$fixture"' EXIT
export PATH="$fixture:$PATH"
export MAIN_PROBE_MARKER="$fixture/main-probed"
export GITHUB_SHA=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa
export RELEASE_GATE_WORKFLOWS='["backend-ci.yml"]'
cat > "$fixture/gh" <<'MOCK'
#!/usr/bin/env bash
set -euo pipefail
case "$*" in
  *git/ref/*)
    if [[ -e $MAIN_PROBE_MARKER ]]; then echo "${LATE_MAIN_SHA:-${MAIN_SHA:-$GITHUB_SHA}}"
    else touch "$MAIN_PROBE_MARKER"; echo "${MAIN_SHA:-$GITHUB_SHA}"; fi ;;
  *rules/branches/*)
    jq -n --argjson id "${RULE_PROVIDER:-15368}" '[[{type:"required_status_checks",
      parameters:{required_status_checks:[{context:"Required CI Gate", integration_id:$id}]}}]]' ;;
  *actions/workflows/backend-ci.yml*)
    jq -n --arg sha "${RUN_SHA:-$GITHUB_SHA}" --arg event "${RUN_EVENT:-push}" \
      '{workflow_runs:[{head_sha:$sha,head_branch:"main",event:$event,status:"completed",conclusion:"success",check_suite_id:42}]}' ;;
  *check-runs*)
    jq -n --arg result "${DOCKER_RESULT:-success}" --argjson suite "${DOCKER_SUITE:-42}" --argjson provider "${CHECK_PROVIDER:-15368}" '
      [{check_runs: [ ["Backend tests and JaCoCo", "Frontend lint, build and tests",
        "Required CI Gate", "Docker-only release QA"][] | {
        name: ., status:"completed", conclusion:(if . == "Docker-only release QA" then $result else "success" end),
        check_suite:{id:(if . == "Docker-only release QA" then $suite else 42 end)},
        app:{slug:"github-actions",id:$provider}} ]}]' ;;
  *) exit 9 ;;
esac
MOCK
chmod +x "$fixture/gh"
bash scripts/check-release-gates.sh
reject() {
  rm -f -- "$MAIN_PROBE_MARKER"
  if env "$@" bash scripts/check-release-gates.sh >/dev/null 2>&1; then
    echo "Unexpected acceptance: $*" >&2
    exit 1
  fi
}
reject DOCKER_RESULT=skipped
reject DOCKER_RESULT=failure
reject DOCKER_SUITE=99
reject MAIN_SHA=bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb
reject RELEASE_GATE_WORKFLOWS='["unrelated.yml"]'
reject RULE_PROVIDER=null
reject RULE_PROVIDER=123
reject CHECK_PROVIDER=123
reject RUN_EVENT=pull_request
reject RUN_SHA=bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb
reject LATE_MAIN_SHA=bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb
echo 'Release gate fixtures: 12/12 passed'
