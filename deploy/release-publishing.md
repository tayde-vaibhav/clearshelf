# Reviewed ARM64 release contract

Publication is separately authorized. The protected-main workflow requires
the current exact main SHA and successful checks from that commit's main-push
suite: Backend tests and JaCoCo, Frontend lint, build and tests, Docker-only
release QA, and Required CI Gate. PR success is not a substitute. The expected
nonsecret Actions variable is RELEASE_GATE_WORKFLOWS with literal JSON
value `["backend-ci.yml"]`. Additional basenames require separate review.

The implementation prepares a native ARM64 image pair, scans vulnerabilities
and secrets and performs local health/smoke checks. Treat review artifacts
as potentially public; inspect build contexts, outputs, SBOMs and unresolved
findings before any authorized upload. Review the exact source SHA, prepare
run and bundle SHA-256. Publication must use the approved bundle, not rebuild
it. An interrupted upload is not acceptance of a release pair.

The [contract implementation](../scripts/release-contract.mjs) binds the
strict release manifest to one SHA and an immutable Linux ARM64 backend/web
digest pair. Verify per-image SLSA provenance and signed SPDX SBOMs with
the [attestation verifier](../scripts/verify-release-attestations.sh) and its
exact digest, source repository, workflow, ref and GitHub-hosted runner checks.
A supported CLI with the required provenance flags is mandatory.

A release manifest is not deployment authority. Deployment requires a
separately approved numeric release ID and an owner-signed authorization
over exact manifest bytes, with a bounded lifetime and replay protection.
Signing keys never belong in CI or the repository. No publication, signing
or deployment results are claimed here.
