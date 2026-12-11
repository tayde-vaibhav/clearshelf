# Item 3.1 filesystem findings assessment

One row per strict-lint diagnostic (37 total). Location links use the assessed,
post-fix source. A false positive here means no demonstrated untrusted path
flow **within the stated boundary**, not that a nonliteral path was mislabeled
or that the underlying operation is safe in an adversarial filesystem.
Group boundary notes apply to each row below.

## Runtime asset access (5)

**R:** Startup reads only the module-relative build directory; production copies the build into the image and uses a read-only root. HTTP requests use the in-memory index, not disk. Local standalone execution assumes a trusted build and no concurrent writer. Internal paths come from fixed names or depth/entry-bounded directory enumeration with basename and extension checks. A hostile local writer can still race parent checks; these calls are not a sandbox.

| Location | Operation | Path provenance | Containment, symlinks, exploitability and controls (plus group boundary) | Classification and disposition |
| --- | --- | --- | --- | --- |
| [12:7](../../frontend/server/assets.mjs#L12) | `realpathSync` | Startup build root | Canonical equality rejects linked roots/ancestors; metadata only, no HTTP influence. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [12:39](../../frontend/server/assets.mjs#L12) | `lstatSync` | Same startup root | Does not follow leaf links; requires directory after canonical check. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [16:21](../../frontend/server/assets.mjs#L16) | `lstatSync` | Fixed index or enumerated asset | No leaf link following; rejects nonregular input before open. Does not pin ancestors. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [19:16](../../frontend/server/assets.mjs#L19) | `openSync` | Same checked index or asset | Read-only, NOFOLLOW on leaf, fstat regular-file and byte limits. NONBLOCK now prevents FIFO substitution from stalling startup; parent mutation remains outside the trusted build boundary. | Security hardening opportunity. Hardening applied; reassess residual boundary before any disposition. |
| [45:23](../../frontend/server/assets.mjs#L45) | `lstatSync` | Fixed assets root or enumerated child directory | Depth bound and directory type check reject leaf links and nondirectories. A later directory open is not atomic with this check. | Security hardening opportunity. Hardening applied; reassess residual boundary before any disposition. |

## QA source collection (6)

**Q:** Inactive, local preparation helper (current call sites are tests); trusted absolute repository root, fixed source/config/package roots and extension scope. No network, shell, environment or writes; returned content/hashes are not acceptance evidence. Relative-path/component validation, canonical equality and bounded traversal apply. Not safe as a collector over an adversarial concurrently writable checkout; use a trusted, quiescent tree.

| Location | Operation | Path provenance | Containment, symlinks, exploitability and controls (plus group boundary) | Classification and disposition |
| --- | --- | --- | --- | --- |
| [50:7](../../frontend/e2e/support/review-inputs.mjs#L50) | `realpathSync` | Normalized caller root | Canonical equality rejects linked roots/ancestors; only metadata. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [50:39](../../frontend/e2e/support/review-inputs.mjs#L50) | `lstatSync` | Same caller root | Leaf is not followed; directory required. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [68:11](../../frontend/e2e/support/review-inputs.mjs#L68) | `lstatSync` | Successive components of an allowlisted/enumerated relative path | Lexical containment and each component checked for symlinks; no content read. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [70:9](../../frontend/e2e/support/review-inputs.mjs#L70) | `realpathSync` | Checked joined target | Requires exact canonical equality; metadata only after component checks. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [79:24](../../frontend/e2e/support/review-inputs.mjs#L79) | `openSync` | Checked source/control/package manifest | Previously a FIFO at a fixed control path could hang the collector before fstat; requires local write access, not reachable remotely. NONBLOCK fixes the hang; NOFOLLOW, descriptor type, byte and drift checks remain. Hard links and concurrent ancestor swaps are not ruled out by canonicalization. | Confirmed vulnerability. Fixed; retain regression and separately review residual warning. |
| [111:10](../../frontend/e2e/support/review-inputs.mjs#L111) | `lstatSync` | Checked enumerated/allowlisted directory | No leaf link following; directory required before bounded enumeration. Later open is not atomic with the check. | Verified false positive. Retain controls; eligible for exact-site owner review. |

## Temporary review fixtures (13)

**TQ:** Synthetic, owner-private mkdtemp repository (trusted runner/temp parent). No browser, external or real config paths. Reads/writes can follow links at the OS level, but no links exist in those paths in the specific fixture flows. Intentional links have explicit locations under owned roots and their targets are not opened by symlinkSync; teardown owns only these roots.

| Location | Operation | Path provenance | Containment, symlinks, exploitability and controls (plus group boundary) | Classification and disposition |
| --- | --- | --- | --- | --- |
| [13:3](../../frontend/e2e/support/review-inputs.test.mjs#L13) | `mkdirSync` | put(): parent of fixed/generated synthetic relative path | Recursive creation under fresh root; no linked parent on any put call. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [14:3](../../frontend/e2e/support/review-inputs.test.mjs#L14) | `writeFileSync` | put(): same synthetic path | Creates/replaces synthetic content only; no linked fixture path reused by put. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [43:78](../../frontend/e2e/support/review-inputs.test.mjs#L43) | `readFileSync` | Name from collector on untouched synthetic fixture | Checks hash against fixture bytes; collector rejected links and traversal. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [44:41](../../frontend/e2e/support/review-inputs.test.mjs#L44) | `readFileSync` | Same untouched collector result | Checks exact bytes; same containment and link checks. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [68:7](../../frontend/e2e/support/review-inputs.test.mjs#L68) | `mkdirSync` | Parent of one fixed ignored-input test path | Fresh fixture parents; link is created only after mkdir. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [69:7](../../frontend/e2e/support/review-inputs.test.mjs#L69) | `symlinkSync` | Intentional ignored-path link to missing synthetic input | Both names under same temp root; broken link probes absence of opening. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [79:5](../../frontend/e2e/support/review-inputs.test.mjs#L79) | `symlinkSync` | Finite file/directory/control/package cases | Both paths owned; prior regular control/package removed before link creation; rejection tested. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [124:5](../../frontend/e2e/support/review-inputs.test.mjs#L124) | `symlinkSync` | Second private temp root links to first owned fixture | Intentional cross-fixture link; linked root is rejected. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [132:5](../../frontend/e2e/support/review-inputs.test.mjs#L132) | `mkdirSync` | Repeated literal directory segment under owned source root | Fresh subtree, recursion exercises accepted depth. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [134:5](../../frontend/e2e/support/review-inputs.test.mjs#L134) | `mkdirSync` | Fixed too-deep child of same tree | No links; exercises depth rejection. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [147:7](../../frontend/e2e/support/review-inputs.test.mjs#L147) | `mkdirSync` | Bounded numeric suffix under synthetic e2e root | Fresh children, no links; enumeration-budget fixture. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [150:7](../../frontend/e2e/support/review-inputs.test.mjs#L150) | `writeFileSync` | Bounded numeric ignored-file suffix under same e2e root | Fresh regular synthetic files; no linked parents. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [159:7](../../frontend/e2e/support/review-inputs.test.mjs#L159) | `writeFileSync` | Fixed extra file under same e2e root | Fresh regular file; exercises entry limit. | Verified false positive. Retain controls; eligible for exact-site owner review. |

## Temporary asset fixtures (12)

**TA:** Synthetic mkdtemp build with owned teardown; trusted temp parent. All components are fixed or generated from finite cases/bounded counters. No external input, or linked parents on write/mkdir paths. Deliberate links are isolated to their tests; loadBuild rejection is asserted.

| Location | Operation | Path provenance | Containment, symlinks, exploitability and controls (plus group boundary) | Classification and disposition |
| --- | --- | --- | --- | --- |
| [13:3](../../frontend/server/assets.test.mjs#L13) | `mkdirSync` | Fixed assets child | Fresh owner-private build root. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [14:3](../../frontend/server/assets.test.mjs#L14) | `writeFileSync` | Fixed index child | Fresh regular synthetic HTML. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [15:3](../../frontend/server/assets.test.mjs#L15) | `writeFileSync` | Fixed JS asset child | Fresh regular synthetic asset. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [22:5](../../frontend/server/assets.test.mjs#L22) | `writeFileSync` | Fixed private.txt outside assets but in fixture | Synthetic sentinel only; not indexed. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [30:5](../../frontend/server/assets.test.mjs#L30) | `writeFileSync` | Three literal invalid names from it.each | All are single names within owned assets; no link. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [36:5](../../frontend/server/assets.test.mjs#L36) | `symlinkSync` | Fixed file link to synthetic index | Both endpoints under owned root; rejection verified. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [42:5](../../frontend/server/assets.test.mjs#L42) | `symlinkSync` | Fixed loop link to own assets directory | Intentional local loop; rejection verified. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [48:5](../../frontend/server/assets.test.mjs#L48) | `writeFileSync` | Fixed index in fresh build | Replaces its own regular marker fixture. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [54:5](../../frontend/server/assets.test.mjs#L54) | `writeFileSync` | Fixed index in fresh build | Replaces its own regular file with bounded synthetic oversized bytes. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [60:5](../../frontend/server/assets.test.mjs#L60) | `writeFileSync` | Fixed large.js child | Fresh regular synthetic asset for size rejection. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [67:68](../../frontend/server/assets.test.mjs#L67) | `mkdirSync` | Repeated literal nested component under assets | No links, loop bound fixed; tests depth. | Verified false positive. Retain controls; eligible for exact-site owner review. |
| [73:36](../../frontend/server/assets.test.mjs#L73) | `mkdirSync` | Bounded numeric suffix under assets | No links; tests entry count. | Verified false positive. Retain controls; eligible for exact-site owner review. |

## Playwright diagnostic output (1)

**P:** Browser data feeds sanitized counters/statuses only, not the path. Fixed basename in Playwright's test-specific output directory under runner-owned test-results; lexical containment is not symlink containment. Trusted output ancestry remains required.

| Location | Operation | Path provenance | Containment, symlinks, exploitability and controls (plus group boundary) | Classification and disposition |
| --- | --- | --- | --- | --- |
| [14:13](../../frontend/e2e/proxy-csrf-recovery.e2e.ts#L14) | `writeFile` | Framework outputPath plus fixed basename | Previously default truncation could follow a prepositioned leaf link in a locally writable output directory. Exclusive creation now refuses existing files/leaf links, with mode 0600; a linked/replaced ancestor remains outside the owned-runner assumption. | Security hardening opportunity. Hardening applied; reassess residual boundary before any disposition. |

## Owner decision proposed (not applied)

- Review the 33 verified false positives by exact diagnostic site and rule ID.
  If approved, prefer a review record keyed to file, rule, operation and
  reviewed statement/context fingerprint that fails on new or changed
  diagnostics; do not approve a file glob, disable the rule, raise the
  warning budget or accept unrelated diagnostics.
- Review the other four sites separately after the fixes. Do not treat
  prechecks as race-free: read-only runtime assets and owned QA paths are
  prerequisites. Reopen review if a mutable mount, externally supplied
  root, or shared output ancestor is introduced.
- No lint disposition, exclusion, suppression or gate change is applied.
