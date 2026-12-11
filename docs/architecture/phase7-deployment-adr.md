# ADR: Phase 7 application architecture and immutable releases

**Decision:** Reuse the Java backend, Node web runtime and MongoDB. Build a
backend/web image pair from one reviewed source commit and deploy immutable
digests together. Use an existing shared HTTPS edge only with authenticated
or verifiably exclusive proxy connections and equally trusted sibling apps.

| Decision | Reason and remaining check |
| --- | --- |
| Path-based routing | One edge can host trusted apps. Preserve root-path development; normalize redirects, scope cookies and validate forwarding headers fail closed. Same-origin applications are not isolated by cookie path alone. |
| Private service networks | Only the edge reaches the web hop; backend and database ports are not public. Verify effective network and ingress restrictions before deployment. |
| Node serves built assets | Preserve per-response CSP nonce, asset containment, and deep linking. Use immutable build assets in production. |
| Immutable release pair | Bind tested images and attestations to the exact main commit; rollback uses a previously authorized compatible pair. |
| Separate publication and deployment approval | Public artifacts are not deploy authorization. Verify signatures, replay controls, private health and rollback independently. |

Under [A4](../qa/phase7-amendment-a4.md), integrate through a protected PR with
GitHub-enforced CI and exact-HEAD owner self-review. Preserve
[A3](../qa/phase7-amendment-a3.md) and exact-main release gates. See the
[release contract](../../deploy/release-publishing.md) and
[Phase 7 report](../qa/phase7-report.md) for accepted scope and open gates.
