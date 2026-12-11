# Amendment A3 — Reviewed Security Finding Acceptance

**PROPOSED — owner approval required. Nothing in this package activates an
exception or changes Item 3.1.** Baseline: [37-finding assessment](phase7-filesystem-findings.md)
and [Phase 7 report](phase7-report.md). Strict ESLint remains exit 1, 37
warnings, zero errors. No Item 3.1 PASS or deployment authorization follows
from accepting this amendment.

## Scope and trust assumptions

- **Runtime assets:** Module-relative image build; HTTP routes use an
  in-memory index. The production build tree is read-only and must not be
  overlaid with writable inputs. A standalone build must be trusted and
  quiescent. Canonical and leaf checks do not pin parents or identify hard
  links; this is not protection against a hostile local build writer.
- **QA collection:** Local, currently inactive preparation helper with a
  trusted absolute root, fixed scope and bounded, read-only collection.
  Only run on a trusted, quiescent tree. No approval or scan provenance
  derives from its hashes. Concurrent ancestor replacement and hard links
  are outside that boundary.
- **Temporary fixtures:** Owner-private fresh temporary trees, trusted temp
  parent, fixed or bounded generated names, no browser input. Only explicitly
  created links in negative tests; writes/reads do not use those link paths.
  Same-user hostile mutation is outside the fixture model.
- **Playwright output:** The framework supplies a per-test output directory
  and the basename is fixed. Browser observations reach sanitized summary
  values, never the path. The configured output directory and its ancestors
  must be runner-owned and not symlinked or writable by untrusted actors.
  Exclusive creation checks the leaf, not parents.

## Exact findings

Every row below refers **only** to
`security/detect-non-literal-fs-filename` at its stated line and column.
For symlink creation the two reported path arguments are one diagnostic,
not separate approvals. No authorization extends to a neighboring call,
another rule, a relocated diagnostic or changed source.

### Runtime asset access (5)

| ID | Call site | Operation | Provenance | Containment and controls (plus boundary above) | Proposed disposition |
| --- | --- | --- | --- | --- | --- |
| A3-01 | [12:7](../../frontend/server/assets.mjs#L12) | `realpathSync` | Startup build root | Canonical equality rejects linked roots/ancestors; metadata only, no HTTP influence. | Exact-site false-positive acceptance. |
| A3-02 | [12:39](../../frontend/server/assets.mjs#L12) | `lstatSync` | Same startup root | Does not follow leaf links; requires directory after canonical check. | Exact-site false-positive acceptance. |
| A3-03 | [16:21](../../frontend/server/assets.mjs#L16) | `lstatSync` | Fixed index or enumerated asset | No leaf link following; rejects nonregular input before open. Does not pin ancestors. | Exact-site false-positive acceptance. |
| A3-04 | [19:16](../../frontend/server/assets.mjs#L19) | `openSync` | Same checked index or asset | Read-only, NOFOLLOW on leaf, fstat regular-file and byte limits. NONBLOCK now prevents FIFO substitution from stalling startup; parent mutation remains outside the trusted build boundary. | Separate decision below. |
| A3-05 | [45:23](../../frontend/server/assets.mjs#L45) | `lstatSync` | Fixed assets root or enumerated child directory | Depth bound and directory type check reject leaf links and nondirectories. A later directory open is not atomic with this check. | Separate decision below. |

### QA source collection (6)

| ID | Call site | Operation | Provenance | Containment and controls (plus boundary above) | Proposed disposition |
| --- | --- | --- | --- | --- | --- |
| A3-06 | [50:7](../../frontend/e2e/support/review-inputs.mjs#L50) | `realpathSync` | Normalized caller root | Canonical equality rejects linked roots/ancestors; only metadata. | Exact-site false-positive acceptance. |
| A3-07 | [50:39](../../frontend/e2e/support/review-inputs.mjs#L50) | `lstatSync` | Same caller root | Leaf is not followed; directory required. | Exact-site false-positive acceptance. |
| A3-08 | [68:11](../../frontend/e2e/support/review-inputs.mjs#L68) | `lstatSync` | Successive components of an allowlisted/enumerated relative path | Lexical containment and each component checked for symlinks; no content read. | Exact-site false-positive acceptance. |
| A3-09 | [70:9](../../frontend/e2e/support/review-inputs.mjs#L70) | `realpathSync` | Checked joined target | Requires exact canonical equality; metadata only after component checks. | Exact-site false-positive acceptance. |
| A3-10 | [79:24](../../frontend/e2e/support/review-inputs.mjs#L79) | `openSync` | Checked source/control/package manifest | Previously a FIFO at a fixed control path could hang the collector before fstat; requires local write access, not reachable remotely. NONBLOCK fixes the hang; NOFOLLOW, descriptor type, byte and drift checks remain. Hard links and concurrent ancestor swaps are not ruled out by canonicalization. | Separate decision below. |
| A3-11 | [111:10](../../frontend/e2e/support/review-inputs.mjs#L111) | `lstatSync` | Checked enumerated/allowlisted directory | No leaf link following; directory required before bounded enumeration. Later open is not atomic with the check. | Exact-site false-positive acceptance. |

### Temporary review fixtures (13)

| ID | Call site | Operation | Provenance | Containment and controls (plus boundary above) | Proposed disposition |
| --- | --- | --- | --- | --- | --- |
| A3-12 | [13:3](../../frontend/e2e/support/review-inputs.test.mjs#L13) | `mkdirSync` | put(): parent of fixed/generated synthetic relative path | Recursive creation under fresh root; no linked parent on any put call. | Exact-site false-positive acceptance. |
| A3-13 | [14:3](../../frontend/e2e/support/review-inputs.test.mjs#L14) | `writeFileSync` | put(): same synthetic path | Creates/replaces synthetic content only; no linked fixture path reused by put. | Exact-site false-positive acceptance. |
| A3-14 | [43:78](../../frontend/e2e/support/review-inputs.test.mjs#L43) | `readFileSync` | Name from collector on untouched synthetic fixture | Checks hash against fixture bytes; collector rejected links and traversal. | Exact-site false-positive acceptance. |
| A3-15 | [44:41](../../frontend/e2e/support/review-inputs.test.mjs#L44) | `readFileSync` | Same untouched collector result | Checks exact bytes; same containment and link checks. | Exact-site false-positive acceptance. |
| A3-16 | [68:7](../../frontend/e2e/support/review-inputs.test.mjs#L68) | `mkdirSync` | Parent of one fixed ignored-input test path | Fresh fixture parents; link is created only after mkdir. | Exact-site false-positive acceptance. |
| A3-17 | [69:7](../../frontend/e2e/support/review-inputs.test.mjs#L69) | `symlinkSync` | Intentional ignored-path link to missing synthetic input | Both names under same temp root; broken link probes absence of opening. | Exact-site false-positive acceptance. |
| A3-18 | [79:5](../../frontend/e2e/support/review-inputs.test.mjs#L79) | `symlinkSync` | Finite file/directory/control/package cases | Both paths owned; prior regular control/package removed before link creation; rejection tested. | Exact-site false-positive acceptance. |
| A3-19 | [124:5](../../frontend/e2e/support/review-inputs.test.mjs#L124) | `symlinkSync` | Second private temp root links to first owned fixture | Intentional cross-fixture link; linked root is rejected. | Exact-site false-positive acceptance. |
| A3-20 | [132:5](../../frontend/e2e/support/review-inputs.test.mjs#L132) | `mkdirSync` | Repeated literal directory segment under owned source root | Fresh subtree, recursion exercises accepted depth. | Exact-site false-positive acceptance. |
| A3-21 | [134:5](../../frontend/e2e/support/review-inputs.test.mjs#L134) | `mkdirSync` | Fixed too-deep child of same tree | No links; exercises depth rejection. | Exact-site false-positive acceptance. |
| A3-22 | [147:7](../../frontend/e2e/support/review-inputs.test.mjs#L147) | `mkdirSync` | Bounded numeric suffix under synthetic e2e root | Fresh children, no links; enumeration-budget fixture. | Exact-site false-positive acceptance. |
| A3-23 | [150:7](../../frontend/e2e/support/review-inputs.test.mjs#L150) | `writeFileSync` | Bounded numeric ignored-file suffix under same e2e root | Fresh regular synthetic files; no linked parents. | Exact-site false-positive acceptance. |
| A3-24 | [159:7](../../frontend/e2e/support/review-inputs.test.mjs#L159) | `writeFileSync` | Fixed extra file under same e2e root | Fresh regular file; exercises entry limit. | Exact-site false-positive acceptance. |

### Temporary asset fixtures (12)

| ID | Call site | Operation | Provenance | Containment and controls (plus boundary above) | Proposed disposition |
| --- | --- | --- | --- | --- | --- |
| A3-25 | [13:3](../../frontend/server/assets.test.mjs#L13) | `mkdirSync` | Fixed assets child | Fresh owner-private build root. | Exact-site false-positive acceptance. |
| A3-26 | [14:3](../../frontend/server/assets.test.mjs#L14) | `writeFileSync` | Fixed index child | Fresh regular synthetic HTML. | Exact-site false-positive acceptance. |
| A3-27 | [15:3](../../frontend/server/assets.test.mjs#L15) | `writeFileSync` | Fixed JS asset child | Fresh regular synthetic asset. | Exact-site false-positive acceptance. |
| A3-28 | [22:5](../../frontend/server/assets.test.mjs#L22) | `writeFileSync` | Fixed private.txt outside assets but in fixture | Synthetic sentinel only; not indexed. | Exact-site false-positive acceptance. |
| A3-29 | [30:5](../../frontend/server/assets.test.mjs#L30) | `writeFileSync` | Three literal invalid names from it.each | All are single names within owned assets; no link. | Exact-site false-positive acceptance. |
| A3-30 | [36:5](../../frontend/server/assets.test.mjs#L36) | `symlinkSync` | Fixed file link to synthetic index | Both endpoints under owned root; rejection verified. | Exact-site false-positive acceptance. |
| A3-31 | [42:5](../../frontend/server/assets.test.mjs#L42) | `symlinkSync` | Fixed loop link to own assets directory | Intentional local loop; rejection verified. | Exact-site false-positive acceptance. |
| A3-32 | [48:5](../../frontend/server/assets.test.mjs#L48) | `writeFileSync` | Fixed index in fresh build | Replaces its own regular marker fixture. | Exact-site false-positive acceptance. |
| A3-33 | [54:5](../../frontend/server/assets.test.mjs#L54) | `writeFileSync` | Fixed index in fresh build | Replaces its own regular file with bounded synthetic oversized bytes. | Exact-site false-positive acceptance. |
| A3-34 | [60:5](../../frontend/server/assets.test.mjs#L60) | `writeFileSync` | Fixed large.js child | Fresh regular synthetic asset for size rejection. | Exact-site false-positive acceptance. |
| A3-35 | [67:68](../../frontend/server/assets.test.mjs#L67) | `mkdirSync` | Repeated literal nested component under assets | No links, loop bound fixed; tests depth. | Exact-site false-positive acceptance. |
| A3-36 | [73:36](../../frontend/server/assets.test.mjs#L73) | `mkdirSync` | Bounded numeric suffix under assets | No links; tests entry count. | Exact-site false-positive acceptance. |

### Playwright diagnostic output (1)

| ID | Call site | Operation | Provenance | Containment and controls (plus boundary above) | Proposed disposition |
| --- | --- | --- | --- | --- | --- |
| A3-37 | [14:13](../../frontend/e2e/proxy-csrf-recovery.e2e.ts#L14) | `writeFile` | Framework outputPath plus fixed basename | Previously default truncation could follow a prepositioned leaf link in a locally writable output directory. Exclusive creation now refuses existing files/leaf links, with mode 0600; a linked/replaced ancestor remains outside the owned-runner assumption. | Separate decision below. |

## Separate post-remediation decisions

| ID | Reassessment and evidence | Recommendation |
| --- | --- | --- |
| A3-04 | Asset open is read-only with leaf NOFOLLOW and NONBLOCK; descriptor type/size checks precede reads. Existing asset fixtures reject symlinks and oversize files. The collector FIFO regression exercises the same nonblocking primitive, not a runtime swap race. | Accept the remaining heuristic warning **only** for an immutable production build and trusted local build. No claim of race-safe opens on a writable tree. |
| A3-05 | Directory metadata must report a directory; leaf directory links and excessive nesting are rejected by asset fixtures. Check and traversal are separate operations. | Accept the remaining heuristic warning under the same immutable/trusted build boundary, not for concurrently writable asset directories. |
| A3-10 | Confirmed local FIFO hang was fixed with NONBLOCK before fstat. Bounded subprocess regression supplies a fixed-control FIFO without a writer and requires the collector to reject it. NOFOLLOW and descriptor size/type/drift checks remain. | Accept the residual heuristic warning for the inactive helper in the tested trusted/local scope. Do not record the original FIFO defect as a false positive; any activation against untrusted inputs requires separate review. |
| A3-37 | Exclusive creation with mode 0600 refuses collisions and leaf links. The isolated negative write check verified link-target and existing-file contents were unchanged; this was not an E2E browser rerun. | Accept the remaining heuristic warning only with runner-owned output ancestry. Do not accept it for shared or user-provided output roots. |

Supporting evidence is already recorded in the [Phase 7 report](phase7-report.md):
57/57 targeted and 414/414 full frontend tests, 85.12% lines / 81.05%
branches, and real source-freeze plus rejection fixtures. Review-fixture
coverage includes root and path links, ignored local/hidden files, and
bounded traversal; asset fixtures cover generated-only indexing, link
rejection and size/depth limits. Accepted live Docker preflight evidence
remains separate and unchanged.

## Proposed enforceable policy

Use **one checked-in reviewed-findings manifest and one small comparator**,
not inline suppression comments. ESLint must still execute the existing
full security configuration and scope. Use its structured results (Node
API with the explicit security config and glob `.` from frontend root),
not text filtering, and retain visible results for accepted and failing
findings. Do not count accepted entries as warnings below a raised threshold.

- Group approvals by exact repository-relative file and SHA-256 of its
  entire raw source. Each entry stores approval ID, rule ID, warning
  severity, exact start/end location, diagnostic message ID when present
  and exact message (including operation and argument indexes). The source
  hash intentionally expires every entry in an edited file, including when
  path validation or data flow outside the call line changes. Obtain the
  exact diagnostic tuples from a fresh structured scan of these pinned
  sources and match them to approved IDs; never auto-accept scan output.
- Fail closed on any ESLint error, fatal/config failure, malformed or
  missing report/manifest, omitted reviewed file, duplicate or ambiguous
  key, or mismatched file hash. Require a one-to-one match: any unapproved,
  new, moved or changed diagnostic fails; any approved entry not emitted
  fails as stale. Unrelated warnings always fail. Require explicit approval
  for manifest edits and control/config changes. Approval metadata in a
  manifest is a review record, not an authentication mechanism: enforce
  review of the comparator, manifest and lint wiring in the protected
  change path before consuming a result as acceptance evidence.
- Inspect both emitted and suppressed messages from the ESLint API so new
  inline suppressions cannot hide findings. Hidden security-rule findings
  always fail and cannot be matched to the manifest. Do not add or extend
  existing nonsecurity inline directives; either bind any pre-existing
  nonsecurity suppression to its exact unchanged source/site and prior
  approval, or surface it as a separate blocker. Do not silently accept
  diagnostics introduced by changing inline-config behavior.
- Bind the lint configs, dependency lock and reviewed site files to the
  reviewed baseline; verify locked tooling is the tooling actually loaded.
  Check relevant trust-boundary evidence as part of approval and guarded
  readiness: re-review changes to the runtime caller, routing, images or
  mounts, collector callers and fixture construction, diagnostic writer or
  Playwright output configuration. For frontend-local boundary inputs use
  exact hashes; deployment inputs outside the frontend-only QA image are
  separate pre-run review evidence, not claims of image-internal coverage.
  Never use this gate as proof that a deployment satisfies these assumptions.
- Keep raw ESLint available for diagnosis. No globs in the manifest, new
  ignores, rule severities/changes, warning budgets, or automatic baseline
  refresh. The proposal changes only how exact reviewed findings are
  adjudicated after the unfiltered scan.

### Reviewed source and boundary anchors

SHA-256 pins below identify the current review package inputs; they are
not an active manifest or a promise of unchanged future tooling.

```text
252b4cc5189aec1f84c7dde18a2a7d14bdf596d71b73785cd8797ae9aec495ef  frontend/server/assets.mjs
4d79bfda448539dfce118d2275fe3fbf675ddb636ea7579f79ca3df8eb35f603  frontend/server/assets.test.mjs
e27d6e7c3c6dcccc4178a8b14dca71f967a554b0b5f5568b91f22db5b8922f0c  frontend/server/start.mjs
9f71771b3e73a6b583a9a1dfa86f15798674a04f9de8dc144ad81d6b024a13d2  frontend/server/app.mjs
269d81e7f2983c4cbc5dfa498456fec2355f0fa4c3440db55648b2f2c7394e56  frontend/e2e/proxy-csrf-recovery.e2e.ts
c0f229fb8e90552cd77457bb84406310062bdc9e8a75ce6eb69d57f895742da5  frontend/e2e/support/review-inputs.mjs
7c7be193a8eb11c0025bc92549c153da7a46ae1265eb683fe943a5720c1d386c  frontend/e2e/support/review-inputs.test.mjs
8d1a55b0fbb09137089d3abf1ceb1d78bc6fd3d5915baa008ad3424b3f2de045  frontend/e2e/support/4c4-diagnostics.mjs
0bbb3a8517fa616f462a9385989d3be5469a8c1f15f7e40b4eb2656061481860  frontend/playwright.config.ts
5a5ed0d6eac44dcfc2dd679a85dc5b7bfa525a0a6105f7557664ade09acc1ad9  frontend/eslint.config.js
257509a2327b2a9fa38cd52983b885c80a741ddb7d8a049c4eb226bf4c12abfc  frontend/eslint.security.config.js
4f2fef384d195a412ae5db60719e55f97f2e174d21aeadce485b69a27b5728d6  frontend/package-lock.json
9cd5c90ef6dec495214f44f7ebc4deec73bc12f679a2c604947b8efa887c40d9  frontend/Dockerfile
733082b43bdde619a8dbf126961288e5d17f95ace917393213ee13ead9e4ffe2  deploy/compose.prod.yml
```

## Owner approval matrix

| Decision | IDs / scope | Recommended decision | Status |
| --- | --- | --- | --- |
| False positives — assets | A3-01–03 | Accept exact sites under runtime boundary | Pending |
| False positives — collector | A3-06–09, A3-11 | Accept exact sites under local/inactive boundary | Pending |
| False positives — temporary fixtures | A3-12–36 | Accept exact sites under owned-fixture boundary | Pending |
| Fixed asset reads and traversal | A3-04 and A3-05 (each independently) | Accept residual warnings subject to runtime boundary | Pending |
| Fixed collector FIFO | A3-10 | Accept residual warning, preserve regression and scope restriction | Pending |
| Hardened diagnostic write | A3-37 | Accept residual warning subject to output ancestry boundary | Pending |
| Policy and implementation | Comparator, manifest, local/guarded lint wiring, offline tests and report update | Approve explicitly; separately approve any extra scope exposed by baseline mismatch | Pending |

An owner may approve listed IDs or reject individual rows; unapproved rows
continue to fail. Activation is separate from this proposal: approve the
policy and implementation scope as well as the IDs. Even after activation,
full guarded Docker/JaCoCo evidence still needs its own verification.

## Implementation sequence — only after approval

1. Confirm the approved ID set, expected hashes and toolchain, and compare a
   fresh structured baseline to all 37 rows. Stop on drift or additional
   diagnostics; do not widen approvals to fit a new baseline.
2. Add the manifest, comparator and focused tests under an already frozen
   frontend path (e.g. `frontend/test/`). Store only approved rows. Keep the
   existing security config and wire the existing `npm run lint:security`
   entry point to the comparator; guarded verification already invokes
   that entry point and should require no runner redesign. If wiring needs
   an unapproved verifier or build-context change, stop for scope review.
3. Test exact acceptance and fail-closed behavior: unrelated rule, same-site
   changed argument/message, edited source, moved/copied finding, stale or
   missing diagnostic, duplicate key, absent report, suppressed finding,
   lint/config/process failure and unapproved ID. Verify accepted findings
   remain printed with their approval IDs, and capture the raw lint count
   separately from policy exit status.
4. Run targeted and mandatory local frontend checks and real source-freeze
   validation without Docker. Verify the actual snapshot includes the
   comparator and manifest; prove the snapshot and ordinary tree apply the
   same policy. Reconcile the Phase 7 report without changing prior evidence
   or claiming guarded Docker PASS.
