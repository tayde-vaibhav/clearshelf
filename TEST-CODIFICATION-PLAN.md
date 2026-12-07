# Test codification roadmap

## Approval and current status

Roadmap approved by the user on 2026-11-08. This document records the approved
design and proposed I7/I8 scope additions. Approval covers this plan document;
it is not authorization to implement every task, run tests, install tools,
download dependencies/images/advisories, or start/stop services.

I1 traceability is complete at commit `0cf1894`: all 44 primary A-H checklist
items were mapped, with 23 having committed suite/runner coverage, 15 partial
and 6 manual/ad-hoc only. Those classifications are not fresh test results,
coverage percentages or a claim that every checklist assertion is automated.
I2 and I3 are now complete; I4-I8 execution remains individually gated.

I2 implementation and the listed documentation updates were approved on
2026-11-09. The candidate now adds Boot-managed, test-scoped container support,
imports owned service connections into all full Boot contexts, removes the
external test-URI prerequisite, and adds isolation/real-persistence regressions.
Existing assertions and mocks are preserved. Runtime isolation, actual
unavailable-Docker acceptance and fresh-clone verification of the user's
committed candidate `9e38c62` now pass as detailed below. I2 status: PASSED.

I2 verification stage 1 passed on 2026-11-09: a bounded Maven Central-only
focused build completed successfully in 43.414 seconds and ran 21 Docker-free
guard checks with zero failures, errors or skips. This included Maven's
test-compilation phase, not the full clean verification or live Mongo tests.
Dependencies/build outputs were updated; no Docker access or service operations
occurred.

I2 stage 2 read-only preflight also passed: Docker 28.5.1 is reachable through
the default local Unix socket, with no relevant host/strategy/JVM overrides
found and cleanup not disabled. Mongo 7.0.45 is cached; Ryuk 0.14.0 and Alpine
3.17 are absent. No images were pulled and no containers were started/stopped.
I2 stage 3 subsequently downloaded only Ryuk 0.14.0 and Alpine 3.17 and
confirmed both in the local cache in 10.4 seconds, within the approved
four-minute bound. No containers or tests started during image acquisition.

I2 stage 4 full `clean verify` then FAILED: 289 tests, zero assertion failures,
25 errors and zero skipped, Maven duration 28.197 seconds. Database environment
variables were removed. Spring's dependency-injected provider excludes its own
guard bean, so the last-customizer assertion rejects the full Boot contexts.
The 21 pure guard checks do not cover that injection behavior. Five test
containers were observed starting; one remained at the first cleanup check,
then none on follow-up without manual removal. Existing development Mongo
state/start time/health were unchanged. The approved test-only remediation now
uses a bean-factory provider lookup and adds three Docker-free real Spring
wiring regressions: self inclusion/owned settings, trailing-customizer rejection,
and non-owned settings rejection. No existing guards/assertions were removed.
The fixtures are test-only configurations with mocked container metadata and
no client/container startup. The corrected focused Maven build subsequently
PASSED: 24 checks, zero failures/errors/skips, Maven time 7.688 seconds; all
three wiring regression results were confirmed in the Surefire report. No
Docker access occurred during the focused rerun.

The corrected full rerun then FAILED: 292 tests, zero assertion failures,
25 errors, zero skipped; Maven time 27.467 seconds, runner time 39.9 seconds.
All 24 guard checks passed, but full Boot contexts still rejected the order.
Cached Boot metadata shows two unordered Actuator Mongo metrics customizers,
which tie with the guard at lowest precedence. The focused fixtures did not
include that auto-configuration chain. Five test containers started; cleanup
confirmed none remaining and unchanged development Mongo identity/state/start
time/health. The subsequently approved test-only registration fix now moves
only the owned guard definition after ordinary/auto-config definitions,
before instantiation; missing or already-created guards are rejected. Native
customizers retain their definitions/order, and the endpoint/final-order
assertions are unchanged. Four added regressions cover the actual Actuator
Mongo metrics auto-configuration/listeners, later-customizer rejection,
metadata-only movement and missing/already-created guard rejection. The
registration correction's focused Maven build subsequently PASSED: 28 tests,
zero failures/errors/skips, Maven time 9.806 seconds; all four new outcomes
were confirmed individually from the Surefire report. No Docker access occurred.
The latest working-tree full runtime rerun subsequently PASSED: 296 tests,
zero failures/errors/skips, Maven time 41.129 seconds, runner elapsed 48.3 seconds.
Database environment variables were removed; live ping/owned endpoint override,
product persistence/auditing/version/conflict/qa-fixture cleanup assertions all
passed. Packaging and JaCoCo HTML/XML completed. Five test containers started;
cleanup confirmed none remaining and unchanged development Mongo identity/state/
start time/health. Both prior failures remain recorded. The actual unavailable-
Docker check subsequently passed as detailed below. Genuine user-committed
fresh-clone verification also subsequently passed; it is separate evidence,
not a relabeling of the working-tree result.

The unavailable-Docker read-only isolation preflight completed: Bubblewrap
0.11.1 and unshare 2.41.3 are installed, required Bubblewrap flags are present,
and JDK/Maven/Testcontainers caches exist. Unprivileged user namespaces are
enabled, but AppArmor's unprivileged-userns restriction is also enabled; no
standard bwrap/bubblewrap profile file was found. This is inventory evidence,
not proof that namespace creation is permitted. No namespace was launched.

The earlier proposed 15-second Bubblewrap capability probe used only a read-only
system runtime, empty temporary filesystem and isolated user/PID/network
namespaces to execute `true`. Clear inherited environment and drop capabilities;
do not bind Docker sockets, the real home/configuration directories or the
project. No Maven, Docker commands, downloads or services run in this probe.
If denied, report BLOCKED without changing AppArmor/sysctls or retrying through
a weaker isolation mode. Only after a successful probe and a separate approval
should an exact offline Maven failure-path command be executed with approved
minimal runtime/backend/cache mounts and an owned writable build-output area.
That check must prove an actionable missing-Docker error/nonzero Maven exit,
not mistake a sandbox/bootstrap/compilation failure for the intended result.

The detailed I1 matrix is currently in the local ignored QA report. I8 will
publish the durable sanitized traceability/results summary in root
`TESTING.md`; a fresh clone must not depend on ignored QA evidence.

Follow [AGENTS.md](./AGENTS.md), [SECURITY.md](./SECURITY.md) and the repository's
gated QA protocol. Preserve existing tests, API contracts and unrelated edits.
H1/H2 remain disposed with historical raw failures retained. Codifying their
tools does not convert those scanner outcomes into clean passes.

## Prerequisite 1: self-contained backend tests (I2)

### Proposed changes

- Add compatible, test-scoped Testcontainers support in
  [the Maven configuration](./backend/springreactdemo/pom.xml). Confirm exact
  dependency versions/APIs before proposing the implementation diff.
- Supply database connections through owned test containers, removing the
  mandatory database-environment prerequisite from the default automated test
  path in [application-test.yml](./backend/springreactdemo/src/main/resources/application-test.yml).
- Cover every database-capable application test context, including the
  dev-profile API-documentation test. Unit tests with mocked persistence should
  remain independent of Docker.
- Ensure exported development connection settings cannot redirect automated
  tests to the development database. Never add a development-URI fallback.
- Review affected README, SECURITY, AGENTS and environment-template guidance
  in the implementation proposal. Do not rename variables or invent an
  alternative external-database mode without explicit approval.

### Acceptance criteria

1. Full `./mvnw clean verify` passes with Docker as the only external service
   and without database environment variables. Java and build-tool/bootstrap
   prerequisites still apply; dependency/image acquisition is separately gated.
2. Real database tests use only their owned isolated database/container, not
   the existing development Mongo service or its named volume.
3. Docker unavailability produces a clear nonzero build failure, not silently
   skipped integration tests or an external-database fallback.
4. Verify the unavailable-Docker path with an isolated process/configuration;
   never stop the user's Docker daemon or Mongo container for this check.
5. Owned test resources are cleaned up on success and failure; retain existing
   assertions and show isolation evidence without revealing connection secrets.
6. Distinguish working-tree verification from fresh-clone verification. Genuine
   fresh-clone proof must use the user-committed candidate; the agent must not
   create a commit simply to make this check possible.

## Prerequisite 2: separate E2E serving modes (I6)

The current [Playwright configuration](./frontend/playwright.config.ts)
discovers both Vite-only HMR/header tests and standalone Node-only nonce/proxy
tests under the same frontend URL. A single unchanged server cannot satisfy
both sets' serving-path assertions.

### Proposed changes and acceptance criteria

- Define disjoint projects/configurations for Vite and standalone Node modes,
  with explicit prerequisite/mode validation and documented commands.
- Retain every existing spec and assertion. Do not remove incompatible tests,
  relax headers or hide failures to obtain a green suite.
- Preserve localhost-only browser traffic, headless operation, environment-only
  credentials, zero retries, disabled sensitive recordings and ignored artifacts.
- Plan an approved service handover on the existing project ports, or separately
  approve an owned isolated test environment. Never stop user-owned apps
  implicitly or introduce additional ports without agreement.
- Resolve the shared-proxy-peer login-limiter constraint before repeated runs.
  Prefer an isolated E2E backend/database and bounded authentication batches.
  Keep production throttling intact; owned-process restarts, if proposed, need
  explicit approval. Never silently wait out 429s, trust spoofed forwarding
  headers, weaken limits or reset the development database.
- Both serving-mode suites must complete three consecutive runs without
  retries. Define and verify the clean baseline before/after each run. Record
  flaky behavior without rerunning until green or omitting either mode.
- Temporary application records must be qa-prefixed, owned by the test and
  cleaned up; preserve the 500-product development baseline whenever it is the
  approved target. A separate E2E database requires explicit approval first.

## Recommended committed automation: approved scope additions

The following work is planned as explicitly approved I7/I8 sub-batches. Each
implementation still needs its own file/test proposal and applicable approval;
networked scanner execution is separate from writing or testing its wrapper.

| Source items | Proposed deliverable | Acceptance and boundaries | Placement |
| --- | --- | --- | --- |
| A1 + D3 | Shared tracked-file/history hygiene and secret-scanning wrapper under the existing tools/qa tree, with synthetic positive/negative controls. | Detect forbidden tracked artifacts and secret patterns. Report redacted locations/counts only. Generate synthetic fixtures at runtime; never inspect real local environment files. Tool installation is separately gated. | I7 sub-batch |
| D1 | Explicit network-enabled npm audit command and report adapter. | Distinguish vulnerabilities from unavailable tools/network failures; report severity and available fixes. No automatic audit fix. Advisory failure policy requires approval. | I7 sub-batch |
| D2 | Reproducible Maven SBOM generation, pinned OSV workflow and a separate outdated-dependency report. | Record tool versions/scope. Keep known vulnerabilities separate from newer available versions. Downloads/advisory queries require approval; do not treat parser fixtures as a real vulnerability scan. | I7 sub-batch |
| F3 | Bounded browser-performance runner using existing Playwright/CDP capabilities. | Measure the actual standalone production-serving path with documented sampling conditions. Report timings/bundle sizes without calling them Lighthouse scores. No performance threshold before baseline review. | I7 sub-batch |
| H3 | Documentation link, declared-command, configuration-reference and environment-template contract checks. | Inspect committed templates/configuration only. Detect stale references while retaining human semantic review of security claims and architecture. | I8 sub-batch |

A1 and D3 can share an implementation but must retain separate traceability
and results. Commit selected sanitized tooling, not the ignored QA directory,
real runtime logs, captured requests or credential-bearing artifacts.

## Remaining I2-I8 sequence

| Item | Planned work | Gate |
| --- | --- | --- |
| I2 | Completed: owned-container isolation, missing-Docker failure and fresh-clone full verification of user commit 9e38c62. | PASSED; existing dependency/image/container/service approval boundaries remain in force for future runs. |
| I3 | Completed: baseline measured and approved bundle/class/security-package gates implemented without exclusions, then verified in the full working-tree build. | PASSED: 296 tests and actual jacoco-check execution passed; future threshold changes need approval. |
| I4 | Present exact missing security test cases, then implement approved MockMvc/integration regressions. Priorities include alg=none, actual login-to-429, generic credential-error equivalence, injection edge cases and full CORS preflights/header checks. | Show the test list before writing. Preserve existing access-matrix, CSRF and strict unknown-field tests. |
| I5 | Measure Vitest coverage and propose approved MSW-backed component tests for auth/routes/roles/list/form/conflict behavior. | Component coverage is distinct from browser coverage; dependencies and thresholds need their approvals. |
| I6 | Implement serving-mode separation, prerequisite validation and the full three-run stability exercise. | Agree clean-state, service ownership/handover and limiter strategy before execution. |
| I7 | Create the CI-ready verification entry point and implement the approved automation sub-batches above, one at a time. | Show diffs/tests for each batch; scanner execution and policy enforcement remain separately gated. |
| I8 | Create root TESTING.md with commands, prerequisites, isolation/data rules, traceability and sanitized results; implement approved documentation contract checks. | Review actual commands/results and disclose remaining manual work and disposed findings. |

The following partial gaps require separate proposed test lists and approval
rather than silent inclusion in the scope additions:

- A non-disruptive runtime-health preflight, independent of the outage runner.
- Actual production-bundle secret/internal-URL/source-map assertions.
- Scoped runtime log-leak capture/canary regressions.
- Safe G4 pre-restart baseline capture and isolated restart orchestration.
- The bounded passive DAST runner and its positive controls.
- Remaining validation, reversed price-bound, unsupported-method/body-limit,
  error-response and leakage cases identified in I1.

## One-command verification boundaries (I7)

The proposed entry point should:

- Run backend verification and frontend lint, application/E2E typechecks,
  unit tests and production build, exiting nonzero on failure or missing
  prerequisites. Include approved offline QA-tool regression suites explicitly.
- Include the owned Testcontainers lifecycle documented and approved under I2.
  This is not permission to control existing development services.
- Avoid silently installing dependencies, browsers or scanner tooling. Make
  required bootstrap/cache/image prerequisites explicit.
- Make E2E, network audits, performance/load tests and disruptive resilience
  checks explicit options with clear side effects and failure semantics.
- Never implicitly start, stop or reset user-owned development services, weaken
  existing checks, suppress raw findings or convert unavailable checks to passes.

## Evidence, documentation and manual boundaries

- Report each approved item/batch with its scope, commands, status, concise
  evidence, changed files, side effects and remaining limitations.
- Keep credentials, token/cookie values, full sensitive bodies and real logs
  out of reports, test artifacts, screenshots and source control. Use only
  approved exported credentials; never inspect actual local environment files.
- Append the pre-approved local QA report during execution. I8 will provide a
  tracked sanitized summary at the repository root, not under ignored docs/.
- Human approvals, exact-snapshot finding dispositions, architectural/performance
  recommendations and semantic security-documentation review remain manual.
- After I8, report the A-I scoreboard, remaining manual-only work and prioritized
  proposed fixes. Do not silently relabel historical H1/H2 scanner outcomes.

## Per-batch approval and Git handoff

1. Show exact proposed files, test cases, side effects and expected duration.
2. Obtain the applicable implementation/documentation/network/service approval.
3. Implement the approved scope and show the diff.
4. Run approved verification and document results; propose fixes on failure
   without implementing unapproved changes.
5. Supply meaningful manual commit/push/PR commands at the agreed milestone.
   The user controls Git mutations; the agent does not stage or commit.

The approved 15-second Bubblewrap capability probe passed with exit 0. It ran
only /usr/bin/true in private user/PID/network namespaces with a read-only /usr
and temporary proc/dev/tmp; no project/home/Docker socket was bound. No Maven,
Docker commands, installations, downloads or service changes occurred. This
proves namespace capability, not the actual unavailable-Docker failure path.

The approved offline negative-path attempt is BLOCKED at its isolation
preflight. The child exited 2 in approximately 0.13 seconds, before Maven;
its temporary output directory has zero entries and no Surefire reports.
The wrapper suppressed the exact guard diagnostic, so the failing isolation
condition is not yet identified. This is a harness prerequisite issue, not
evidence of an application/Mongo failure or a successful missing-Docker check.
No Docker command, service operation, download or database access occurred.

The approved fixed-label diagnostic retry also exited 2 before Maven, reporting
"unexpected inherited environment". Earlier namespace/socket/interface checks
passed. The installed bwrap manual documents that --clearenv retains PWD;
the harness's five-variable allowlist excludes that variable. No environment
values were printed, and no guard was changed or bypassed.

The approved env -i launcher correction is now applied to the temporary
runner. Its single retry passed every namespace/socket/interface/environment
preflight, including zero database/credential variables. Maven then exited 1
after 1.6 seconds, before compilation/Surefire; temporary output still has zero
entries. The sanitized cause-class evidence is java.lang.IllegalStateException;
the expected Docker-required message was absent. This bootstrap failure is
BLOCKED, not a valid negative-path pass. No isolation guard was loosened.

The subsequently approved bootstrap diagnosis identified permission-denied
file-lock errors with the read-only repository. A temporary writable copy of
the 411 MB cached repository resolved that failure while preserving the original
cache, read-only source/runtime inputs and every isolation guard. Explicit
env -i entry retained only the five intended variables. No downloads, Docker
commands, host-policy changes or development-service operations occurred.

Actual unavailable-Docker check: PASSED. Offline scoped Maven execution took
13.4 seconds and exited 1 with the exact actionable Docker-required message in
both output and Surefire evidence. Both integration tests reported expected
context-startup errors: 2 tests, 0 assertion failures, 2 errors, 0 skipped.
The negative-check runner exited 0. This proves the missing-Docker failure path,
not a successful full build. Earlier harness-blocked attempts remain recorded.

The scoped command remains MongoContainerIsolationIntegrationTest with only
read-only backend sources,
the cached Maven distribution, a temporary writable dependency-cache copy and
necessary runtime files;
use temporary writable build/home directories and explicit secret-free settings.
Clear the child environment, expose neither Docker sockets nor host networking,
and verify those isolation conditions before Maven. Use the cached wrapper with
MAVEN_USER_HOME=/qa-cache and an offline command equivalent to:
./mvnw -o -B -ntp -gs /qa/settings.xml -s /qa/settings.xml
-Dmaven.repo.local=/qa-cache/repository -Dspring.test.mockmvc.print=NONE
-Dtest=MongoContainerIsolationIntegrationTest test.
Require a nonzero Maven result specifically caused by the actionable missing-
Docker prerequisite message, not a setup/cache/compilation failure or skipped
tests. Keep raw Maven output out of the report and inspect sanitized evidence
only. This scoped negative check is not another full clean verify. No downloads,
Docker commands/container starts or development service changes are permitted;
never stop Docker/development Mongo or weaken host policy for this check.
The user manually committed the candidate as
9e38c620675465b4e6df3f9217ced6152a31ec9e and approved I2-FRESH-CLONE. A genuine
local Git clone of that exact commit started clean without copied environment,
build-output or ignored QA files. A strict initial preflight stopped before
cloning because Testcontainers' user discovery-cache file now existed. A
read-only review confirmed its only entry was the standard local Unix-socket
strategy; the temporary harness accepts that exact known entry and still
rejects all unreviewed overrides. No user configuration was changed.

Fresh-clone offline clean verify PASSED: 296 tests, 0 failures/errors/skips;
Maven time 36.859 seconds, overall runner time 47.9 seconds. The child had no
database/development-credential/configuration environment overrides. Live ping,
owned-endpoint isolation and real product persistence/auditing/version/conflict/
cleanup regressions passed; JAR/repackaging and JaCoCo HTML/XML completed.
Five owned test containers started, zero new Testcontainers resources remained,
and development Mongo identity/state/start time/health were unchanged. Both
the original source checkout (only the independent ignore-file edit) and the
clone's tracked/untracked status were preserved. No dependency/image downloads,
application restarts, development-volume operations or agent commits occurred.
The temporary clone retains its build/coverage evidence for the next review.

I2 is PASSED in full: the 28-check focused suite, 296-test working-tree build,
actual unavailable-Docker check and user-committed fresh-clone build all passed.
I3 read-only analysis of that report subsequently passed: overall lines 94.35%
and branches 83.46%; three services combined 87.50%/77.59%; three controllers
combined 100%/91.67%; security package 93.49%/75.56%. The role groups overlap
the security package. ProductService has an existing getById not-found test;
its successful-return path and getStats remain uncovered, alongside unexecuted
rate-limiter cleanup. JaCoCo return-line counters do not establish that the
exceptional path was never invoked; high aggregate coverage is not a substitute
for testing those behaviors.

The user separately approved the proposed thresholds and README/roadmap
documentation. The candidate now adds jacoco-check after the report execution
in verify, explicitly halting on failures. Rules: backend BUNDLE line/branch
>=80%; CLASS line >=80% for each of the six named services/controllers;
security PACKAGE line >=80%, branch >=75% (its measured branch result rounded
down). No classes are excluded from bundle analysis, no tests are weakened,
and no production/runtime behavior changes. New service/controller classes must
be added to the explicit class-rule list. Class/package matching conventions
were checked against the cached JaCoCo version's metadata, without downloads.

No Maven build, tests, container or service operations ran during configuration
implementation. After the diff and separate runtime approval, full offline
working-tree clean verify PASSED: 296 tests, 0 failures/errors/skips, Maven time
36.694 seconds and overall runner time 47.6 seconds. Maven actually executed
jacoco:check (jacoco-check) and reported all coverage checks met; packaging and
JaCoCo HTML/XML also completed. Overall line/branch coverage remains
94.35%/83.46%, security package 93.49%/75.56%. Database/development credentials
and configuration overrides were absent from the child environment.
Five test containers started, zero new resources remained, and development
Mongo identity/state/start time/health were unchanged. The source HEAD/status
and contents of existing modified files were unchanged by verification.
No downloads, existing-service changes, production/test-source edits, Git
staging or agent commits occurred. This is verification of the new working-tree
quality configuration, distinct from the I2 fresh-clone baseline of 9e38c62.

I3 status: PASSED in full. The I4 read-only C1-C8 gap assessment is complete;
the user approved Batch A implementation and the README/roadmap updates.
Batch A is implemented and has passed both focused and full offline
verification. Batch B implementation/documentation is approved and now written;
its focused health rerun passed all 76 cases and full offline verification
passed all 381 tests with packaging and existing JaCoCo gates. Batch B is
verified in the working tree and its post-restart runtime health check passed.
Batch C implementation/documentation is approved and written. Its focused
offline run compiled but failed: 30 of 39 tests passed, nine failed, with zero
errors/skips. Five HTTP validation gaps and four empty-document assertion
mismatches led to approved corrections. The corrected focused offline rerun
passed all 49 tests with zero failures/errors/skips; full verification and
local activation remain separately gated. I4 is incomplete. See
[backend test setup and pending evidence](README.md#backend-tests-and-coverage).

### I4 Batch A: JWT/login-abuse regression inventory

New test: [AuthAbuseSecurityIntegrationTest.java](./backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/AuthAbuseSecurityIntegrationTest.java).
Five scenario groups expand to ten JUnit invocations through parameterization:

| Test method | Contract added |
| --- | --- |
| `unsignedJwtIsRejectedBeforeProductService` | Runtime-built alg=none token receives exact 401 ProblemDetail without product calls; a valid signed ADMIN token succeeds on the same route. |
| `staleSignedCookieAllowsCsrfAndLoginButStillRequiresCsrf` | Signed expired and tampered cookies fail protected access but permit CSRF bootstrap and valid login; missing/wrong CSRF remains 403; the new cookie authenticates `/auth/me`. |
| `loginThrottlesTheSixthAttemptForOnePeer` | Five login failures yield 401, then 429; varying forwarding headers cannot bypass the socket-peer bucket, while another peer still reaches authentication. |
| `unknownUserAndWrongPasswordReturnIdenticalProblems` | Actual DAO/BCrypt failures have identical generic 401 fields and values, without echoing submitted credentials. |
| `operatorObjectsAndUnknownFieldsInLoginAreRejectedBeforeAuthentication` | Operator objects in username/password and extra roles/id fields receive sanitized 400 responses, no access cookie and no repository calls. |

The Boot test keeps the real MVC/filter chain, DAO provider, user-details service,
BCrypt, JWT encoder/decoder and limiter. Only UserRepository and ProductService
are mocked. Usernames, passwords, signing material and opaque request values
are generated in memory; no development credentials are used. MockMvc printing
is disabled, and sensitive-value assertions never dump compared values.
Each scenario gets an independent synthetic socket peer; rate-limit tests do
not sleep, reset shared buckets or contact external hosts.

Full Boot isolation is preserved through the test-classpath initializer and
explicit owned Mongo container import. Running this class still requires local
Docker and separately approved owned-container startup, despite mocked data
boundaries. It does not write development data or restart existing services.
No production code, dependencies, existing tests or coverage gates changed.

Focused offline verification passed on 2026-12-07: ten tests, zero failures,
errors or skips; Maven time 22.524 seconds and overall runner time 35.0 seconds.
Compilation and real Boot authentication/filter-chain execution completed.
Database/development-credential/configuration variables were absent from the
Maven child environment. Two owned containers started and none remained;
development Mongo identity/state/start time/health and source HEAD/status/
contents were unchanged. No downloads or existing-service restarts occurred.
The verification wrapper initially failed on Node's module-format detection
before Maven or containers started; an explicit ES-module invocation corrected
that harness-only issue without changing repository code.

The separately approved full offline clean verify also passed on 2026-12-07:
306 tests (296 existing plus ten Batch A), zero failures/errors/skips; Maven
time 42.417 seconds and overall runner time 53.4 seconds. Packaging and JaCoCo
HTML/XML completed, and jacoco-check executed with all coverage gates met.
Owned Mongo ping, endpoint isolation and real product persistence/auditing/
version/cleanup regressions passed. Six owned containers started; none remained.
Development Mongo identity/state/start time/health and source HEAD/status/
contents were unchanged. No downloads or existing-service changes occurred;
database/development credentials and configuration overrides were absent from
the Maven child environment. This is working-tree verification, not a new
fresh-clone claim or an I4-wide pass.

The user approved Batch B implementation and documentation only, with runtime
execution separately gated. Its approved inventory is:

1. Real-chain CSRF rejection/positive controls across unsafe product/auth routes.
2. Exact credentialed preflights for both configured development origins.
3. Rejection of disallowed origins, methods and headers.
4. Authenticated/error security headers and HTTPS-only HSTS behavior.
5. Public health with a status-only payload.
6. Restricted management exposure and test-profile disabled API documentation.
7. Sanitized unexpected HTTP 500 with no internal marker or exception leakage.
8. Issued JWT/cookie lifetime agreement and dev/non-dev cookie/logout policies.
9. Fail-closed mixed-wildcard and missing-non-dev-origin configuration checks.

### I4 Batch B: HTTP/configuration regression inventory (focused run failed)

| Test source | Added cases and boundaries |
| --- | --- |
| [WebSecurityContractIntegrationTest.java](./backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/WebSecurityContractIntegrationTest.java) | 36 planned invocations: 25 CSRF endpoint/material combinations; two exact-origin preflight/actual-request pairs; three CORS rejections; two HTTP/HTTPS authenticated/error header cases; status-only public health; management/docs properties; sanitized HTTP 500; issued JWT/cookie lifetime agreement. |
| [AuthCookiePolicyTest.java](./backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/AuthCookiePolicyTest.java) | Eight Docker-free invocations: access/logout cookie flags and clearing, plus readable CSRF-cookie policy, each under dev, test, production and default profiles. Runtime-generated opaque fixtures only. |
| [SecurityConfigurationTest.java](./backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/SecurityConfigurationTest.java) | Ten additive invocations: three mixed-wildcard rejections, six missing/blank non-dev-origin cases and an exact-origin positive control. The existing wildcard test is unchanged. |

Batch B adds 54 planned invocations. The focused selection of these three
classes therefore expects 55 results, including the existing configuration
test. A later full build would expect 360 total results if all tests pass;
the full-build count is not execution evidence. The focused result below
supersedes the implementation-only status.

The integration test uses real MVC/security/authentication/JWT/CSRF/CORS and
Actuator configuration, with mocked UserRepository/ProductService boundaries.
The test-classpath initializer and explicit owned Mongo import remain required.
Only signing material is supplied dynamically; CORS, management, springdoc and
Mongo settings are not overridden. Origin strings, including the rejected
origin, are in-process header inputs; no traffic is sent to those hosts.
Health checks use the owned container, not development Mongo. Product writes
in the CSRF positive controls terminate at mocks, not persisted data.

Secure is required outside dev, never incorrectly required in dev. The header
checks establish only application-response behavior: MockMvc cannot prove
Tomcat/ingress wire headers, browser cookie enforcement or production HTTPS.
CORS rejection keeps the existing filter response contract, not an invented
ProblemDetail contract. Error assertions retain exact existing type/title/
status/detail/field sets; no production handling was modified. Sensitive
values are generated in memory, MockMvc printing is disabled and assertion/
parser failures do not dump responses or cookies.

The separately approved focused offline run completed on 2026-12-07: 55 tests,
50 passes, five assertion failures, zero errors/skips; Maven time 23.471 seconds,
overall runner time 35.9 seconds. WebSecurityContractIntegrationTest had 35/36
passes, AuthCookiePolicyTest 4/8, and SecurityConfigurationTest 11/11. Compilation
succeeded. Two owned containers started, none remained, and development Mongo
identity/state/start time/health and source HEAD/status/contents were unchanged.
No downloads or existing-service changes occurred. Packaging and JaCoCo gates
were outside this focused run; full verification remains unrun.

Four failures are the CSRF-cookie root/Lax assertion in the four profile units.
Read-only cached dependency metadata confirms that CookieCsrfTokenRepository
sets SameSite on a standard servlet Cookie, while MockHttpServletResponse's
header renderer handles SameSite specially only for MockCookie. Proposed
test-only correction: inspect the retained cookie object/attribute for this
unit, keeping every original name/path/SameSite/Secure/HttpOnly/value assertion
and the access/logout header checks. Do not change production cookie policy.

The remaining failure is healthIsPublicAndShowsOnlyStatus: HTTP 200 succeeded,
but the exact status-only Map assertion failed. The private-output harness did
not capture the actual payload, so its precise shape/status discrepancy is
unconfirmed. Propose a test-only diagnostic reporting sanitized top-level key
names and an allowlisted health status, keeping the exact assertion. Determine
whether this is metadata exposure or a fixture issue before proposing any
production correction; do not relax the status-only requirement speculatively.

The user approved the test-only cookie harness correction and sanitized health
diagnostic. Both are now implemented: the CSRF unit reads the
saved servlet cookie's SameSite attribute and retains header-presence/single-
cookie, name, root path, readable, profile-Secure and generated-value checks.
Access/logout header assertions are unchanged. The health test still requires
exactly {status: UP}; its failure message now includes only allowlisted key
names/status labels, a bounded unknown-key count and a fixed status-shape label.
It never prints arbitrary keys, nested values, the body, classes or credentials.
No production code, dependencies, existing gates or unrelated tests changed.
The first 50-pass/five-failure result remains historical evidence, not a pass.

The separately approved focused offline rerun on 2026-12-07 completed all 55
tests: 54 passes, one failure, zero errors/skips. Maven time was 20.218 seconds,
overall runner time 32.6 seconds. All eight cookie-policy and 11 configuration
tests passed; WebSecurityContractIntegrationTest passed 35/36. Two owned
containers started and none remained; development Mongo identity/state/start
time/health and source HEAD/status/contents were unchanged. No downloads or
existing-service changes occurred. Full verification remains unrun.

The allowlisted diagnostic confirms top-level status and groups keys only,
status UP as a string, and zero unrecognized keys. No group names, nested
values or raw response were printed. This is not a Mongo connectivity failure:
the exact status-only health contract fails because group metadata is included.
Cached Boot 4.1.2 metadata shows probes enabled by default and no supported
management.endpoint.health.show-groups property. show-details/show-components
do not remove the root SystemHealthDescriptor groups property.

The user approved the minimal production correction, regressions and related
README/SECURITY/roadmap/QA updates. Their implementation and subsequent
verification evidence are recorded here:

- [PublicHealthResponseAdvice.java](./backend/springreactdemo/src/main/java/com/vaibhav/springreactdemo/api/PublicHealthResponseAdvice.java)
  projects only an actual Boot HealthDescriptor body for root GET
  /actuator/health (including a servlet context prefix) to a status-only DTO.
  The DTO retains Actuator's OperationResponseBody marker for converter
  compatibility. Advice never modifies status codes/headers, probe settings,
  security configuration, other routes/methods or ProblemDetail responses.
- [PublicHealthResponseAdviceTest.java](./backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/api/PublicHealthResponseAdviceTest.java)
  adds 21 Docker-free cases: four health/HTTP-status and independent header-
  snapshot checks with exact serialized fields; six non-root paths; five
  non-GET methods; four non-health/null/error bodies; context-path/query
  behavior; and Actuator's Object return-type support. The existing strict
  Boot health integration assertion remains unchanged.

Diff whitespace/editor checks passed, and no compilation/tests/containers or
service operations ran during correction implementation. The focused selection
is the three Batch B classes plus PublicHealthResponseAdviceTest (76 results).
A later full build would expect 381; that full result remains unverified. The running backend
needs a manual restart after successful verification to activate the production
change; isolated automated tests do not require restarting it.

The approved focused health run on 2026-12-07 completed 76 tests: 60 passes,
zero assertion failures, 16 setup errors, zero skips; Maven time 24.207 seconds,
overall runner time 36.7 seconds. All 55 Batch B tests passed, including the
unchanged real Boot status-only health assertion (WebSecurityContractIntegrationTest
36/36, cookie policy 8/8, configuration 11/11). The new advice unit class passed
5/21; its remaining 16 cases failed during fixture setup, before exercising
their assertions. Compilation succeeded. Two owned containers started, none
remained; development Mongo identity/state/start time/health and source HEAD/
status/contents were unchanged. No downloads or existing-service changes.

Root cause: Mockito cannot directly mock Boot's sealed abstract HealthDescriptor.
The new unit fixtures attempted that unsupported operation. The user approved
the test-only correction and matching documentation. All four fixture sites now
mock the public final SystemHealthDescriptor subtype used by the real root
endpoint, retaining HealthDescriptor variable types, every assertion and all
21 unit invocations. Only an import, four mock targets and an explanatory
comment changed in the test. Production code, dependencies, global Mockito
configuration and coverage gates are unchanged. Static editor/whitespace and
assertion-preservation checks passed before the separately approved rerun.

The corrected focused offline rerun passed on 2026-12-07: 76 tests, zero
failures/errors/skips; Maven time 20.269 seconds and overall runner time 32.6
seconds. Web integration passed 36/36, cookie policy 8/8, configuration 11/11
and advice scope/status/serialization units 21/21. The unchanged real Boot
status-only health test passed. Two owned containers started and none remained;
development Mongo identity/state/start time/health and source HEAD/status/
contents were unchanged. No downloads or existing-service changes occurred.
The earlier 16 setup errors remain recorded, not reclassified as assertion
passes. Packaging and JaCoCo gates were not executed by this focused run.

The separately approved full offline clean verify passed on 2026-12-07:
381 tests, zero failures/errors/skips; Maven time 48.395 seconds, overall runner
time 59.4 seconds. All Batch A/B and 21 advice-unit results were checked;
owned Mongo ping, endpoint isolation and product persistence/auditing/version/
cleanup regressions passed. Packaging and JaCoCo HTML/XML completed;
jacoco-check executed and all unchanged coverage gates were met.
Seven owned containers started, zero new resources remained, and development
Mongo identity/state/start time/health plus source HEAD/status/contents were
unchanged. The child had no database/development-credential/configuration
overrides. No downloads, existing-service operations or agent Git mutations.

The user then confirmed the backend restart and approved I4-B-RUNTIME-HEALTH.
The anonymous read-only GET to http://localhost:8080/actuator/health passed on
2026-12-07: HTTP 200, JSON content type and exactly status=UP with no additional
fields (242 ms). No credentials were sent, no redirects followed and no raw
response, headers, cookies or internal details printed. A sandbox socket denial
was resolved through approved outside-sandbox execution; it was not a backend
failure. No data writes, downloads or agent service operations occurred.
Batch B is complete, including local runtime activation; this does not finish
I4 or establish new fresh-clone evidence.

The user approved implementation/documentation for Batch C's four groups, with
documentation and every existing assertion preserved:

1. Reject operator-style parameter names and malformed typed price/page inputs
   with sanitized 400 responses, never 500; stop for separate production-fix
   approval if a new regression exposes a handling gap.
2. Capture Mongo queries to prove JSON-like category values stay scalar and
   regex-like q stays only a bound text-search value, not executable operators.
3. Use actual HTTP/controller/service/repository plus owned Mongo to prove
   rejected unknown/server-controlled POST/PUT fields cannot persist/change
   records, preserving counts and GET snapshots (POST version is undeclared;
   PUT version remains part of its legitimate update contract).
4. Prove valid POST-generated id/version/auditing, current-version PUT success,
   stale-version 409 and unchanged latest GET; compare auditing to GET snapshots
   at Mongo precision and clean up only exact qa-owned fixtures in finally.

### I4 Batch C inventory (implemented; focused run FAILED)

| Test source | Added cases |
| --- | --- |
| [ProductServiceTest.java](./backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/product/ProductServiceTest.java) | Four parameterized query-capture cases. Both count/find queries must exactly contain scalar operator-like category strings, typed BigDecimal bounds and trimmed text values under only text/search operators; count pagination/sort remains absent and find pagination/stable sorting stays bounded. All eight existing tests are preserved. |
| [ProductWriteSecurityIntegrationTest.java](./backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/product/ProductWriteSecurityIntegrationTest.java) | 37 cases after the approved correction: 21 operator/typed-filter/sort/range/pagination rejections; four default/valid/cap pagination compatibility cases; six independently rejected POST fields including version; five rejected PUT fields with full GET/repository snapshot preservation; one real create/current-update/stale-conflict lifecycle with generated identity/version/auditing checks. |

There are now 41 added planned invocations. The corrected two-class focused
selection expects 49 results (12 service tests plus 37 HTTP/persistence tests);
a future full build would expect 422. These updated counts are static inventory,
not test results; the original 39-case failure remains recorded below.

The new Boot class retains real MVC/security/JWT/CSRF/service/mapper/repository/
auditing, with no application mocks. Only runtime-generated signing material is
supplied dynamically; database wiring remains the shared owned-container import
and test-classpath guard. No external URI or real user/password is used.
Mongo fixtures are sequential within the class, exact qa-name/category scoped,
cleaned in finally even if a response/assertion fails, and checked against the
owned collection baseline. No deleteAll/drop/development collection access.
The development count of 500 is not the owned test database's expected baseline.
POST/save responses are compared to persisted GET timestamps at millisecond
precision; rejected PUT/stale conflicts compare complete GET snapshots and
actual repository fields, retaining every id/version/audit check.

MockMvc printing is disabled; assertions and parsing avoid dumping bodies,
tokens or cookie values. Strict 400/ProblemDetail expectations are retained
even if current conversion/page normalization exposes a gap. Stop and seek
separate production-fix approval on failures; never accept 200/500 instead.

Static editor/whitespace and existing-test/production-source preservation
checks passed. No Maven, tests, containers, downloads or service operations
ran during implementation. No production code, dependencies, coverage gates
or existing assertions changed. The backend needs no restart for these tests.

The approved focused run subsequently executed on 2026-12-07 with cached
artifacts/images, no database/development credentials/configuration overrides
in the child environment and a 185-second Maven process bound. Compilation
succeeded; 39 tests ran: 30 passed, nine failed, zero errors/skips. Maven time
was 20.680 seconds; overall runner time was 33.1 seconds. Two owned containers
started and none remained. Development Mongo identity/state/start time/health
and source HEAD/status/contents were unchanged. No downloads or existing-service
operations occurred. Packaging and full JaCoCo gates were not executed.

Failure evidence, without response bodies or credential material:

- ProductServiceTest: all eight existing tests passed. Four new cases failed
  at line 193, comparing a plain empty BSON Document with Spring Data's
  immutable EmptyDocument. Both preceding exact count/find query-document
  comparisons and count skip/limit assertions passed. Later find pagination/
  sort assertions did not execute; do not claim those passed. Proposed test-only
  correction: assert that the count sort document is empty, preserving all
  other query, bounds, sort and interaction checks.
- ProductWriteSecurityIntegrationTest: 22/27 passed. Malformed minimum price
  and operator-object maximum price returned 500 instead of 400. Malformed
  page, operator-object size and page integer overflow returned 200 instead of
  400. All failed at the HTTP status assertion on line 117, so their subsequent
  ProblemDetail checks were not reached. The other ten filter cases, all six
  strict POST cases, all five rejected-PUT snapshot cases and the real
  generated-fields/current-update/stale-409 lifecycle passed. Exact fixture
  cleanup and owned baseline-count restoration assertions passed.

Root causes: conversion exceptions are not specifically mapped by the global
advice; the generic handler sanitizes them but returns 500. Spring Data's
Pageable resolver silently normalizes invalid numeric pagination input, while
the controller validates only parameter names/repetition before using it.
No operator execution or server-controlled-field override was demonstrated.

### I4 Batch C approved correction (focused rerun PASSED; full verification pending)

The user approved the minimal production/test corrections and documentation.
Only two production files changed in this correction:

- ApiExceptionHandler handles MethodArgumentTypeMismatchException explicitly
  with the existing 400 type/title/fields and fixed detail "Request parameters
  are invalid." No raw values, exception messages or additional logging.
- ProductController checks the original page/size values after the existing
  name/repetition allowlist and before calling the service. Absent values keep
  defaults; supplied values must parse as 32-bit integers with page >= 0 and
  size >= 1. Blank/malformed/overflowing/out-of-range values raise sanitized
  IllegalArgumentException responses. Service query construction, size/offset
  limits and sorting are unchanged.

ProductServiceTest changes only the approved count-sort assertion to isEmpty(),
preserving exact count/find query shapes and all subsequent bounds/sort/interaction
checks. A source fingerprint confirms no other changes to that test file.
All five existing integration test/cleanup method bodies remain byte-for-byte
unchanged. Six invalid input cases were added (blank page/size, negative page,
zero/negative size, size overflow) and four valid/default/cap cases (omitted
pagination, explicit values, maximum integer size capped to 100, offset 10,000).
All new read cases check owned database counts are unchanged.

README/SECURITY/roadmap/QA report record the input contract and unverified
activation boundary. Static editor checks report no errors, whitespace checks
pass, and query/service/security/health production code outside the approved
two-file correction is unchanged. No dependencies or coverage gates changed.
No Maven, runtime requests, containers, downloads, restarts or Git mutations
ran during this implementation. Static checks are not compilation or runtime
verification, and the earlier failing run is not reclassified.

The user then approved the corrected I4-C-FOCUSED rerun. Offline Maven test
passed on 2026-12-07: 49 results, zero failures/errors/skips, BUILD SUCCESS.
The two fresh class reports matched exactly: ProductServiceTest 12/12 and
ProductWriteSecurityIntegrationTest 37/37. This includes all four query-capture
cases with their later find paging/sort/interaction assertions, all 21 invalid
filter cases with sanitized 400 ProblemDetail/no-echo checks, four valid/default/
cap cases, six strict POST rejections, five unchanged persisted-PUT snapshots,
and the generated-fields/current-update/stale-409 lifecycle. Every owned
fixture cleanup and baseline-count restoration check passed.

Maven time was 17.698 seconds; overall runner time 30.1 seconds. Only cached
artifacts/images were used; database/development credentials/configuration
overrides were absent from the child. Two owned containers started and zero
new resources remained. Development Mongo identity/state/start time/health and
source HEAD/status/contents were unchanged. No downloads, existing-service
operations, production/test-source edits or Git mutations occurred. This
focused run did not execute packaging or full JaCoCo gates, and does not
establish a new fresh-clone result or activate the running backend.

Next gate: separately approve I4-C-FULL-VERIFY, an offline clean verify with
422 expected tests, packaging and unchanged JaCoCo gates. Cached images and
owned Mongo only, within four minutes, with cleanup/development-state/source
preservation checks and no existing-service operations. Any backend restart
remains a later manual step after full verification; do not restart yet.
I4 is not complete.

The user explicitly skipped I4-C-FULL-VERIFY on 2026-12-07. No full build,
packaging or JaCoCo gate execution followed the 49-test focused pass, and no
backend restart occurred. Keep full verification and local activation listed
as outstanding, not passed. Further work requires the next approval: a
read-only I5 frontend test/coverage setup assessment, with implementation,
dependency installs and test execution separately gated.
