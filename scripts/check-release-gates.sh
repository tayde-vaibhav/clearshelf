#!/usr/bin/env bash
set -euo pipefail

# The owner configures the release-only workflow list after auditing exact jobs,
# including Docker-only QA and security.
: "${RELEASE_GATE_WORKFLOWS:?Missing owner-reviewed release gate workflow list}"
jq -e 'type == "array" and index("backend-ci.yml") != null and length == (unique | length)
  and all(.[]; type == "string" and test("^[a-zA-Z0-9_-]+\\.ya?ml$") and . != "publish-release.yml")' \
  <<< "$RELEASE_GATE_WORKFLOWS" >/dev/null

repo=tayde-vaibhav/clearshelf
[[ $GITHUB_SHA =~ ^[0-9a-f]{40}$ ]]
[[ $(gh api "repos/$repo/git/ref/heads/main" --jq .object.sha) == "$GITHUB_SHA" ]]
rules=$(gh api --paginate --slurp "repos/$repo/rules/branches/main?per_page=100")
checks=$(jq -ec '[.[][] | select(.type == "required_status_checks") |
  .parameters.required_status_checks[]] | unique | select(length > 0)' <<< "$rules")
jq -e 'any(.[]; .context == "Required CI Gate" and .integration_id == 15368)' <<< "$checks" >/dev/null
suites='[]'
main_suite=
while IFS= read -r workflow; do
  runs=$(gh api "repos/$repo/actions/workflows/$workflow/runs?branch=main&event=push&head_sha=$GITHUB_SHA")
  suite=$(jq -er --arg sha "$GITHUB_SHA" '.workflow_runs[0] |
    select(.head_sha == $sha and .head_branch == "main" and .event == "push"
      and .status == "completed" and .conclusion == "success") | .check_suite_id | numbers' <<< "$runs")
  suites=$(jq -c --argjson suite "$suite" '. + [$suite]' <<< "$suites")
  if [[ $workflow == backend-ci.yml ]]; then main_suite=$suite; fi
done < <(jq -r '.[]' <<< "$RELEASE_GATE_WORKFLOWS")

runs=$(gh api --paginate --slurp "repos/$repo/commits/$GITHUB_SHA/check-runs?filter=latest&per_page=100")
jq -e --argjson required "$checks" --argjson suites "$suites" --argjson main_suite "$main_suite" '
  [.[].check_runs[]] as $runs |
  all(["Backend tests and JaCoCo", "Frontend lint, build and tests",
       "Docker-only release QA", "Required CI Gate"][]; . as $name |
    [$runs[] | select(.name == $name and .check_suite.id == $main_suite)] |
    length == 1 and (.[0] | .status == "completed" and .conclusion == "success"
      and .app.slug == "github-actions" and .app.id == 15368))
  and all($required[]; . as $rule |
    [$runs[] | select(.name == $rule.context)] as $matched |
    ($matched | length) == 1 and
    ($matched[0] | .conclusion == "success" and .status == "completed" and
      .app.slug == "github-actions" and
      ($rule.integration_id == null or .app.id == $rule.integration_id) and
      (.check_suite.id as $suite | $suites | index($suite) != null)))' <<< "$runs" >/dev/null

# Recheck after resolving all protection and check-suite evidence.
[[ $(gh api "repos/$repo/git/ref/heads/main" --jq .object.sha) == "$GITHUB_SHA" ]]
