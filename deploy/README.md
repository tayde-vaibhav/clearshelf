# ClearShelf deployment candidate

Phase 7 accepts the containerization design and documented local AMD64
scope (Items 1.1–1.5), and local deployment preparation (Items 2.1–2.5).
This does not establish ARM64, cloud readiness or a live deployment.

- [Base Compose](compose.prod.yml) and [path overlay](compose.path.yml)
  describe the production candidate; [local overlay](compose.path-local.yml)
  supports isolated local path-mode validation. Populate only approved image
  digests and provide secrets through private configuration. The deployment
  environment example contains placeholders, not usable credentials.
- The shared HTTPS edge routes only the ClearShelf prefix to its private Node
  service; the frontend serves static assets with per-response CSP nonces and
  routes API traffic to a private backend. Both proxy hops have explicit trust
  boundaries. Database and backend ports must not be published.
- Root-path development behavior is preserved. The demo profile validates
  explicit account credentials, uses TLS-origin restrictions and does not
  silently replace existing catalogue data or stored password hashes.
- The [guarded verifier](../scripts/verify-docker-guarded.sh) is the single
  owner entry point for Docker QA. It requires a qualified unprivileged
  rootless runtime and does not operate on existing Docker workloads. The
  accepted run is summarized in the [Phase 7 report](../docs/qa/phase7-report.md).

Use the [deployment ADR](../docs/architecture/phase7-deployment-adr.md) and
[release contract](release-publishing.md) for release gates. This document
does not authorize deployment, resource changes or publication.
