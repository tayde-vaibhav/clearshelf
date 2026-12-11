# Phase 7 OCI target architecture

This target is not a live deployment or cloud-readiness acceptance.

```text
Browser -> shared HTTPS edge -> private Node web -> private Spring API -> MongoDB
                         |             |
                approved path prefix   static build and CSP nonce
```

The edge routes the application prefix and is the only public ingress.
The web hop uses an explicit authenticated or exclusive proxy identity.
The backend accepts forwarding metadata only from the configured private web
hop; malformed or forged forwarding metadata fails closed. Cookies are
path-scoped and production transport is secure. Untrusted applications must
use distinct origins. Private and management routes are not public.

Release preparation builds and verifies an exact-commit ARM64 pair.
Deployment separately verifies image digests, attestations and signed
authorization before loading it. Use bounded startup, health checks and a
previously authorized rollback pair. Persistent state needs off-host backup
and an isolated restore rehearsal before production changes.

Capacity, entitlement, recovery access, ingress and live rollback evidence
remain separate admission gates. See the [ADR](phase7-deployment-adr.md) and
[Phase 7 report](../qa/phase7-report.md).
