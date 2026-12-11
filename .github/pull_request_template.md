# Phase 7 PR — owner review record

Complete this record in the PR body or an owner comment after reviewing
the exact candidate. Checkboxes document owner self-review; they are not
GitHub-enforced independent approval. Do not paste credentials, secret
matches, private environment contents or unsanitized evidence.

- PR:
- Owner and review date (UTC):
- Reviewed PR HEAD (full 40-character SHA):
- Base branch and reviewed base SHA:
- PR CI merge-candidate SHA and Actions run URL (distinct from PR HEAD):
- Scope and intended outcome:
- Local evidence (commands, results, and input/commit identity):
- Rollback impact and recovery approach:

## Review checklist

- [ ] I reviewed the complete diff and file inventory, including generated
  files, dependencies and any changes since the previous review.
- [ ] Security-sensitive changes are identified below, or explicitly N/A.
  Include authorization, permissions, dependency manifests and action
  pins, workflows and triggers, mandatory gate logic, verification scripts,
  release and deployment configuration, and A3 rules, manifest, comparator,
  configuration and anchors. No hidden suppressions, weakened thresholds,
  automatic baseline refreshes or skipped mandatory checks.
- [ ] I reviewed sensitive content and artifact/log exposure: no credentials,
  tokens, real configuration, private data or unsanitized evidence are
  included. I reviewed any newly exposed paths or artifacts.
- [ ] The linked GitHub Actions **Required CI Gate** passed on the current
  PR merge candidate. I checked the applicable backend, frontend, A3 and
  security stages; no mandatory check was missing or unexpectedly skipped.
  Guarded Docker QA is main-only and remains required on the resulting
  exact main SHA.
- [ ] I confirmed the effective PR and required-check protections apply
  without bypass. This is owner self-review, not independent approval.
  I acknowledge the lack of separation of duties.

**Security-sensitive findings, disposition and evidence links:**
**Sensitive-content review outcome (sanitized):**
**Open blockers or explicitly accepted residual risks:**

## Merge decision

- Decision: **HOLD / AUTHORIZE MERGE** (select one)
- Authorized PR HEAD SHA:
- Owner and authorization date (UTC):

Merge only the authorized HEAD with applicable CI and protections still
satisfied. A changed HEAD invalidates the record. Verify the PR merge-SHA
CI result for the current base and HEAD; re-review if the integration diff
or relevant evidence changes. After merge, collect the resulting main SHA
and successful exact-SHA main-push evidence, including guarded Docker QA.
This decision authorizes only the PR merge, not publication, signing,
tagging or deployment.
