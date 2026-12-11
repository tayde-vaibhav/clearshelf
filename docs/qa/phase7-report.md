# Phase 7 acceptance and outstanding gates

**13/38 items accepted in their documented scopes.** This is a sanitized
summary; raw owner and infrastructure evidence is retained privately.

| Item(s) | Status |
| --- | --- |
| 0.1–0.2 | Closed and accepted: [UAT](uat-report.md) and owner platform inventory. |
| 0.3–0.4 | Blocked: cloud entitlement/capacity and live platform admission unresolved; local architecture documented. |
| 1.1–1.5 | Accepted for planning and documented local AMD64 scope. |
| 2.1–2.5 | Accepted; Group 2 local preparation complete. |
| 3.1 | Passed: full guarded Docker verification, final exit 0. |
| 3.2 | Blocked: successful hosted PR merge-SHA and exact-main CI, security scanner and guarded Docker evidence pending. |
| 3.3–3.5 | Native ARM64 build/scan and release implementation prepared; live artifacts, dependency controls and candidate approval remain gated. |
| 4.1–4.8 | Partial platform preparation; live admission, backup/restore and operational evidence not accepted. |
| 5.1–5.5 | Release/authorization implementation or contracts partially prepared; no live production authorization or publication acceptance. |
| 6.1–6.6 | No healthy deployment, production UAT or final handoff accepted. |

## Accepted Item 3.1 evidence

Runtime limits, both TCP probes, Ryuk and seven owned MongoDB containers
passed in the isolated verifier. Backend Maven verified **472 tests**, no
failures, errors or skips. JaCoCo enforced all thresholds: bundle 80% lines
and branches, selected classes 80% lines and security package 80% lines /
75% branches. Exact achieved backend ratios were not retained in the log.

Frontend verified **414/414 tests** across **26 files**, plus lint, both
typechecks and production build. Coverage: **85.33% statements, 81.05%
branches, 76.47% functions and 85.12% lines**. [A3](phase7-amendment-a3.md)
accepted 37 reviewed raw warnings and one separately approved nonsecurity
suppression, with zero unmatched or stale findings. All 206 frozen source
records matched; Docker and scratch inventories reconciled.

## Item 3.2 and governance

Local PR/main CI and fail-closed policy checks passed offline. Owner evidence
confirms mandatory PR integration, zero routine bypass actors, zero
mandatory independent approvals and the required GitHub Actions check under
[A4](phase7-amendment-a4.md). The corrected Trivy action is pinned to a
reviewed upstream commit; live hosted scanner and exact-SHA run evidence
remain pending. Publication and deployment remain separately gated.
