# Amendment A4 — Solo Maintainer Governance

**Status: owner-approved on 11 December 2026; documentation only.**
GitHub enforcement has not yet been verified.
Applies to Phase 7 integration into `main`. This amendment defines the
review model; it does not satisfy Item 3.2, change GitHub settings, or
authorize publication or deployment.

## Integration policy

| Control | Required outcome |
| --- | --- |
| Mandatory PR | All changes to `main` go through a pull request. Protect the branch against direct pushes and ordinary owner/admin bypass. If effective protection cannot be demonstrated, do not treat a merge as compliant. |
| Independent approval count | **0 required.** Do not require CODEOWNERS or last-push approval while there is no independent reviewer. Voluntary independent review is not an integration prerequisite. |
| Other branch protections | Retain conversation resolution, deletion and force-push restrictions. Target no bypass actors; verify the effective rules and bypass settings before integration. Review strict up-to-date branch compatibility before proposing settings changes. |
| Owner self-review | Use the [PR owner-review template](../../.github/pull_request_template.md) to record findings, evidence, decision and affirmative merge authorization for an exact PR HEAD SHA. A PR body or comment records the decision; it is not a GitHub approving review and is not enforced by the required CI check. |
| GitHub-enforced CI | Require the GitHub Actions **Required CI Gate** on PRs to `main`; verify its app binding, effective rules and bypass settings. Failed, missing, stale, cancelled or unexpectedly skipped mandatory checks are not acceptance evidence. Do not require the main-only Docker job directly on PRs. |
| Changes after review | A new PR HEAD invalidates the prior review and merge authorization. Re-review the changed diff and authorize the new SHA. If the base changes, recheck the effective merge diff and require successful CI on the updated merge candidate before merging; renew authorization if the reviewed integration evidence no longer applies. |
| Separate release authorization | PR CI and merge authorization do not authorize a release. The actual resulting main SHA must pass the existing exact-main release checks, including guarded Docker QA. Keep owner-controlled publication approval, immutable artifact checks and deployment admission unchanged. |

## Unchanged technical gates

- Preserve every Item 3.2 requirement: PR and main-push workflows, least
  permissions, concurrency, caching, backend Testcontainers/Maven/JaCoCo,
  frontend lint/typechecks/tests/coverage/build, SpotBugs/FindSecBugs,
  production npm audit at high severity, dependency and secret scans, and
  verified full-SHA third-party action pins. Untrusted PRs receive no
  release credentials or write privileges.
- Preserve [Amendment A3](phase7-amendment-a3.md): raw ESLint findings remain
  visible; only exact reviewed findings and the separately approved
  nonsecurity directive may be accepted. Changes to rules, reviewed
  manifests, comparator, trust-boundary inputs or CI wiring require
  explicit owner review; merging a PR does not renew or expand A3 approvals.
- Preserve [exact-main release gate verification](../../scripts/check-release-gates.sh):
  a green PR merge candidate is not a green main push. Use the completed
  main push suite and expected applicable check runs for the exact current
  main SHA. Do not replace them with a neighboring SHA or an unrelated run.
- Before closing Item 3.2, capture sanitized evidence of effective
  PR-required rules, CI app binding, bypass posture, successful PR and
  exact-main runs, hosted runner compatibility and verified action pins.
  If repository plan or settings prevent enforcement, record the gap and
  keep the enforcement criterion blocked rather than substituting self-review.

## Owner-accepted residual risk

There is **no separation of duties**: the same owner may author, review,
merge and later authorize release, and can potentially alter governance
settings. CI validates configured checks, not the quality or independence
of review; it can also miss issues outside its rule coverage. Documented
SHA-bound review, enforced PR CI, no routine bypass, and separate
exact-main release evidence reduce but do not eliminate this risk. Record
owner acknowledgment in the PR; never describe owner self-review as
independent approval. Reconsider independent review when a trusted
reviewer becomes available.
