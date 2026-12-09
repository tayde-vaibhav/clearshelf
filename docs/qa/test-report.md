# QA Test Report

[A1] Git hygiene - PASSED
What I ran: Read `AGENTS.md` and `SECURITY.md`; inspected Git-tracked paths and `.env` history; scanned tracked content and Git history for common credential/token patterns while suppressing matching contents and excluding `.env` files.
Result: `.env` is not tracked, and Git history contains no `.env` path. No tracked cookie jars, test/browser artifacts, or build outputs were found. High-confidence token/key signatures and long credential-assignment checks found no matches; broad heuristic matches were limited to candidate paths and were not treated as confirmed secrets. No `.env` contents were opened.

[A2] Backend verification - PASSED
What I ran: `./mvnw clean verify` from `backend/springreactdemo/`; the first sandbox attempt could not download the Maven wrapper, so I reran the approved command with network access.
Result: Maven reported `BUILD SUCCESS`; 26 tests ran with 0 failures, 0 errors, and 0 skipped. No JaCoCo report or coverage goal appeared in the build output. Test startup connected to the existing MongoDB at localhost:27017; no database writes were part of this verification run.

[A3] Frontend static checks - FAILED
What I ran: `npm ci`, `npm run`, `npm run lint`, and `npm run build` in `frontend/`; inspected installed top-level ESLint/TypeScript packages and existing `dist/` file names/sizes.
Result: `npm ci` completed (265 packages added; npm reported 9 moderate advisories). Lint failed because ESLint 6.4.0 could not find a configuration; build/typecheck stopped because `tsc` was not found. No unit-test script is configured. Existing `dist/` contains a 1,004,499-byte JS bundle and no `.map` files, but the failed build means these pre-existing artifacts do not verify the current source build or source-map emission.
Likely cause / proposed fix: The frontend scripts reference ESLint and TypeScript tooling that is not available in the installed top-level dependencies, and lint configuration is missing or not being discovered. Reconcile the package manifest/lockfile and lint configuration, then rerun A3; no fix was applied.

[A3] Frontend static checks (rerun) - PASSED
What I ran: Clean-reinstalled the already-declared dependencies; added Vitest as a development dependency, a `test` script, and two API-client unit tests; ran `npm run lint`, `npm run test`, and `npm run build`; checked generated bundle files and the local frontend URL.
Result: ESLint passed; 1 test file and 2 tests passed; TypeScript check and Vite production build passed. JS bundle is 1,004,499 bytes, CSS is 9,660 bytes, and no source maps were emitted. Vite warns that the JS chunk exceeds 500 kB. npm reported 9 moderate advisories during install (not audited here). Only dev tooling/tests, package metadata/lock, and generated `dist/` changed; application runtime source and runtime dependencies were not changed. A localhost:5173 check failed to connect after the reinstall/build; causality is unconfirmed, and the dev server was not restarted pending approval.

[A3] Frontend reachability resolution - PASSED
What I ran: Started Vite with `VITE_BACKEND_PROXY_TARGET=http://localhost:8080` on loopback; it detected port 5173 was already occupied and selected 5174. Then checked `/login` on 127.0.0.1:5173 with an elevated local request.
Result: The project frontend at 127.0.0.1:5173 returned HTTP 200; the earlier connection failure was from the restricted execution context, not evidence that the host service was down. The start attempt also left an additional Vite instance on 127.0.0.1:5174; it has not been stopped pending approval. No credential-bearing page content was inspected for this reachability check.

[A3] Extra Vite instance cleanup - PASSED
What I ran: Sent an interrupt to the tracked Vite terminal session and checked `http://127.0.0.1:5174/` locally.
Result: The terminal session was already gone, and port 5174 returned no HTTP response (connection refused). The extra instance is no longer reachable. The existing frontend on 127.0.0.1:5173 was left untouched.

[A4] Runtime health - PASSED
What I ran: `docker compose ps` (read-only), GET `http://127.0.0.1:8080/actuator/health`, and GET `http://127.0.0.1:5173/login`.
Result: MongoDB container `spring-react-demo-mongodb-1` reports `Up (healthy)`. Backend health returned HTTP 200 with status `UP`; response included only health-group names and overall status, with no component details. Frontend returned HTTP 200. No service was started or stopped.

[A5] Seed data - BLOCKED
What I ran: Checked only whether `DEV_ADMIN_PASSWORD` and the optional `DEV_ADMIN_USERNAME` were present in the exported environment; read the dev seeder source to confirm its default admin username. No authentication request or product query was made.
Result: `DEV_ADMIN_PASSWORD` is not exported in this session, so the authenticated product count could not be checked. The seeder's default admin username is `admin`; no username variable was present. No cookie jar was created and no database data was changed.
Likely cause / proposed fix: The required dev admin password is unavailable in this process environment. Export `DEV_ADMIN_PASSWORD` in the session used for the QA run (do not put it in the report), then authorize a rerun of A5; I did not search files or `.env` for it.

[A5] Seed data (rerun) - BLOCKED
What I ran: Rechecked only whether `DEV_ADMIN_PASSWORD` and optional `DEV_ADMIN_USERNAME` were exported; did not read files or make API requests.
Result: `DEV_ADMIN_PASSWORD` remains unavailable in this process environment, so authentication and the 500-product count check could not run. No temporary cookie jar or database changes.
Likely cause / proposed fix: The credential still is not exported to the agent process. Export it in the session running the QA agent and then ask for another A5 retry; I did not search for it.

[B1] Auth flow - PASSED
What I ran: GET CSRF, POST admin login, GET `/auth/me`, POST logout, and GET `/auth/me` afterward against localhost:8080 using an ephemeral cookie jar. Cookie output was sanitized; the jar was removed by the exit trap.
Result: CSRF/login returned 200; `/auth/me` returned 200 with ADMIN role; logout returned 204 and the subsequent `/auth/me` returned 401. ACCESS_TOKEN cookie was HttpOnly, SameSite=Lax, Path=/, Max-Age=900; decoded JWT lifetime was 900 seconds. Logout set Max-Age=0. Secure was absent, as expected under dev. A follow-up check confirmed no B1 temp directory remained. No product data changed.

[A5] Seed data (retry) - PASSED
What I ran: Checked that `DEV_ADMIN_PASSWORD` was exported without printing its value, fetched a CSRF token, logged in as the seeded admin using the cookie jar in a temporary `/tmp` directory, and requested the first product page with `size=1`.
Result: CSRF and login requests succeeded; the authenticated response reported `totalElements=500`. The cookie jar and its temporary directory were removed by the command's exit cleanup. No product data was changed.

[B2] CRUD as ADMIN - FAILED
What I ran: Authenticated as the dev admin; created one `qa-` product, read it, updated its description, deleted it, fetched it again, and checked the product count. The temporary product was removed.
Result: Create/read/update/delete returned 201/200/200/204; the deleted product returned 404 with a sanitized ProblemDetail. Product count returned to 500. The update API did not accept or return a version: `ProductResponse` has no version field and `PUT` performs a read-then-save, so the required version-aware update was not verifiable. No test data remains.
Likely cause / proposed fix: Version is present on the Mongo document but omitted from the API DTO/update contract. Expose a version token and require it on updates, enforce optimistic locking, and add stale-version tests before rerunning B2; no code changes were applied.

[B2] CRUD as ADMIN (rerun) - FAILED
What I ran: Repeated an admin CRUD cycle with a new `qa-` product and supplied `version: 0` on PUT; checked the response shape, post-delete ProblemDetail, and final collection count.
Result: Create/read/update/delete returned 201/200/200/204; create and update responses had no version field. PUT succeeded despite the supplied version, so version concurrency is not enforced through this API contract. Post-delete returned sanitized 404; count returned to 500 and the temporary record was removed.
Likely cause / proposed fix: The request DTO does not declare a version, and the response omits it; the version property in the submitted JSON was not enforced. Add an explicit version-aware update contract and optimistic-locking tests before another B2 run; no code changes were applied.

[B2] CRUD as ADMIN (version-contract rerun attempt) - FAILED
What I ran: Started the approved localhost B2 check using an ephemeral `/tmp` curl cookie jar. The harness failed parsing the initial CSRF response before login or product operations.
Result: No product record was created or changed, and no credentials, tokens, or cookie values were recorded. The temporary cookie-jar directory was removed. The collection count was not queried in this attempt.
Likely cause / proposed fix: The harness split the curl response on the wrong newline representation. Correct the parsing and rerun B2; no application code changes are needed for this harness error.

[B2] CRUD as ADMIN (version-contract rerun) - PASSED
What I ran: Authenticated as admin using a temporary `/tmp` curl cookie jar; created, read, updated, and deleted one `qa-` product using its returned version; fetched the deleted item and checked the collection count. Removed the cookie jar and its temporary directory.
Result: Create/read/update/delete returned 201/200/200/204. Create and read returned a version; PUT with that version succeeded and returned the incremented version. The deleted item returned a sanitized 404 ProblemDetail. Product count was 500 before and after cleanup; final count was 500. No credentials, tokens, or cookie values were recorded.

[B3] Validation probes - FAILED (harness attempt)
What I ran: Started the approved B3 check against localhost with an ephemeral `/tmp` curl cookie jar. The harness failed parsing the initial CSRF response before login or product probes.
Result: No product data was changed, and validation cases did not run. The temporary cookie-jar directory was removed. No credentials, tokens, or cookie values were recorded.
Likely cause / proposed fix: The harness split the curl status and content-type trailer incorrectly. Fix the response parser and rerun B3; no application changes are needed for this harness error.

[B3] Validation probes - FAILED (parser retry)
What I ran: Retried B3 with a right-split parser for curl's status/content-type trailer. Parsing still failed on the initial CSRF response before login or product probes.
Result: No product data changed; validation cases did not run. The temporary cookie-jar directory was removed. No credentials, tokens, or cookie values were recorded.
Likely cause / proposed fix: The response body and curl metadata are still being mixed in the harness output. Save the response body to a private temporary file with curl `--output`, then parse only the separate `--write-out` metadata before retrying; no application change is needed.

[B3] Validation probes (strict JSON rerun) - PASSED
What I ran: Authenticated as admin with an ephemeral `/tmp` curl cookie jar; tested blank name, negative price/stock, oversized name/category/description, unknown server-controlled fields on POST, wrong type, and malformed JSON. Used a `qa-` fixture for the blank-name PUT probe and removed it afterward.
Result: All nine probes returned HTTP 400 ProblemDetail with sanitized bodies and no stack trace or internal class names. The QA fixture was deleted (204), collection count returned to 500, and the temporary cookie jar/directory were removed. No credentials, tokens, or cookie values were recorded.

[B4] Search, pagination, filters, and sorting - PASSED
What I ran: Authenticated read-only GET checks for baseline totals, page-size and offset limits, category/price filters, text search, invalid price range, invalid sort, and repeatable sort ordering. Removed the temporary curl cookie jar/directory.
Result: Baseline and final totals were 500; page size was capped at 100; offset, minPrice > maxPrice, and non-allowlisted sort were rejected with 400 ProblemDetail. Category/price filters, text search, and stable repeated ordering passed. No product data was changed.

[B5] Product stats - PASSED
What I ran: Authenticated GET `/api/v1/products/stats` and an authenticated one-item product-list query; removed the temporary curl cookie jar/directory.
Result: Stats returned 9 categories whose counts sum to 500, all category counts are positive, and all average prices fall within the seeded 5–2000 range. Product list total was also 500. No product data was changed.

[B3] Validation probes (rerun) - FAILED
What I ran: Authenticated as admin with an ephemeral `/tmp` curl cookie jar; tested blank name, negative price/stock, oversized name/category/description, unknown server-controlled fields, wrong type, and malformed JSON. Used a `qa-` fixture for the blank-name PUT case and removed it afterward.
Result: Eight invalid-input probes returned sanitized 400 ProblemDetails. The request containing unknown `id` and `roles` fields was accepted with 201, so the expected unknown-field rejection failed. The unexpected product and validation fixture were both deleted (204); collection count returned to 500. Cookie jar and temp directory were removed; no credentials or token/cookie values were recorded.
Likely cause / proposed fix: Unknown JSON properties are currently ignored during deserialization. Enable strict unknown-property rejection for API request DTOs (or product write DTOs specifically) and add a regression test asserting POST/PUT with an unknown field returns 400 before rerunning B3. No application fix was applied.

[B6] Optimistic locking - PASSED
What I ran: Authenticated as admin with a temporary `/tmp` curl cookie jar; created one `qa-` product, submitted two PUT requests using the same original version, deleted the fixture, and checked the collection count.
Result: The first PUT returned 200 and incremented the version; the stale PUT returned a sanitized 409 ProblemDetail. Product count was 500 before and after cleanup. The temporary cookie jar/directory were removed; no credentials, tokens, or cookie values were recorded.

[B7] Error handling - FAILED
What I ran: Authenticated invalid-request checks for an unknown API route, PATCH to a product path, POST with unsupported `text/plain` media type, and an oversized invalid product payload. Checked response sanitization and product counts; removed the temporary cookie jar/directory.
Result: Unknown route and PATCH returned 403; unsupported media type returned 500; oversized payload returned sanitized 400. Product count remained 500 and no records were created.
Likely cause / proposed fix: The security/method handling appears to reject these paths before they reach the expected 404/405 handlers, and the unsupported-media exception may be falling through to the generic 500 handler. Inspect request authorization/matcher ordering and add explicit sanitized mappings for `HttpRequestMethodNotSupportedException` and `HttpMediaTypeNotSupportedException`, with regression tests. No code changes were applied.

[B7] Error handling (diagnostic rerun) - BLOCKED
What I ran: Read-only inspection of the main security matcher and API exception advice, then attempted to repeat the authenticated invalid-request probes. Login was throttled with HTTP 429 before any B7 probes ran; removed the temporary cookie jar/directory.
Result: Source inspection confirms `.anyRequest().denyAll()` explains the 403 responses for unknown routes and unsupported methods; this is a default-deny policy and can remain. The exception advice has no dedicated `HttpMediaTypeNotSupportedException` handler, consistent with the earlier unsupported-media 500. No product data changed.
Likely cause / proposed fix: Add an explicit sanitized 415 ProblemDetail handler for unsupported media types and a regression test. Keep the 403 behavior (or adjust B7 expectations to the deny-by-default policy) rather than broadly allowing unmatched paths. A repeat runtime check requires the login rate-limit window to reset; it was not awaited.

[B7] Error handling (rerun after QA limiter configuration) - FAILED
What I ran: Authenticated invalid-request checks for an unknown API route, PATCH to a product path, unsupported `text/plain` media type, and an oversized invalid product payload. Checked ProblemDetail sanitization and product counts; removed the temporary cookie jar/directory.
Result: Unknown route and PATCH returned sanitized 403 Access denied ProblemDetails; unsupported media returned a sanitized 500 Internal server error ProblemDetail; oversized payload returned sanitized 400. Product count remained 500, and no product records were created.
Likely cause / proposed fix: The 403s are expected under the security chain's default-deny rule and do not warrant broadening access. Unsupported media still lacks a specific exception mapping; add a sanitized `HttpMediaTypeNotSupportedException` handler returning 415 and a regression test, then rerun B7. No application code was changed.

[B7] Error handling (post-fix rerun) - PASSED
What I ran: Authenticated invalid-request checks for an unknown API route, PATCH to a product path, unsupported `text/plain` media type, and an oversized invalid product payload. Checked ProblemDetail status/sanitization and product counts; removed the temporary cookie jar/directory.
Result: Unknown route and PATCH returned sanitized 403 Access denied ProblemDetails under the default-deny security rule; unsupported media returned sanitized 415 ProblemDetail; oversized payload returned sanitized 400. Product count remained 500 and no records were created. The unsupported-media handler fix is covered by the backend integration test.

[C1] Access-control matrix - PASSED
What I ran: Exercised list, get-by-id, stats, create/update/delete, `/api/v1/auth/me`, unknown API path, `/actuator/env`, Swagger UI, OpenAPI docs, and `/app-test` as anonymous, USER, and ADMIN. Used one `qa-` product for authorized CRUD and removed it; removed all temporary cookie jars.
Result: Anonymous: reads/auth endpoints and denied paths returned 401; dev Swagger UI redirected (302) and OpenAPI returned 200. USER: reads/stats/me returned 200; writes and denied paths returned 403; docs remained public in dev. ADMIN: reads/stats/me returned 200; CRUD returned 201/200/204; denied paths returned 403; docs remained public in dev. Product count was 500 before and after cleanup. Results match `SECURITY.md` role, actuator, and dev-docs claims.

[C2] CSRF checks - BLOCKED (harness)
What I ran: Authenticated as admin, bootstrapped CSRF, and checked the product count before starting the C2 request cases. The harness stopped while constructing the missing-token request before issuing it; removed the temporary cookie jar/directory.
Result: No CSRF mutation probes ran and no product data changed. Product count remained 500. The harness attempted to concatenate a null header value; no application defect was observed.
Proposed fix: Represent an omitted CSRF header by not adding the header argument, then rerun C2. No code changes are needed.

[C2] CSRF checks (corrected harness rerun) - FAILED
What I ran: Authenticated as admin; submitted product POST requests with missing, incorrect, and correct CSRF headers, then DELETE requests against the valid-token fixture. Cleaned up any remaining products with the `qa-c2-` prefix and verified the collection count.
Result: POST with missing and incorrect CSRF headers both returned 201, as did the valid-token POST. DELETE without a CSRF header returned 204; subsequent DELETE attempts returned 404 because that fixture had already been removed. Two other `qa-c2-` records remained after the run; both were deleted (204 each), restoring the product count from 502 to 500. No credentials or token/cookie values were recorded.
Likely cause / proposed fix: The runtime CSRF filter is not enforcing the required cookie/header token match on state-changing product requests, despite the configured `CookieCsrfTokenRepository`. Review the active filter chain and token request handling, add integration coverage for missing/wrong headers on POST and DELETE plus valid-token acceptance, and change the configuration/handler so only the matching submitted header is accepted. No security code was changed.

[C2] CSRF enforcement remediation - TESTS PASSED; runtime rerun pending
What I ran: Added a cookie/header equality guard for unsafe methods using constant-time comparison and the existing sanitized 403 handler; restored use of the configured CSRF cookie repository (including its cookie flags); added integration coverage for missing/wrong POST and DELETE headers and a matching-header DELETE. Ran the focused regression and `./mvnw verify`.
Result: The focused CSRF test passed. Full backend verification passed: 35 tests, 0 failures/errors. The QA dev backend has not yet been restarted, so C2 still needs its localhost runtime rerun against the updated code. No dev product data was changed by these tests.

[C2] CSRF checks (runtime rerun after restart) - PASSED
What I ran: Against `localhost:8080`, bootstrapped the CSRF cookie, logged in as admin, attempted product POST and DELETE with missing, incorrect, and matching `X-XSRF-TOKEN` headers, then removed any `qa-c2-` fixtures and checked the product total. The temporary cookie jar/directory were removed.
Result: Login returned 200; missing/wrong POST and DELETE each returned 403; matching-token POST returned 201 and matching-token DELETE returned 204. Cleanup succeeded and the product count was 500 before and after. No credentials, tokens, or cookie values were recorded.

[C3] Token abuse and stale-cookie checks - PASSED
What I ran: Against `localhost:8080`, tested a tampered signature and an `alg=none` token, then attempted login with a tampered stale access cookie. Also ran the backend security integration class, which covers a valid signed JWT without a roles claim and a validly signed expired JWT. The temporary cookie jar/directory were removed.
Result: Tampered signature and `alg=none` returned 401; stale-cookie login returned 200. Integration tests confirmed role-less token returns 403 and expired token returns 401. All 18 security integration tests passed. No product data changed and no credentials, token values, or cookie values were recorded.

[C4] Login throttling and generic failures - PASSED
What I ran: Submitted failed logins for a nonexistent username and a known username with an incorrect password, compared normalized ProblemDetail fields, then continued failed attempts until throttled or the bounded probe limit. Stopped immediately at the first 429 and removed the temporary cookie jar/directory.
Result: Both initial failures returned 401 with matching sanitized error fields; a later repeated failure returned 429 (on probe 6). The limiter window was not awaited or reset. No product data changed and no credentials or response bodies were recorded.

[C5] Injection probes - BLOCKED
What I ran: Bootstrapped CSRF and attempted the required admin login before sending the JSON-body and product-query injection probes. Removed the temporary cookie jar/directory.
Result: Admin login returned 429, so no C5 injection probes were sent. No product data changed and no credentials, tokens, or cookie values were recorded.
Likely cause / proposed next step: The C4 login limiter window is still active. Wait for the configured QA window to expire, with approval, then rerun C5. No application changes were made.

[C5] Injection probes (after approved limiter wait) - PASSED
What I ran: Logged in as admin and sent operator-shaped JSON to login, bracketed operator syntax and JSON-like category values, injected sort/filter syntax, and a regex-heavy text query. Removed the temporary cookie jar/directory.
Result: Login JSON injection, category operator, sort injection, and filter injection returned 400; JSON-like category input and regex-heavy query returned 200 without errors. Source inspection confirms q is bound through `TextCriteria.matching`, not interpreted as a regular expression. No product mutations were attempted; no credentials, tokens, or cookie values were recorded.

[C6] Mass-assignment checks - BLOCKED
What I ran: Logged in and read the product baseline, then attempted to create the required `qa-c6-` fixture before the POST/PUT mass-assignment cases. Removed the temporary cookie jar/directory.
Result: Login succeeded but fixture creation returned 403 and no product id, so no mass-assignment payloads or PUT request were sent. No product write was confirmed.
Likely cause / proposed next step: The 403 may be a role authorization or CSRF rejection. Confirm the authenticated role and request token/cookie match without exposing credentials, then retry C6. No application changes were made.

[C6] Mass-assignment checks (diagnostic rerun) - BLOCKED
What I ran: Reauthenticated against `localhost:8080`, checked `/auth/me`, confirmed the reported role was ADMIN, and confirmed the CSRF response token matched the CSRF cookie. Retried the initial `qa-c6-` fixture creation; removed the temporary cookie jar/directory.
Result: Login and `/auth/me` returned 200; the role check and CSRF cookie/header comparison passed. Product creation still returned 403 with no fixture id, so no mass-assignment payload was submitted and no product write was confirmed. No credentials, tokens, or cookie values were recorded.
Likely cause / proposed next step: Since ADMIN role and token/cookie equality are confirmed, the 403 appears to come from another security or request-processing layer. Inspect the sanitized failure response and active security chain, then rerun C6; obtain separate approval before changing application code. No application changes were made.

[C6] Mass-assignment checks (approved diagnostic retry) - BLOCKED
What I ran: Inspected the product authorization and CSRF filter rules, then bootstrapped CSRF on `localhost:8080` and attempted admin authentication using only exported environment variables. Removed the temporary cookie jar/directory.
Result: CSRF bootstrap returned 200 and the token matched its cookie. Admin login returned 400 because the required admin credential variables were not available in this shell; the request stopped before any product endpoint was called. No fixture or product mutation was created. No credentials, tokens, or cookie values were recorded.
Likely cause / proposed next step: The current process does not have the required admin login variables exported. Export the approved admin username/password variables in the execution environment, then retry C6. No application code changes were made.

[C6] Mass-assignment checks (credential availability retry) - BLOCKED
What I ran: Checked whether the approved admin username and password environment variables are present, without reading or printing their values.
Result: The admin password variable is present, but the admin username variable is missing. Per the QA credential rule, no username was guessed or searched for and no localhost API request was made. No product data changed.
Likely cause / proposed next step: Export `DEV_ADMIN_USERNAME` for this QA process, then retry C6. No application code changes were made.

[C6] Mass-assignment checks (retry after user export) - BLOCKED
What I ran: Checked the execution environment for the required admin credential variables before making any localhost request.
Result: `DEV_ADMIN_USERNAME` is still unavailable to the QA runner, so the retry stopped immediately. No login attempt, product request, or product mutation occurred. No credential values were read or recorded.
Likely cause / proposed next step: The export was made in a terminal environment not inherited by this QA execution process. Make the variable available to the process running the QA tools (without sharing its value in chat), then retry C6. No application code changes were made.

[C6] Mass-assignment checks (environment recheck) - BLOCKED
What I ran: Rechecked only whether `DEV_ADMIN_USERNAME` and `DEV_ADMIN_PASSWORD` are exported into the QA runner environment.
Result: The password variable is present, but the username variable remains unavailable. No API request or product mutation was attempted; no secret values were read or recorded.
Likely cause / proposed next step: The username export still is not inherited by the QA process. Make it available in the environment that launches this runner, then request another C6 retry. No application code changes were made.

[C6] Mass-assignment checks (environment recheck 2) - BLOCKED
What I ran: Rechecked presence only for the approved admin username and password environment variables in the QA execution process.
Result: `DEV_ADMIN_USERNAME` remains unavailable while `DEV_ADMIN_PASSWORD` is present. No API calls or product writes were attempted; no credential values were read or logged.
Likely cause / proposed next step: The QA command runner is not inheriting the username export. Restart/relaunch the QA host with the variable exported in its parent environment, or use an approved mechanism that injects it into this process; then retry C6. No application code changes were made.

[C6] Mass-assignment checks (using documented dev username defaults) - FAILED
What I ran: Confirmed `admin` and `user` are the dev usernames from `DevUserSeeder` and `application-dev.yml` (without reading `.env`). Authenticated as `admin`, attempted POST with extra server-managed fields, created a normal `qa-c6-` fixture, attempted PUT with extra fields, read the fixture, deleted it, and checked the collection total.
Result: Admin login and reads succeeded; baseline was 500. POST containing extra fields was rejected with 400. Normal fixture creation returned 201. PUT containing extra fields returned 403; a subsequent GET showed its name, id, and version unchanged. The createdAt comparison differed between create and read responses, so preservation was not conclusively verified at raw string precision. Cleanup DELETE returned 204 and total returned to 500. No credentials, tokens, or cookie values were recorded.
Likely cause / proposed fix: The unexpected PUT 403 needs its sanitized ProblemDetail and active filter/authorization path inspected; it may be CSRF validation or role authorization. Retry with response diagnostics and a single synchronized CSRF cookie/header. Normalize createdAt comparisons to MongoDB's persisted millisecond precision. No application code changes were made.

[C6] Mass-assignment checks (fresh CSRF diagnostic rerun) - BLOCKED
What I ran: Repeated the C6 checks as documented dev user `admin`, refreshed CSRF before each unsafe request, verified each response token matched the single CSRF cookie, captured only the sanitized PUT ProblemDetail fields, checked persisted fields at millisecond timestamp precision, and cleaned up the fixture.
Result: Login returned 200 with ADMIN role; baseline was 500. POST with extra fields returned 400; normal fixture creation returned 201. PUT with extra fields still returned 403 `Access denied` despite the ADMIN role and matching CSRF token/cookie. Follow-up GET showed name, id, version, and createdAt unchanged. Cleanup returned 204 and total returned to 500. No credentials, tokens, or cookie values were recorded.
Likely cause / proposed next step: The 403 is not explained by CSRF equality or the reported role. Run a focused version-aware PUT without extra fields against a qa fixture to determine whether all admin PUTs are denied or only this payload path; inspect the active filter-chain behavior before any code change. No application code changes were made.

[C6] Focused ordinary admin PUT diagnostic - FAILED
What I ran: Authenticated with the documented `admin` username, confirmed `/auth/me` reported ADMIN, created a normal `qa-c6-` fixture, refreshed CSRF before a version-aware PUT without extra fields, read the product, then deleted the fixture and checked the total.
Result: Baseline was 500 and create returned 201. Ordinary version-aware PUT returned 403 `Access denied`; GET confirmed the name and version were unchanged and createdAt was preserved at millisecond precision. Cleanup returned 204 and total returned to 500. No credentials, tokens, or cookie values were recorded.
Likely cause / proposed next step: Admin PUT is denied even without mass-assignment fields, while admin POST works. Inspect filter-chain matching and runtime authorization/CSRF behavior; do not change application code until approved. No application code changes were made.

[C6] Read-only investigation of the apparent PUT denial - ROOT CAUSE FOUND
What I ran: Inspected the active filter-chain matchers, CSRF filter, JWT role conversion, controller/service, and existing admin PUT integration tests; did not access `.env` or send runtime requests.
Result: Security configuration allows `PUT /api/v1/products/**` for ADMIN, and the integration test covers successful admin PUT. The prior QA harness invoked `curl --data-binary` without `-X PUT`; curl therefore sent POST to `/api/v1/products/{id}`, which falls through to the default-deny rule and returns 403. This explains the observed status as a harness method error, not an application authorization defect. No application code or product data changed during this read-only investigation.
Proposed fix: Rerun C6 using an explicit `-X PUT` and the version-aware request body, with the same qa-prefix cleanup/count verification. No application code changes are needed.

[C6] Mass-assignment checks (corrected HTTP method) - PASSED
What I ran: Authenticated as documented dev user `admin`; sent POST with injected id/version/createdAt/roles; created a normal `qa-c6-` fixture; sent an explicit `-X PUT` with the current version plus injected id/createdAt/roles; read the fixture; deleted it and checked the total.
Result: Admin login and `/auth/me` succeeded; baseline was 500. POST with extra fields returned 400. Normal create returned 201. Correct PUT with extra fields returned 400; GET confirmed name, id, version, and createdAt (at persisted millisecond precision) remained unchanged. Cleanup returned 204 and final total was 500. The prior 403s came from the harness omitting `-X PUT`, which made curl send POST to the item URL. No credentials, tokens, or cookie values were recorded; no application code changed.

[C7] CORS origin/method/header checks - FAILED
What I ran: Sent read-only preflight requests to `localhost:8080` for origins `http://localhost:5173`, `http://127.0.0.1:5173`, and `http://evil.example`; also tested disallowed PATCH and `x-not-allowed` header requests. Recorded only statuses and CORS headers.
Result: `http://localhost:5173` preflight for PUT returned 200 with that exact ACAO origin, credentials enabled, and only configured methods/headers. The `127.0.0.1` origin returned 403, though the checklist expects it allowed. `evil.example`, PATCH, and `x-not-allowed` were all rejected with 403. No wildcard origin was observed and no data changed.
Likely cause / proposed fix: The active runtime CORS configuration does not include `http://127.0.0.1:5173` (possibly due an environment override). Add that exact origin to the dev CORS allowlist, without using `*`, restart the backend, and rerun C7. No application code changes were made.

[C7] CORS configuration follow-up diagnosis - CAUSE NARROWED
What I ran: Read `application-dev.yml`, `application-test.yml`, the `@Value` binding in `SecurityConfiguration`, and the Vite/API base URL configuration; repeated read-only preflights to `localhost:8080` for localhost, loopback, and an untrusted origin.
Result: Both Spring YAML profiles correctly specify both exact frontend origins at `app.security.cors.allowed-origins`. Runtime still allows only `http://localhost:5173` (200 with explicit ACAO and credentials), while `http://127.0.0.1:5173` and `evil.example` receive 403. Vite's API client defaults to relative `/api`; an absolute `VITE_API_BASE_URL` would cause browser CORS checks, while the dev proxy uses `VITE_BACKEND_PROXY_TARGET`. `.env` was not opened and no values were read.
Likely cause / proposed fix: The runtime effective property differs from the YAML: likely `CORS_ALLOWED_ORIGINS` or `APP_SECURITY_CORS_ALLOWED_ORIGINS` environment override, command-line override, active-profile/config import mismatch, or a different/stale application instance. Confirm the active backend profile and whether the effective allowlist contains both exact origins; do not use a wildcard. No application code or data changed.

[C7] Runtime source verification and corrected restart attempt - BLOCKED
What I ran: Inspected host listener/process metadata using a strict allowlist of non-secret fields, checked only relevant environment/config-source keys, confirmed the Spring profile, stopped the single verified backend/Maven process as part of the requested restart, and launched once with an exact two-origin command-line allowlist. Checked the debug session and port once after launch.
Result: The sole backend listener was the project Spring Boot main class under Maven, profile `dev`; no duplicate listener/container was found. Its inherited `CORS_ALLOWED_ORIGINS` was `http://localhost:5173`, overriding the correct YAML default. No JVM/CLI CORS/profile override or external Spring config location/import was found in process metadata. The debug launch did not remain active and port 8080 is now unreachable; the launch environment lacks `JWT_SECRET`. No secret values or `.env` contents were exposed or modified. No code/config files were changed; only this QA report was updated.
Likely cause / proposed next step: Start the backend from an environment that already has its required secret variables, overriding only `CORS_ALLOWED_ORIGINS` with the two exact origins. Do not share secret values. Once the user confirms the backend is up, rerun the three CORS checks. No automatic relaunch was attempted after the failed start.

[C7] CORS checks (after user restarted with corrected runtime allowlist) - PASSED
What I ran: Sent read-only OPTIONS preflights to `localhost:8080` for `http://localhost:5173`, `http://127.0.0.1:5173`, and `http://evil.example`, requesting GET with the configured content-type and CSRF headers. Captured status and CORS response headers only.
Result: `localhost` returned 200 with exact ACAO and credentials=true; `127.0.0.1` returned 200 with exact ACAO and credentials=true; `evil.example` returned 403 with no ACAO/credentials headers. No wildcard origin was returned and no data changed. No secrets or `.env` contents were accessed.

[C8] Headers and leakage - PASSED
What I ran: Checked localhost health, actuator/env, anonymous auth, unknown API, and dev-only docs responses; made one admin login using only the exported password variable and documented default username, then checked authenticated `/auth/me`, product list, and actuator/env. Inspected only the relevant checked-in management/docs settings; no credential, token, cookie, or response body was printed during the authenticated checks.
Result: Security headers included `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, and no-cache directives on anonymous and authenticated responses. No `Server` or `X-Powered-By` header was present. Health returned only `{"groups":["liveness","readiness"],"status":"UP"}`; authenticated `/actuator/env` returned 403. Docs were available in the active dev profile as configured; global docs defaults are disabled and only health is configured for Actuator exposure. Sampled auth failure returned a sanitized ProblemDetail without stack trace/class details. No product data or files other than this QA report changed.

[C9] Log hygiene - BLOCKED

What I ran: Searched the workspace for backend `.log` files and checked for a running Java/Maven process using only process IDs and executable names. Did not inspect `.env`, print process arguments, or access credentials, tokens, cookies, or request bodies.
Result: No backend log files were present in the workspace, and no backend Java/Maven process was visible to this QA runner, so there were no accessible test-period logs to scan. No secrets or cookie values were exposed, and no application or data state changed.
Likely cause / proposed next step: The backend runs in a separate terminal/environment whose output is not available to this runner. Provide an accessible log file path or make the relevant terminal log available (without sharing unredacted secrets); then retry C9. This report does not claim that inaccessible logs were clean.

[C9] Log hygiene (retry after backend restart) - BLOCKED
What I ran: Rechecked backend-scoped `.log` files and Java process stdout/stderr targets after the user restarted the backend. Reported only whether log paths/targets were accessible; did not inspect process arguments or print any log content.
Result: No backend `.log` file was found and no Java process/output target was visible in this QA runner, despite the backend being restarted in the user's VS Code terminal. Thus no test-period logs could be scanned; this does not establish that the logs are clean. No application or data state changed.
Likely cause / proposed next step: The VS Code terminal/process is outside this runner's visible filesystem/process namespace. Provide an accessible, appropriately redacted log file or share the VS Code terminal output through an approved mechanism; then retry C9. Do not paste credentials, JWTs, or cookie values.

[C9] Log hygiene (one-shot traffic and scan) - INCOMPLETE
What I ran: Ran the six requested localhost requests in a 60-second one-shot process and scanned `logs/backend-qa.log` without printing matching lines or secret values. The process read both password variables from the environment; no product write was accepted and the product total remained 500.
Result: Statuses were wrong login 401, ADMIN login 200, tampered cookie 401, no-CSRF product POST 403, validation product POST 403, and operator-login payload 403. The tampered-cookie response cleared the script's shared cookie jar, so the last two requests did not verify the intended authenticated validation/injection paths. Log matches: canary 0 (lines none); admin password 0 (none); user password 0 (none); JWT-like 0 (none); Cookie/Set-Cookie values 0 (none); request-body markers 0 (none); logged stack markers 0 (none); client response stack traces 0 (none). The temporary QA runner script was removed. No product data changed.
Likely cause / proposed fix: The QA harness merged the tampered-cookie response's clearing cookie into the valid ADMIN cookie jar. Use an immutable copy of the valid ADMIN cookies for later requests, then rerun C9 with a fresh log capture. No production code change is indicated.

[C9] Log hygiene (corrected one-shot rerun) - PASSED
What I ran: Used a non-interactive run with a 60-second timeout to generate the six requested localhost requests, preserving a separate valid ADMIN cookie snapshot after the tampered-cookie probe. Scanned only log bytes appended during this run; compared the canary and environment password values in memory and did not print any matching text.
Result: Statuses were wrong login 401, ADMIN login 200, tampered cookie 401, no-CSRF product POST 403, validation product POST 400, and operator-login payload 400. Product total remained 500 before and after; cleanup was not needed. Log matches: canary 0 (lines none); admin password 0 (none); user password 0 (none); JWT-like strings 0 (none); Cookie/Set-Cookie values 0 (none); request-body markers 0 (none); backend stack markers 0 (none); client response stack traces 0 (none). No matching lines or secret values were exposed.

[A5] Seed data (recheck after Mongo test-profile isolation) - PASSED
What I ran: Authenticated as the dev `user` account using only its exported password variable, then requested the first page of products from `localhost:8080`. No writes were sent.
Result: Login returned 200; product list returned 200 with `totalElements=500`. No product data changed.

[D1] Frontend npm audit - PASSED
What I ran: `npm audit --json` from `frontend/`; the sandbox blocked output setup on the first attempt, so the same audit was rerun with approved elevated execution. No packages were installed or updated.
Result: Audit covered 304 dependency entries and reported 9 moderate vulnerabilities, 0 high, and 0 critical. npm reports fixes available; suggested fixes include major-version changes for ESLint and `typescript-eslint`. No fixes were applied and no application files were changed.

[D2] Maven dependency update report and scanner proposal - PASSED
What I ran: `./mvnw versions:display-dependency-updates` from `backend/springreactdemo/`; reran with elevated network access after the sandbox blocked the wrapper download. Maven fetched the wrapper, Versions plugin, and metadata into the local Maven cache. No vulnerability database was downloaded.
Result: The read-only report completed with `BUILD SUCCESS`. Spring Boot-managed dependencies are listed with 4.2.0-RC2 as an update candidate from 4.1.2; this is a release candidate, not a stable-upgrade recommendation. No dependency declarations or project files changed (`git status` clean; `git diff --check` passed). Proposed scan: invoke OWASP Dependency-Check Maven on demand without adding it to `pom.xml`; its first run requires vulnerability-data download and remains pending separate approval.

[D3] Secret scanning (approved rerun) - PASSED
What I ran: Checked for Gitleaks (not installed), then ran an offline, redacted pattern scan of tracked working-tree files and reachable Git history. The sandbox blocked Git subprocess execution; the scan completed with approved elevated local execution. No scanner installation, network access, or .env content access occurred.
Result: Inspected 87 tracked file entries and 261 distinct historical file versions across 243 commits reachable from all local refs; excluded .env contents and generated/dependency directories. Found 28 candidate locations: 5 placeholders, 12 environment/code references, 8 code/type declarations, and 3 test fixtures; 0 suspected real secrets remained after classification. No literal private keys, provider tokens, AWS keys, or signed JWTs matched the configured patterns. No .env paths were present in reachable history. Only locations and classifications were emitted, never matching lines or values.
Result: This is the approved pattern-based fallback, not a Gitleaks or entropy scan, and does not cover unreachable Git objects or ignored/untracked files. No application files, services, dependencies, or database records changed; only this ignored QA report was appended. Git status was clean and git diff --check passed before the report append.

[D4] Built frontend bundle - PASSED
What I ran: Offline inspection of all existing frontend/dist files using secret/credential/URL patterns, source-map checks, and AST inspection with the already-installed TypeScript package. Compared the two localhost URL candidates with the installed React Router production sources; no dependency installation or external requests occurred.
Result: Inspected 5 files totaling 1,029,288 bytes, built on 2026-11-05; no rebuild was performed. Secret/credential/database-URI/local-filesystem pattern matches: 0. Application-specific internal API URL matches: 0; the two localhost literals in the JavaScript bundle (line 9, columns 88773 and 96146) are framework URL-parsing bases, not backend request destinations. AST inspection confirmed that fetch uses the relative /api base.
Result: Production source-map files: 0; sourceMappingURL references, including inline references: 0. Both permitted password environment variables were unavailable, so exact-value password comparisons were not performed; the result covers the stated static pattern checks, not proof that every possible secret is absent. No .env files were read or matching values printed.
Result: No application code, build output, dependencies, services, or database records changed. Only this ignored QA report was appended.

[E1] Playwright setup plan - PASSED
What I ran: Read-only inspection of frontend package scripts, Vite/TypeScript/ESLint configuration, routes, login/auth/API code, Git exclusions, and the documented QA/security rules. Checked local Playwright availability and presence only of permitted credential variables; confirmed seeded usernames from DevUserSeeder. No service requests were sent.
Result: No existing Playwright configuration or e2e directory was found; @playwright/test is not installed. Proposed configuration: localhost:5173 baseURL, Chromium only, one worker, no retries or automatic service startup, *.e2e.ts discovery separate from Vitest, and trace/video/screenshots disabled. A custom allowlist reporter will emit only fixed test IDs, status, duration, and sanitized reason codes, never raw errors, stdout, bodies, headers, cookies, or credential values.
Result: Proposed files after approval: frontend/playwright.config.ts, frontend/e2e/support/fixtures.ts, frontend/e2e/support/qa-api.ts, frontend/e2e/support/safe-reporter.ts, frontend/tsconfig.e2e.json, and docs/qa/playwright-plan.md; approved implementation would also update frontend/package.json, frontend/package-lock.json, and root .gitignore. Test cases E2-E9 will be added/run only with their respective item approvals. Artifact exclusions must cover test-results, playwright-report, traces, videos, and screenshots before tests run; no authentication storage-state files will be written.
Result: Credentials will stay in memory and come only from the approved environment variables; missing optional usernames use admin/user. Both password variables are currently unavailable, which prevents later live authentication checks but not this setup plan. Browser/helper traffic will be restricted to localhost project origins; qa-owned record IDs will be tracked and cleaned in finally blocks with the final total verified as 500. Stop on 429 without waiting or restarting services. Installation, Chromium download (including its browser CDN), setup/documentation changes, and implementation validation remain pending explicit approval; no test or setup files were created. Only this ignored QA report was appended.

[E1] Playwright setup implementation - PASSED
What I ran: Implemented the approved config, local-only browser/API fixtures, qa-owned write/cleanup guards, sanitized reporter, separate E2E typecheck, offline harness safety tests, artifact Git exclusions, npm scripts, and setup documentation. Installed pinned @playwright/test 1.65.0 (three npm packages) and downloaded Chromium Headless Shell 158.0.8127.18 plus its FFmpeg helper; no OS packages or services were changed. Sandbox npm DNS/browser restrictions required elevated execution.
Result: Lint, E2E typecheck, and all 10 unit tests passed (7 new offline harness tests; 3 existing API tests unchanged). Production build passed with unchanged CSS/JS asset hashes and the existing large-chunk warning. Editor diagnostics and git diff --check were clean. Browser test discovery correctly reports zero E2-E9 tests after removing the temporary setup probe; no live UI item was run.
Result: An offline Chromium probe verified external navigation blocking, raw error/page-marker redaction, and refusal of a product POST without a verified qa-owned fixture. Two intentionally expected failures exercised redaction and the write guard; the overall probe passed. Artifact marker matches: 0; screenshot/video/HAR/trace archives: 0. The temporary probe was removed, and the remaining sanitized artifacts are ignored.
Result: Created frontend/playwright.config.ts, frontend/tsconfig.e2e.json, four frontend/e2e/support files, and docs/qa/playwright-plan.md; updated root .gitignore and frontend package manifest/lock. QA documentation remains ignored by the existing docs/ rule. Only test/tooling files changed; ignored build output was regenerated. No .env file access, app-service traffic, database changes, service starts/restarts, commits, or pushes occurred.
Result: Both approved password variables remain unavailable to the QA runner. E2 requires separate approval plus credentials inherited by this runner and running user-managed frontend/backend services; do not paste secrets or start services automatically.

[E2] Auth UI - BLOCKED
What I ran: Checked presence only of DEV_ADMIN_PASSWORD and DEV_USER_PASSWORD, then made read-only GET reachability checks to localhost:8080/actuator/health and localhost:5173/login. Retried reachability outside the sandbox after it rejected connections with EPERM; no login or credential-bearing requests were sent.
Result: Both required password variables are unavailable in the QA runner environment. Backend health returned HTTP 200; the frontend connection was refused at localhost:5173 outside the sandbox. No authentication UI scenarios ran, so none are claimed to pass.
Result: No .env files were read, secrets printed, test files created, services changed, or product records modified. Existing E1 working-tree changes were preserved; only this ignored QA report was appended.
Likely cause / proposed fix: The frontend is not listening at the approved localhost origin, and terminal-exported credentials are not inherited by this runner. Start the frontend manually from frontend/ using npm run dev -- --host localhost --port 5173 --strictPort, and make the approved password variables available to the process hosting the QA runner without sharing values in chat. Then request an E2 retry; do not start services automatically or proceed to E3.

[E2] Auth UI (prerequisites-ready retry) - FAILED
What I ran: Confirmed both permitted password variables are present without printing values; checked localhost:5173/login (200). Added frontend/e2e/auth.e2e.ts for the approved E2 scenarios, passed lint and E2E typecheck, and ran npm run test:e2e -- auth.e2e.ts with the credential-safe reporter. E2 restricts browser HTTP/WebSocket traffic to the localhost:5173 frontend origin and uses lowercase seeder usernames; no 127.0.0.1 origin was used.
Result: The first scenario, E2.anonymous-invalid, timed out after 30,022 ms; the stop-on-first-failure setting prevented the USER and ADMIN scenarios from running. No successful authentication/UI session flow is claimed. No 429 was observed.
Result: A separate read-only browser diagnostic, with all writes blocked, reached /login and observed anonymous /auth/me responses of 401. Exact Username and Password label locators each matched 0 inputs; prefix label locators each matched 1. This identifies a test-locator mismatch with the required MUI input labels, not evidence of an application authentication failure.
Result: Artifact scan found 0 matches for either real environment password, JWT-looking strings, or Cookie/Set-Cookie headers; no screenshot/video/HAR/trace files were created. No .env files were accessed, product writes sent, services changed, dependencies installed, or application code modified. Only the approved E2 test file and this ignored report were added/updated; existing E1 changes were preserved.
Likely cause / proposed fix: Correct only the required-marker-sensitive getByLabel calls in frontend/e2e/auth.e2e.ts at lines 17, 18, and 60 to anchored label patterns accepting the required marker, then rerun E2. Do not change the login component or backend. This locator correction and rerun remain pending user approval; do not proceed to E3.

[E2] Auth UI (approved locator correction and rerun) - PASSED
What I ran: Changed only the three Username/Password locators in frontend/e2e/auth.e2e.ts to anchored patterns accepting optional required-field markers. Preserved all assertions, passed npm run lint and npm run typecheck:e2e, and reran npm run test:e2e -- auth.e2e.ts with the sanitized reporter and environment-only passwords. Browser traffic used localhost:5173 and its relative API proxy only; no 127.0.0.1 origin was used.
Result: All 3 scenarios passed: anonymous protected-route redirects and invalid-login error; USER login, session restoration after reload, and logout; ADMIN login, reload restoration, and mid-session 401 redirect. Invalid login returned 401, both valid logins returned 200, and logout returned 204, removed the access cookie, and left /auth/me returning 401. Clearing only the isolated ADMIN browser's access cookie caused a real product-list 401 and redirect to login. No 429 occurred.
Result: Both USER and ADMIN authenticated product-count reads returned 500. No product writes or cleanup were needed; no application code, services, or dependencies changed. No .env files were accessed and no credentials, tokens, or cookie values were printed or saved by the tests.
Result: Artifact scan found 0 matches for either real environment password, JWT-looking strings, or Cookie/Set-Cookie headers (all line lists empty). Only ignored test-results/.last-run.json remained; no screenshot/video/HAR/trace files were created. Editor diagnostics and git diff --check were clean. Existing E1 changes were preserved; only the approved test locator corrections and this ignored QA report were updated. E3 remains pending separate approval.

[E3] Role-based UI - PASSED
What I ran: Added frontend/e2e/roles.e2e.ts, passed npm run lint and npm run typecheck:e2e, and ran npm run test:e2e -- roles.e2e.ts with the credential-safe harness. Used one USER login with its environment password and lowercase username user; browser HTTP/WebSocket traffic was restricted to localhost:5173. No services were started or changed.
Result: The scenario passed in 3,709 ms. Login and /auth/me returned 200; identity checks confirmed USER and no ADMIN role. After the catalogue populated with 10 data rows, no create/edit/delete controls or Actions column were present, including hidden-role queries. Direct navigation to /products/new and the edit URL for an actual existing product both redirected to /products and retained the read-only catalogue.
Result: Observed 0 product-write requests; authenticated product totals were 500 before and after. No product cleanup was necessary and no 429 occurred. No application source, dependencies, or services changed; only the approved E3 test file and this ignored report were added/updated, preserving existing E1/E2 work.
Result: Artifact scan found 0 matches for either real environment password, JWT-looking strings, or Cookie/Set-Cookie headers (all line lists empty). Only ignored test-results/.last-run.json remained; no screenshot/video/HAR/trace files were created. No .env files or secret values were exposed. Editor diagnostics and git diff --check were clean. E4 remains pending separate approval.

[E4] Product list - PASSED
What I ran: Added frontend/e2e/product-list.e2e.ts, passed npm run lint and npm run typecheck:e2e, and ran npm run test:e2e -- product-list.e2e.ts using one USER login, environment-only credentials, and the safe reporter. Browser HTTP/WebSocket traffic was restricted to localhost:5173. Loading/empty/error responses were mocked; search, filtering, sorting, pagination, recovery, and final count checks used the live API through the frontend proxy.
Result: The scenario passed in 8,246 ms. Verified five loading skeletons while a response was held; the empty message, zero-count pagination, and disabled Next control; a sanitized simulated 500 ProblemDetail with Retry; and successful retry recovery to 500 live products. These controlled UI-state mocks are not backend failures.
Result: Next/Previous navigation rendered the correct API rows and pagination labels; live pages had 10 records and disjoint IDs. Controlled-clock search produced no request before the debounce delay, exactly one request for the final term afterward, matching live results, and reset pagination to page 0. Ascending/descending price sorting matched API order, displayed rows/prices, and aria-sort. Category plus minimum/maximum price filters produced matching live data; Clear restored the unfiltered view.
Result: Observed 0 product-write requests and a final authenticated count of 500; no cleanup was needed and no 429 occurred. Only the approved E4 test file and this ignored report were added/updated; application source, dependencies, services, and existing E1-E3 tests were unchanged. No .env file access, service changes, or external-site requests occurred.
Result: Artifact scan found 0 matches for either real environment password, JWT-looking strings, or Cookie/Set-Cookie headers (all line lists empty). Only ignored test-results/.last-run.json remained; no screenshot/video/HAR/trace files were created. Editor diagnostics and git diff --check were clean. E5 remains pending separate approval.

[E5] Create/Edit - PASSED
What I ran: Added frontend/e2e/product-form.e2e.ts, extended QaApi with an explicitly allowlisted per-helper origin so E5 browser/helper/cleanup traffic all uses localhost:5173, and extended existing URL-safety assertions without removing tests. Corrected an initial new-test matcher typing issue before execution, then passed npm run lint, npm run typecheck:e2e, and all 10 unit tests. Ran npm run test:e2e -- product-form.e2e.ts with environment-only ADMIN credentials, qa-owned mutation guards, finally cleanup, and the safe reporter.
Result: The scenario passed in 7,517 ms. Client checks covered required name/category, negative price/stock, decimal precision, fractional stock, excessive tags/tag length, invalid/deep JSON specs, and text-field maxlength attributes; rejected client inputs sent 0 create requests. A guarded request override sent negative price/stock on an otherwise qa-owned product to the real backend; its 400 application/problem+json response was displayed beside both fields, and the collection remained 500.
Result: One run-owned qa- product was created via the UI (201; count 501), edited with its loaded version (200; version increased), and read back from the API. A full reload preserved its name, category, price, stock, description, tags, nested specs, and inactive flag. A separate guarded update advanced its version; submitting the stale UI edit returned a real 409 ProblemDetail, displayed the conflict message, and left the newer name/version unchanged.
Result: Finally cleanup removed the run-owned record and verified totalElements=500. No 429 occurred. No application source, dependencies, services, or existing E2-E4 tests changed; only E5 test/helper tooling, extended safety assertions, and this ignored QA report were updated. No .env files were accessed and no credentials, tokens, cookie values, or sensitive bodies were printed or persisted by the harness.
Result: Artifact scan found 0 matches for either real environment password, JWT-looking strings, or Cookie/Set-Cookie headers (all line lists empty). Only ignored test-results/.last-run.json remained; no screenshot/video/HAR/trace files were created. Editor diagnostics and git diff --check were clean. E6 remains pending separate approval.

[E6] Delete - PASSED
What I ran: Added frontend/e2e/delete.e2e.ts, passed npm run lint and npm run typecheck:e2e, and ran npm run test:e2e -- delete.e2e.ts with the safe reporter. Used environment-only ADMIN credentials, one run-owned qa- fixture, guarded helper/UI writes, and independent finally cleanup. All browser/helper/cleanup traffic used localhost:5173; no 127.0.0.1 origin was used.
Result: The scenario passed in 4,382 ms. Starting baseline was 500; fixture creation raised it to 501. Filtering to its exact category showed only the owned product. The confirmation dialog named the correct product; Keep product closed it, sent 0 DELETE requests, preserved its name/version, and left the total at 501.
Result: Confirming Remove product sent exactly 1 UI DELETE for the owned ID and returned 204. The automatic list refetch returned 0 filtered records and displayed the empty state; the dialog closed and the delete control disappeared. A subsequent GET returned 404. Clearing the category refreshed the full catalogue to 500 and rendered 10 rows; finally cleanup independently verified 500 with no residual fixture.
Result: No 429 occurred. No application source, dependencies, services, or existing E1-E5 tests changed; only the approved E6 test file and this ignored QA report were added/updated. No .env files were accessed and no credentials, tokens, cookie values, or sensitive bodies were printed or saved by the harness.
Result: Artifact scan found 0 matches for either real environment password, JWT-looking strings, or Cookie/Set-Cookie headers (all line lists empty). Only ignored test-results/.last-run.json remained; no screenshot/video/HAR/trace files were created. Editor diagnostics and git diff --check were clean. E7 remains pending separate approval.

[E7] Dashboard - PASSED
What I ran: Added frontend/e2e/dashboard.e2e.ts, passed npm run lint and npm run typecheck:e2e, and ran npm run test:e2e -- dashboard.e2e.ts with one environment-credential USER login and the safe reporter. Browser HTTP/WebSocket requests were restricted to localhost:5173. Real API statistics were used for chart/metric comparisons; empty/error states used intercepted responses only.
Result: The scenario passed in 6,134 ms. Live category counts summed to 500; category counts and average prices were positive/finite. Product/category totals and the weighted-average metric matched the API-derived values. Both charts had one bar per category; hovering every bar verified its exact category label and count/average-price tooltip against the live API response.
Result: An intercepted empty stats response displayed zero-valued metrics and both empty-chart messages without an error alert. A simulated 500 ProblemDetail displayed its safe error message and Try again control. Retry recovered the same live statistics, restored metrics and chart bars, and removed error/empty states. These controlled mocks did not empty the database or cause a backend failure.
Result: Observed 0 product-write requests and final authenticated totalElements=500; no cleanup was needed and no 429 occurred. Only the approved E7 test file and this ignored QA report were added/updated. No application source, dependencies, services, or existing E1-E6 tests changed. No .env files were accessed and no credentials, tokens, cookie values, or sensitive bodies were printed or persisted by the harness.
Result: Artifact scan found 0 matches for either real environment password, JWT-looking strings, or Cookie/Set-Cookie headers (all line lists empty). Only ignored test-results/.last-run.json remained; no screenshot/video/HAR/trace files were created. Editor diagnostics and git diff --check were clean. E8 remains pending separate approval.

[E8] Browser security - PASSED
What I ran: Added frontend/e2e/browser-security.e2e.ts, passed npm run lint and npm run typecheck:e2e, and ran npm run test:e2e -- browser-security.e2e.ts with the safe reporter. An ADMIN helper created/cleaned one run-owned qa- probe; a USER browser viewed it. Passwords came only from the approved environment variables. All browser/helper/cleanup traffic used localhost:5173.
Result: The scenario passed in 4,386 ms. The access cookie was present with HttpOnly, root Path, and SameSite=Lax; page JavaScript could not read its name/value or a JWT-looking cookie. localStorage and sessionStorage each contained 0 entries, 0 auth-related keys, and 0 JWT-looking values at the checked points before and after reload. Secure was intentionally not required for HTTP dev, as documented. No raw cookie/storage values were returned to assertions or reports.
Result: A product name containing an image/onerror alert probe retained its run-owned prefix and was stored in the real collection. Its name rendered as exact literal text with 0 child elements, no injected img/script/onerror elements, 0 probe image requests, and 0 dialogs, including after full reload. The filtered API result contained only the owned ID; the USER browser sent 0 product writes.
Result: Baseline was 500, probe creation raised it to 501, and independent finally cleanup deleted only the probe and verified totalElements=500. No 429 occurred. Only the approved E8 test file and this ignored QA report were added/updated; application source, dependencies, services, and existing E1-E7 tests were unchanged. No .env files were accessed and no credentials, tokens, cookie values, or sensitive bodies were printed or persisted by the harness.
Result: Artifact scan found 0 matches for either real environment password, JWT-looking strings, or Cookie/Set-Cookie headers (all line lists empty). Only ignored test-results/.last-run.json remained; no screenshot/video/HAR/trace files were created. Editor diagnostics and git diff --check were clean. E9 remains pending separate approval.

[E9] Routing/errors - PASSED
What I ran: Added frontend/e2e/routing-errors.e2e.ts, passed npm run lint and npm run typecheck:e2e, and ran npm run test:e2e -- routing-errors.e2e.ts with the safe reporter. One USER login used only the approved environment credentials; browser HTTP/WebSocket traffic was restricted to localhost:5173. Faults were injected only in the isolated test browser, without changing services or application code.
Result: The single selected scenario passed in 6,328 ms. An unknown route displayed the 404 heading and its Back to overview link restored the live dashboard showing 500 products. The original long test title exceeded the safe reporter's item-name pattern, so its passed record was labelled SETUP; the title was shortened afterwards for correct E9 identification in future runs. No additional runtime run was performed.
Result: An intercepted malformed statistics response triggered the real top-level error boundary. Its generic alert exposed no tested error/type/source-stack markers, removed the chart, and its Reload page button restored the live dashboard and 500-product metric after normal responses resumed.
Result: Aborted product GETs exhausted the configured retry and showed a safe connection-error alert with Retry. Retry restored the 10-row table and 1-10 of 500 pagination. With this browser context truly offline, navigator.onLine was false, a debounced search remained editable, the product heading/navigation shell remained available, and no fatal boundary or login redirect occurred. Reconnecting resumed the queued search with HTTP 200; clearing it restored the 500-product list. This verifies an already-loaded SPA, not offline initial-page loading or an offline banner.
Result: Observed 0 product-write requests; the final authenticated list returned totalElements=500. No cleanup was needed, no 429 occurred, and browser connectivity was restored in finally. Only this test and the pre-approved ignored QA report were added/updated for E9; application source, dependencies, services, and existing E1-E8 tests were unchanged. No .env files were accessed and no credentials, tokens, cookie values, or sensitive bodies were printed or persisted by the harness.
Result: Artifact scan found 0 matches for either actual environment password, JWT-looking strings, or Cookie/Set-Cookie headers (all line lists empty). Only ignored test-results/.last-run.json remained, with 0 screenshot/video/HAR/trace files. Lint, TypeScript checks, editor diagnostics, and git diff --check passed. F1 remains pending separate approval, including any required dependency installation.

## Approved contract/configuration follow-up (partial; stopped at C6 harness failure)

Pre-change verification: Ran the one-shot docs/qa/unknown-fields-proof.mjs with a 60-second timeout against localhost:8080. POST containing extra id/roles already returned 400; no product was created, so a GET proving ignored fields/server-generated identity is not applicable to the current strict runtime. Finally cleanup found no owned records and verified total=500. No rejection policy was weakened to recreate the historical issue.

Source/configuration findings: application.yml already sets spring.jackson.deserialization.fail-on-unknown-properties=true. The packaged Spring Boot 4.1.2 Jackson module's configuration metadata confirms spring.jackson.deserialization is a map of Jackson 3 tools.jackson.databind.DeserializationFeature values. The packaged Mongo module confirms spring.mongodb.uri. application-dev.yml already uses spring.mongodb.uri=${MONGODB_URI}; application-test.yml already uses spring.mongodb.uri=${MONGODB_TEST_URI}. Neither contains the deprecated URI middleman or retained comment; both retain spring.data.mongodb.auto-index-creation. These configuration files were not changed. Replacing the test variable with MONGODB_URI would undo existing isolation and has not been done.

Read-only test-isolation report before Maven execution: SpringreactdemoApplicationTests and AuthSecurityIntegrationTest activate test and therefore require MONGODB_TEST_URI, without fallback to exported MONGODB_URI. AuthSecurityIntegrationTest mocks UserRepository and ProductService. ProductServiceTest mocks ProductRepository and MongoTemplate; its saves/deletes are mock interactions, not database writes. DevApiDocsNotFoundIntegrationTest activates dev but overrides MONGODB_URI with a dedicated local docs-test database through higher-precedence @SpringBootTest properties, sets product seed count=0, disables automatic indexes, and mocks UserRepository (including user-seeder operations). Context tests may create real Mongo clients/monitor connections; no current test performs real product/user inserts, updates, or deletes. Exporting only MONGODB_URI does not select the dev database for these tests; the test profile fails unresolved without its own URI. Explicitly pointing MONGODB_TEST_URI or a higher-precedence direct URI override at dev would remain unsafe. No isolation changes were made, and the existing SECURITY.md warning remains intact.

Diff summary: frontend/src/api/client.ts now explicitly serializes only the eight declared product write fields, adding version only on PUT. frontend/src/api/client.test.ts adds two cases verifying response-only/unknown fields cannot leak into POST/PUT payloads, while preserving existing version testing. AuthSecurityIntegrationTest adds independent POST/PUT rejection checks for id, roles, createdAt, updatedAt, arbitrary unknown fields, and POST version, without removing existing tests. Three memory-only QA scripts were created under ignored docs/qa; no secrets, tokens, cookies, or sensitive response bodies are emitted. Existing unrelated worktree changes were preserved.

Static/focused verification: npm run lint, npm run typecheck:e2e, and all 12 frontend unit tests passed. The focused AuthSecurityIntegrationTest run passed 19 tests, 0 failures/errors/skips, using Maven offline mode and an explicitly dedicated unauthenticated localhost test URI. The first restricted-process attempt could not execute successfully; elevated execution passed. Raw Maven output was suppressed to avoid diagnostic leakage. This focused test run is not A2 clean verify; production frontend build and E5 have not yet run for this follow-up.

[B2] CRUD as ADMIN (approved contract follow-up) - PASSED
What I ran: Ran B2 sequentially in docs/qa/product-contract-checks.mjs against localhost:8080 using environment-only ADMIN credentials, in-memory cookies/CSRF, one run-owned qa- product, and finally cleanup.
Result: Create/read/update/delete returned 201/200/200/204; the deleted record returned sanitized 404 ProblemDetail. The generated id had ObjectId shape and PUT incremented the returned version. Count was 500 with zero qa- products before the test and after cleanup. No secrets or bodies were printed.

[B3] Validation probes (approved contract follow-up) - PASSED
What I ran: Ran 29 invalid POST/PUT probes: blank name, negative/zero/over-precision price, negative stock, oversized name/description/category/tags, operator-shaped specs, wrong types, extra id/roles, and malformed JSON. Used a run-owned qa- update fixture and removed it afterwards.
Result: All 29 probes returned sanitized 400 ProblemDetail and the update fixture's version remained unchanged. Final inventory was 500 distinct products with zero qa- names/categories. The script's evidence object accidentally overwrote its PASSED label with the numeric HTTP status 400; assertions completed successfully before execution proceeded to C6. The output-label bug requires a test-only correction, not an application change.

[C6] Mass assignment (approved contract follow-up) - FAILED (harness assertion; not a confirmed application defect)
What I ran: Started independent unknown-field POST/PUT rejection checks on a new run-owned qa- fixture, with readback checks after each pair. The harness failed before completing C6 and stopped the requested rerun sequence. It emitted only the fixed SAFE_CONTRACT_CHECK_FAILED code, not raw error/request details.
Result: Finally cleanup completed, and an authenticated stable-id traversal verified 500 distinct products, zero qa- names/categories, and no leftover owned data. No 429 occurred. No backend restart, configuration mutation, vulnerability-data download, or service change occurred.
Likely cause / proposed fix: C6 compares a subsequent GET byte-for-byte with the original POST response, including Instant audit timestamps. The mapper returns the in-memory saved entity on POST; Mongo date roundtrip precision and/or object-key ordering can make this comparison fail without a mutation. This explanation is provisional because the safe harness intentionally suppressed raw diagnostics. Proposed correction: capture the initial persisted GET as the immutable baseline, compare subsequent reads structurally including every server-controlled field, and emit only fixed safe failure-stage codes. Also rename the numeric evidence status key to httpStatus so it cannot overwrite PASSED/FAILED. Obtain approval before correcting/rerunning C6, then run E5 and continue the remaining approved steps in order. A2 clean verify and the D2 proposal remain pending; no vulnerability data will be downloaded.

## Conditional approval: item 1, evidence before changing C6

[C6-DIAG] Precision diagnosis - PASSED
What I ran: Inspected the unchanged docs/qa/product-contract-checks.mjs and relevant configuration Git history. Created and ran the independent docs/qa/c6-precision-diagnostic.mjs once, with a 60-second timeout, memory-only ADMIN authentication from the approved environment variable, and only localhost:8080 requests. The original harness and production code/configuration were not changed. Its precise first-loop assertion at line 150 is check(read.status === 200 && JSON.stringify(read.body) === JSON.stringify(product), 'C6_MUTATED_FIXTURE'). Original transient response values from the earlier failed run were not retained; the following values are from this explicitly labelled fresh reproduction, not recovered historical values.
Result: Fresh POST id=6aedb6ebfc138e80c66155e6, createdAt=2026-11-06T11:15:55.566725875Z, updatedAt=2026-11-06T11:15:55.566725875Z. Initial GET returned the same id with createdAt=2026-11-06T11:15:55.566Z and updatedAt=2026-11-06T11:15:55.566Z. GET after the rejected extra-id PUT returned that same id and both identical millisecond timestamps. The original comparison evaluated false; only createdAt and updatedAt differed between POST and GET. Both represented identical times at millisecond precision.
Result: All non-timestamp fields matched structurally between POST/GET, including unchanged id/version. The initial persisted GET and post-rejection GET matched structurally in every field, including both timestamps. Extra-id POST and PUT each returned 400. This reproduction establishes precision loss on persistence, not a server-controlled-field override or object-key-only difference. It is a diagnostic, not a passing full redefined C6 run.
Result: Finally cleanup deleted only this run's temporary fixture and checked all 500 distinct products in stable-id pages: total=500, qa-prefixed names/categories=0. No 429 occurred; no secrets, token/cookie values, or raw request bodies were printed or saved. Only approved IDs/timestamps and safe equality/status metadata were emitted. No service restart, package installation, vulnerability-data download, production edit, or original C6 harness edit occurred.
Result: Historical B3 201 attribution remains unconfirmed. The earlier report records acceptance of id/roles, whereas current probes return 400; the original runtime build/profile/property snapshot and full original payload were not retained. Git shows the global fail-on-unknown-properties setting was absent in commit 147267e and introduced in da0d1f2 (2026-11-05 21:05:22 +0530). This establishes configuration evolution, but cannot date the 201 request relative to that deployed configuration or prove a stale process versus an unapplied override. A different payload is likewise not established. The earlier historical failure remains superseded by the later passing B3 probes, not rewritten as a proven stale-backend incident. Item 2 (test-only strict C6 redefinition) awaits the requested next-item approval.

## Conditional approval: item 2, strict C6 harness redefinition

[C6-SETUP] Strict harness redefinition - PASSED (offline validation only)
What I ran: Updated docs/qa/product-contract-checks.mjs and added docs/qa/product-contract-checks.test.mjs. Ran node --check on both files and node docs/qa/product-contract-checks.test.mjs. Editor diagnostics were clean. No backend/frontend/Mongo requests, authentication, environment-credential reads, installations, or service changes were part of this item; the offline fake transport explicitly refuses real fetch calls.
Result: The harness now rejects implicit/default batching and requires exactly one explicit selector (B2, B3, C6, or inventory). The future C6 command is timeout 120s node docs/qa/product-contract-checks.mjs C6. HTTP status evidence uses httpStatus and cannot overwrite PASSED/FAILED. Safe fixed failure codes identify the failing contract stage without exposing bodies, cookies, tokens, or credentials. Existing B2/B3 assertions were retained.
Result: Strict C6 first sends seven invalid POST cases, including independent and combined id/roles, createdAt, updatedAt, arbitrary unknown fields, and POST version. Each must return sanitized 400 ProblemDetail and leave exactly 500 distinct products and zero qa- records. Only after those checks does a valid run-owned POST create one fixture (temporary total=501, qa count=1). It must get an ObjectId-shaped server-generated id, version=0, valid server timestamps inside the request time window, exact writable values, and no roles property.
Result: The first persisted GET snapshot must match every non-timestamp POST value. Its timestamp values must be the same instants truncated to milliseconds; altered non-zero submillisecond persisted values are rejected. Six invalid PUTs must return sanitized 400 and preserve every field of that GET snapshot exactly, including both timestamp strings, id, version, and nested writable values, with no extra records. A valid PUT must preserve id/createdAt, increment version by exactly one, and generate an updatedAt inside the update window. Reusing the now-stale original version must return sanitized 409 and leave the updated persisted GET snapshot entirely unchanged. The ADMIN-role check and run-owned finally cleanup/final 500-and-zero-qa checks remain in place. No snapshot field is ignored or normalized after taking a GET snapshot.
Result: All 26 offline self-tests passed, 0 failed/skipped. Negative cases prove failure on accepted/secretly inserted invalid POSTs, invalid generated fields/timestamps, initial-GET identity/time mismatches, extra records from rejected PUTs, changes to each server-controlled field or other data after rejection (including timestamp changes within the same millisecond), missing version increments, stale writes returning 200/400 or mutating state, and changed authentication role. Only approved ignored QA test/documentation files changed; production code/configuration, frontend, README, SECURITY.md, and dependencies were untouched. Live C6 remains pending approval; this item does not supersede its previous runtime result or claim a fresh database count.

[C6] Mass assignment (strict-contract live rerun) - PASSED
What I ran: timeout 120s node docs/qa/product-contract-checks.mjs C6 against localhost:8080 only, using the exported ADMIN password and in-memory cookies/CSRF. The C6-only selector prevented B2/B3 from running.
Result: All 13 unknown-field probes (7 POST, 6 PUT) returned sanitized 400 ProblemDetail. Each rejected POST left exactly 500 products and zero qa- records. Rejected PUTs left the initial persisted GET snapshot completely unchanged, including id, version, both timestamps, and all writable/nested values.
Result: One valid qa- fixture received a server-generated ObjectId-shaped id, version 0, and valid generated timestamps within the creation request window. A valid PUT returned 200 and incremented version by one while preserving id/createdAt; reusing the original version returned sanitized 409 without modifying any field of the updated persisted snapshot. The ADMIN role remained intact.
Result: Finally cleanup deleted only the run-owned fixture and verified 500 distinct products with zero qa- names/categories. Exit code 0; no 429 occurred. No production/harness changes, service restarts, installs, vulnerability-data downloads, .env reads, or credential/token/cookie-value output. Only this pre-approved ignored report was appended. This successful live C6 rerun supersedes the previous harness failure; E5 is next and awaits separate approval.

[E5] Create/Edit (strict-contract and API-client follow-up) - PASSED
What I ran: npm run test:e2e -- product-form.e2e.ts from frontend/, with the existing Chromium configuration and safe reporter. Browser and helper/cleanup traffic used only localhost:5173 and its API proxy; ADMIN credentials came only from the approved exported environment variable. No application, test, or configuration files were changed for the rerun.
Result: The single E5 scenario passed in 7,417 ms, exit code 0. Client validation prevented invalid submissions from sending product writes, including blank fields, invalid price/stock, oversized tags, malformed specs, excessive precision, fractional stock, and excessive specs depth. Real backend 400 field errors were displayed against the corresponding inputs.
Result: Valid UI creation returned 201 and raised the count from 500 to 501. Editing returned 200, sent the loaded version, incremented the returned version, and persisted the expected writable values. A full reload retained the edited form values. A concurrent update made the UI version stale; saving returned a real sanitized 409, displayed its message, and did not overwrite the newer product name/version. These successful POST/PUT operations confirm the allowlisted API-client payloads remain compatible with strict backend request DTOs.
Result: The qa-owned finally cleanup removed its fixture and verified totalElements=500. No 429 occurred. Screenshots, videos, traces, and service workers remained disabled; no services were started/stopped/restarted, packages installed, vulnerability data downloaded, or .env files accessed. Only this pre-approved ignored QA report and normal ignored test-result metadata were updated.
Result: Artifact scan found 0 matches for either actual environment password, JWT-looking strings, or Cookie/Set-Cookie headers; all matching-line lists were empty. Only ignored frontend/test-results/.last-run.json remained, with 0 recording files. Git status remained clean and git diff --check passed. A2 full backend clean verify is next and awaits separate approval; E2/E3 smoke tests and D2/test-URI documentation checks remain pending in the requested order.

[A2] Backend verification (full strict-contract follow-up) - PASSED
What I ran: node docs/qa/run-maven.mjs verify, which executed ./mvnw -o -Dspring.test.mockmvc.print=none clean verify from backend/springreactdemo/, without a test-name filter. The runner explicitly supplied MONGODB_TEST_URI=mongodb://localhost:27017/springreactdemo-test and suppressed raw Maven output. This was the full clean/verify lifecycle, not the earlier focused security-test run.
Result: BUILD SUCCESS, exit code 0. Maven summary and all seven fresh Surefire XML suite summaries agree: 37 tests, 0 failures, 0 errors, 0 skipped. Breakdown: application 2, dev docs 1, request validation 3, product service 8, auth/security integration 19, login limiter 3, security configuration 1. The packaged application JAR was generated (46,104,133 bytes). JaCoCo is not configured, so no coverage percentage is available.
Result: The test profile still requires MONGODB_TEST_URI with no fallback to MONGODB_URI; the dev docs test retains its explicit separate docs-test URI, disabled product seeding/index creation, and mocked users. No test or production code/configuration was changed, no tests were weakened, and no user-managed app/container was restarted. No vulnerability data or Maven dependencies were downloaded; Maven completed in offline mode. This item did not perform a new live development product-count query.
Result: Scans of the seven generated Surefire XML reports found 0 exact matches for either exported dev password, 0 JWT-looking strings, and 0 Cookie/Set-Cookie header matches; all matching-line lists were empty and no matching content was printed. Generated backend outputs and this pre-approved QA report are Git-ignored. Git status remained clean and git diff --check passed. E2 auth UI smoke is next and awaits separate approval, followed by E3, the D2 proposal, and the test-URI documentation check in the requested order.

[A2-COVERAGE-SETUP] JaCoCo configuration - PASSED (configuration validation only)
What I ran: Implemented the approved JaCoCo/README configuration change. Consulted official JaCoCo release and goal documentation, then ran ./mvnw -B -ntp org.jacoco:jacoco-maven-plugin:0.8.16:help -Ddetail=false validate from backend/springreactdemo/ with approved Maven Central downloads and sanitized output. No test, clean, package, or verify goal was run for this setup item.
Result: Pinned stable JaCoCo 0.8.16; official release notes document Java 25 support from 0.8.14 onward. The POM binds prepare-agent to initialize with file output, and report to verify with HTML/XML formats. No coverage threshold, report exclusions, TCP listener, application dependency, Surefire argument override, or application/test-code changes were introduced. Existing test assertions remain unchanged.
Result: README now documents the dedicated MONGODB_TEST_URI prerequisite (no fallback to MONGODB_URI, test profile for automated tests only), the full clean verify command, target/site/jacoco/index.html, target/site/jacoco/jacoco.xml, target/jacoco.exec, and coverage limitations. Reports stay in the existing Git-ignored target directory. This does not complete the separately pending .env.example variable-documentation check.
Result: Maven plugin help/model validation returned BUILD SUCCESS, exit code 0; both prepare-agent and report goals were confirmed and testsExecuted=false. Editor diagnostics and git diff --check passed. Tracked diff is exactly two files: backend/springreactdemo/pom.xml (+31 lines) and README.md (+30 lines), plus this ignored pre-approved QA report. Coverage totals are not available until a new A2 run; the previous 37-test success predates JaCoCo.
Result: No backend restart is required: the agent is configured for Maven test JVMs, not attached to the user-managed running backend. No app/container was started/stopped/restarted, no Mongo data was queried/changed, no .env file was read, and no vulnerability data was downloaded. Only official documentation requests and approved build-plugin/dependency resolution were used. A2 clean verify with coverage awaits separate approval; E2/E3 and D2 remain pending.

[A2] Backend verification with JaCoCo - PASSED
What I ran: node docs/qa/run-maven.mjs verify, executing ./mvnw -o -Dspring.test.mockmvc.print=none clean verify from backend/springreactdemo/ with JaCoCo 0.8.16 enabled and a dedicated MONGODB_TEST_URI supplied only to the test build. No test-name filter or assertion changes were used. Raw Maven output was suppressed; aggregate counts were independently verified from the generated Surefire XML and JaCoCo XML reports.
Result: BUILD SUCCESS, exit code 0. Seven suites ran 37 tests with 0 failures, 0 errors, and 0 skipped. JaCoCo coverage: LINE 461/598 = 77.09%; BRANCH 138/218 = 63.30%; INSTRUCTION 2220/2965 = 74.87%; METHOD 149/168 = 88.69%; CLASS 31/32 = 96.88%. These are the first measured backend coverage totals, not a coverage gate; no threshold or coverage exclusions are configured.
Result: Generated target/site/jacoco/index.html (8,096 bytes), target/site/jacoco/jacoco.xml (107,324 bytes), nonempty target/jacoco.exec (581,151 bytes), and the packaged application JAR (46,104,320 bytes). The XML root-level counters were used to avoid double-counting package/class counters. Security package coverage was 87.94% lines / 66.28% branches; product package coverage was 64.86% / 55.68%, including its unexcluded seeder. Coverage describes execution only and does not prove assertion quality or live Mongo query correctness.
Result: Scanned 116 generated Surefire/JaCoCo files, including execution data: 0 matches for either actual exported dev password and 0 JWT-looking strings. The broad cookie-header heuristic flagged 2 locations: rendered CookieBearerTokenResolver.java.html line 23 and CookieCsrfHeaderFilter.java.html line 56. Both were independently classified against their original Java sources as enhanced-for loop variable syntax, not HTTP headers/cookie values; 0 actual cookie-value leaks and 0 unclassified matches remained. No matching source lines, credentials, tokens, or cookie values were printed or copied into this report.
Result: Maven completed offline with cached dependencies and no vulnerability-data downloads. No backend/container restart was needed or performed; no .env files, live dev-data writes, or live development product-count query were involved. The existing test-URI isolation remains unchanged. Reports/execution data stay Git-ignored; only the previously approved README.md and backend POM changes remain tracked in the worktree, plus this pre-approved ignored QA report update. Git diff --check passed. E2 auth UI smoke is next and awaits separate approval, followed by E3; D2 and the .env.example/test-URI documentation check remain pending.

[E2] Auth UI (post-client-change smoke rerun) - PASSED
What I ran: npm run test:e2e -- auth.e2e.ts from frontend/, using Chromium and the existing credential-safe reporter. All browser HTTP/WebSocket traffic was restricted to localhost:5173 and its API proxy. Credentials came only from the two approved password environment variables, with the documented lowercase seeder usernames admin/user; no .env files were accessed.
Result: All 3 scenarios passed, exit code 0: anonymous/invalid login (1,910 ms), USER restore/logout (3,370 ms), ADMIN restore/mid-session 401 (2,827 ms). Anonymous protected routes redirected to login; the deliberately invalid login returned 401 and displayed an error. Both real USER and ADMIN logins returned 200 with the expected /auth/me identity/role, and reload restored each session. Authenticated product-count checks returned 500 for both roles.
Result: USER logout returned 204, removed the isolated browser's access cookie, and left /auth/me returning 401; protected navigation redirected to login. Clearing only the isolated ADMIN test context's access cookie caused a real product-list 401 and automatic login redirect. No product mutations or 429 occurred, and no services were restarted or packages installed.
Result: Artifact scan found 0 matches for either actual exported password, JWT-looking strings, or Cookie/Set-Cookie headers, with all location lists empty. Only the ignored frontend/test-results/.last-run.json remained; screenshot/video/HAR/trace files=0. No application/test/configuration code changed for this item; only normal ignored result metadata and this pre-approved QA report were updated. The existing approved README/POM JaCoCo changes were preserved, and git diff --check passed. E3 role-aware UI smoke is next and awaits separate approval; D2 and the test-URI documentation check remain pending.

[E3] Role-based UI (post-client-change smoke rerun) - PASSED
What I ran: npm run test:e2e -- roles.e2e.ts from frontend/, using Chromium and the existing safe reporter. All browser HTTP/WebSocket traffic used only localhost:5173 and its API proxy; the USER password came only from the approved exported variable and the username was the documented seeder default user. No .env files were accessed.
Result: The single E3 scenario passed in 3,801 ms, exit code 0. USER login returned 200 and /auth/me confirmed USER without ADMIN. The populated catalogue contained 10 data rows, no create/edit/delete buttons or links (including hidden controls), and no Actions column.
Result: Direct navigation to /products/new and the edit route for a real existing product redirected back to /products with the same read-only UI. Observed product-write requests=0; authenticated product totals were 500 before and after. No 429 occurred, and no services, dependencies, or application/test/configuration code were changed.
Result: Artifact scan found 0 matches for either actual exported password, JWT-looking strings, or Cookie/Set-Cookie headers; all location lists were empty. Only ignored frontend/test-results/.last-run.json remained; recording files=0. The existing approved README/POM JaCoCo changes were preserved and git diff --check passed. Only normal ignored result metadata and this pre-approved QA report were updated. The D2 outdated-dependency summary/OSV-Scanner proposal is next and awaits approval; no scanner installation, vulnerability-data download, or vulnerability lookup is authorized by this E3 run. The .env.example/test-URI documentation check also remains pending.

[D2] Backend vulnerability scan - BLOCKED (proposal completed; execution approval pending)
What I ran: Read the retained D2 summary, current backend POM, project QA/security rules, platform (Linux x86_64), and official OSV-Scanner/CycloneDX documentation and release metadata. A read-only executable lookup found no osv-scanner on PATH. No dependency-update report was rerun, scanner installed/executed, vulnerability API queried, vulnerability database downloaded, SBOM generated, or service changed.
Result: The retained outdated-dependency result was Spring Boot-managed dependencies 4.1.2 -> 4.2.0-RC2. That candidate is a release candidate, not a stable-upgrade recommendation or vulnerability finding. No dependencies were upgraded. The complete per-artifact output was not retained, so additional update candidates cannot be reconstructed reliably; the historical summary also predates the newly added JaCoCo plugin.
Result: Proposed installation-only step: pinned OSV-Scanner v2.7.0 official Linux amd64 binary (~55.1 MB), downloaded into a fresh /tmp/spring-react-osv.* directory with the published SHA256SUMS file; verify its checksum before making it executable and invoking --version. No sudo, system package installation, Go toolchain, Docker image, PATH edits, existing-file overwrite, or app restart is needed. Official assets: https://github.com/google/osv-scanner/releases/expanded_assets/v2.7.0 ; installation guide: https://google.github.io/osv-scanner/installation/ . Installation requires separate approval for GitHub release-asset/CDN downloads; it does not authorize scanning.
Result: Proposed later scan: generate a Maven-resolved CycloneDX JSON SBOM with one-off cyclonedx-maven-plugin 2.9.3 and includeTestScope=true, without adding it to the POM. Its release history includes Java 25 support from 2.9.2. Check that direct/transitive compile/runtime/provided/system/test dependencies and their exact selected versions/PURLs are present, then scan only that explicit SBOM with OSV --no-resolve. This avoids direct POM scanning's documented omission of test dependencies and its default external deps.dev resolution. The SBOM describes project dependencies, not necessarily the separate build-plugin dependency realms; any such coverage limitation must be reported rather than claiming a universal clean bill of health.
Result: Separate later approval is required for Maven Central SBOM-plugin/dependency resolution and OSV advisory queries. Online OSV scanning sends package coordinates/versions to api.osv.dev and retrieves advisory responses; it is not zero vulnerability-data transfer, even without a bulk database download. No offline databases, --download-offline-databases, NVD feeds, project-directory recursion, source/.env upload, production mutation, or automatic fixes are proposed. The scanner's local JSON output would stay under ignored backend target/. Offline mode is not a workaround here because it requires previously available vulnerability data. Reference: https://google.github.io/osv-scanner/supported-languages-and-lockfiles/ ; https://google.github.io/osv-scanner/usage/scan-source ; https://google.github.io/osv-scanner/usage/offline-mode/ ; https://cyclonedx.github.io/cyclonedx-maven-plugin/makeAggregateBom-mojo.html ; https://github.com/CycloneDX/cyclonedx-maven-plugin/releases .
Likely cause / proposed next step: The actual vulnerability verification remains unrun because downloads/API access require explicit approval. Approve the installation-only stage first; stop after checksum verification and --version, then ask separately before SBOM generation or advisory queries. The only change for this proposal is this pre-approved ignored report; existing README/POM JaCoCo changes are preserved. The .env.example/test-URI documentation check remains pending.

### Proposed D2 commands (NOT EXECUTED)

Installation only, after approval (fresh temporary destination, checksum before execution):

```bash
qa_osv_dir=$(mktemp -d /tmp/spring-react-osv.XXXXXX) &&
qa_osv_release=https://github.com/google/osv-scanner/releases/download/v2.7.0 &&
curl --fail --location "$qa_osv_release/osv-scanner_linux_amd64" --output "$qa_osv_dir/osv-scanner_linux_amd64" &&
curl --fail --location "$qa_osv_release/osv-scanner_SHA256SUMS" --output "$qa_osv_dir/osv-scanner_SHA256SUMS" &&
(cd "$qa_osv_dir" && sha256sum --check --ignore-missing osv-scanner_SHA256SUMS) &&
chmod u+x "$qa_osv_dir/osv-scanner_linux_amd64" &&
"$qa_osv_dir/osv-scanner_linux_amd64" --version
```

SBOM generation only, after separate approval, from the repository root (plugin/dependency metadata downloads possible; no test or app launch):

```bash
./backend/springreactdemo/mvnw -f backend/springreactdemo/pom.xml \
  org.cyclonedx:cyclonedx-maven-plugin:2.9.3:makeAggregateBom \
  -DincludeTestScope=true -DoutputFormat=json -DschemaVersion=1.6 \
  -Dcyclonedx.skipAttach=true
```

Scan only after inspecting the SBOM and obtaining advisory-query approval. Use the verified scanner's actual temporary path, not an unrelated PATH executable. Planned invocation (the installation-stage variable must still refer to that verified directory):

```bash
"$qa_osv_dir/osv-scanner_linux_amd64" scan source --no-resolve \
  --lockfile=backend/springreactdemo/target/bom.json --format=json
```

The scan's stdout can be captured by a credential-safe runner under ignored target/ after approval. No --offline/automatic database-download flags, autofix, or scan-serving HTTP listener will be enabled. The scanner's own help must confirm the pinned binary's flags before any networked scan. Installation approval alone does not authorize the SBOM or scan commands above.

[D2-INSTALL] OSV-Scanner installation - PASSED
What I ran: Downloaded the pinned official Linux amd64 OSV-Scanner v2.7.0 binary and its published SHA256SUMS file from GitHub into the fresh temporary directory /tmp/spring-react-osv.p7B0Bp. Ran sha256sum --check --ignore-missing, then made the verified binary executable and invoked --version only. Both downloads used bounded timeouts; the sequence exited 0.
Result: Checksum verification returned osv-scanner_linux_amd64: OK. Version output confirmed OSV-Scanner 2.7.0, OSV-SCALIBR 0.5.3, commit bfe2f84abd2f09fe0b83ba7f6dad40d296762f40, built 2026-10-12T00:39:39Z. The verified executable remains at /tmp/spring-react-osv.p7B0Bp/osv-scanner_linux_amd64 for a separately approved next stage.
Result: No SBOM was generated, advisory API queried, vulnerability scan/database download performed, or application/container restarted. No .env files, credentials, or database records were accessed. No system install, PATH change, production code change, or Git mutation was performed; the existing README/POM JaCoCo edits were preserved. Only temporary installation files and this pre-approved ignored QA report were added.
Result: This passes installation only; D2 vulnerability verification remains BLOCKED/unrun pending separate approval. Proposed next stage is Maven-resolved CycloneDX SBOM generation with test dependencies, using the one-off plugin goal already documented above (possible Maven Central plugin/dependency downloads; ignored backend target/bom.json output; no tests, app restart, POM edits, or vulnerability API queries). Stop and obtain approval before that stage.

[D2-SBOM] Backend dependency inventory - PASSED
What I ran: Executed the one-off org.cyclonedx:cyclonedx-maven-plugin:2.9.3:makeAggregateBom goal through the backend Maven wrapper, with includeTestScope=true, outputFormat=json, schemaVersion=1.6, and cyclonedx.skipAttach=true. Maven ran with batch/no-transfer-progress options and a 240-second timeout; raw output was captured in memory and suppressed. Inspected the generated JSON locally without invoking OSV-Scanner or vulnerability services.
Result: BUILD SUCCESS, exit code 0, completed in 9,747 ms; no tests executed. Fresh ignored backend/springreactdemo/target/bom.json is 341,259 bytes, CycloneDX 1.6, with 133 components and 133 exact-version Maven PURLs, 134 dependency graph nodes and 305 edges. All 10 declared direct dependencies are represented; component references are unique and graph references resolve without omissions.
Result: Test dependencies are present, including both Boot test starters 4.1.2 and transitive JUnit Jupiter 6.0.3, Mockito 5.23.0, and spring-security-test 7.1.2. Runtime entries include Spring WebMVC 7.0.10 and Mongo sync driver 5.8.1. CycloneDX marks all included components required, so this field is not a Maven scope breakdown. This inventory covers the resolved application/test dependency graph, not the separate Maven build-plugin dependency realms.
Result: Local inspection found 0 exact matches for either approved exported dev password, 0 JWT-looking strings, 0 credential-bearing HTTP/Mongo URLs, and 0 unresolved property placeholders; no matching contents or environment values were printed. No .env files were accessed. No advisory API requests, vulnerability scans/databases, application/database changes, backend restarts, POM edits, or Git mutations occurred. Only ignored build output, normal Maven cache resolution, and this pre-approved ignored QA report were written; existing README/POM JaCoCo edits were preserved. Git diff --check passed.
Result: D2 vulnerability verification remains BLOCKED/unrun. Proposed next step requires separate approval: verify the installed OSV flags using local help, then query api.osv.dev using only this explicit SBOM with --no-resolve, saving scanner output under ignored target/. This sends package coordinates/versions and retrieves advisory responses; it does not upload application source/.env files or download bulk vulnerability databases. Do not execute before approval.

[D2] Backend dependency vulnerability scan - PASSED
What I ran: Verified the installed OSV-Scanner 2.7.0 source-scan flags with local --help, then ran /tmp/spring-react-osv.p7B0Bp/osv-scanner_linux_amd64 scan source --no-resolve --lockfile=<absolute backend target/bom.json path> --format=json --all-packages --verbosity=error --output-file=<absolute backend target/qa-osv-scan-1793975682692.json path>. The runner imposed a 240-second timeout and suppressed raw scanner output; online OSV advisory queries were explicitly approved. Inspected the resulting JSON locally.
Result: Scan exited 0 in 984 ms, with no detected network/permission error, rate limiting, or report errors. The 36,929-byte report contains one SBOM source and 133 Maven packages. Exact PURL comparison confirms all 133 SBOM components were scanned, with 0 missing or unexpected packages and no incomplete package identities.
Result: Found 0 affected packages and 0 advisory entries (0 high/critical findings); no ignored-vulnerability entries were reported. This is a point-in-time OSV lookup for the resolved application/test dependencies, not proof of universal safety or coverage of Maven build-plugin dependency realms. The earlier retained outdated-dependency summary remains unchanged; no update report was rerun or dependency upgraded.
Result: Output is Git-ignored at backend/springreactdemo/target/qa-osv-scan-1793975682692.json. Local checks found 0 exact matches for either approved exported dev password and 0 JWT-looking strings; no matching lines or secret values were printed. No .env files were accessed, no bulk vulnerability database downloaded, and no source upload, code changes, fixes, service restarts, or application-data mutations occurred. The existing README/POM JaCoCo changes remain preserved; git diff --check passed.
Result: D2 is no longer blocked for this approved SBOM/OSV scope. Next pending follow-up is the separately requested read-only check of the MONGODB_TEST_URI definition, absence of fallback to MONGODB_URI, and its .env.example/README documentation. Ask approval before that check; it does not authorize reading the real .env file or modifying documentation.

[TEST-URI-DOCS] Test MongoDB isolation and documentation - PASSED
What I ran: Read the project/QA/security instructions, Spring resource configuration, all seven backend test-class setups, both seeder guards, Maven configuration, the QA Maven runner, README, and the explicitly approved .env.example template. Used targeted source searches and Git status/diff checks only; no tests, database queries, environment-value inspection, package downloads, or services were run.
Result: application-test.yml line 6 defines spring.mongodb.uri as ${MONGODB_TEST_URI}, with no default and no fallback to MONGODB_URI; automatic Mongo index creation is false. application-dev.yml line 6 separately uses ${MONGODB_URI}. No deprecated spring.data.mongodb.uri middleman or configuration import was found in the inspected application resources. Exporting MONGODB_URI alone does not supply the test-profile placeholder.
Result: .env.example line 6 defines MONGODB_TEST_URI with placeholder credential-variable references and the database name ${MONGODB_DATABASE}-test, distinct from its development URI. README lines 28-31 require exporting the dedicated test URI, prohibit the development database, explain the lack of fallback, and restrict the test profile to automated tests; SECURITY.md also documents those restrictions. No real .env file or exported URI value was accessed or printed. Dedicated-variable separation is not a database-level access restriction: callers must still choose the dedicated database and avoid explicit higher-priority overrides to development.
Result: The application and auth Spring context tests activate test; context creation can instantiate real Mongo clients/monitoring connections to the dedicated test URI, but inspected test paths do not write/delete real Mongo data. Product service tests mock the repository/MongoTemplate; auth tests mock ProductService/UserRepository. The dev-profile docs integration test overrides MONGODB_URI with localhost/springreactdemo-dev-docs-test, disables index creation, sets product count to zero (returning before repository access), and mocks UserRepository. Its user-seeder saves therefore affect only the mock. The QA Maven runner supplies localhost/springreactdemo-test explicitly; no dev-URI fallback is used.
Result: No production/test/documentation fix was needed or applied. Only this pre-approved ignored QA report was updated; existing README/POM JaCoCo edits were preserved and git diff --check passed. This was static verification, not a fresh runtime connection or 500-product count check. Next checklist item is F1 accessibility verification using existing tools; ask approval first and separately request any missing tool/browser installation.

[PRE-MERGE] Showcase branch health and handoff - PASSED
What I ran: Read-only Git branch/status/diff/history checks, tracked-artifact/ignore checks, project-filtered docker ps, GET http://localhost:8080/actuator/health and GET http://localhost:5173/, and inspection of existing QA/Surefire/JaCoCo evidence. Initial sandbox-denied runtime checks were repeated with approved elevated local access; they were not service outages. No build/tests, dependency audit, remote fetch, authentication, or database mutation was performed.
Result: Current branch is showcase-app at badb15d, matching the locally cached origin/showcase-app ref. Only README.md (+30 lines) and backend/springreactdemo/pom.xml (+31 lines) are modified, comprising the approved JaCoCo/test-isolation documentation work; nothing is staged. git diff --check passed. Locally cached main/origin/main point to 4b7665f; showcase-app is seven commits ahead of main with no main-only commits. Remote freshness is unverified until the user's manual fetch.
Result: Project MongoDB container spring-react-demo-mongodb-1 reports Up 50 minutes (healthy). Backend health returned HTTP 200 and UP, with keys groups/status and no component/details fields. Frontend localhost:5173 returned HTTP 200 HTML with the application root. No application/container was started or stopped, and no .env file was opened.
Result: Existing backend report evidence confirms seven suites, 37 tests, zero failures/errors/skips, and 77.09% JaCoCo line coverage; this is not a fresh test run. Latest recorded OSV scan found zero advisory matches across 133 backend dependencies. The recorded frontend audit still has nine moderate advisories (zero high/critical), with fixes not applied. A-to-E completion therefore must not be described as zero security findings; F-to-H remain outside the completed scope.
Result: Tracked environment-file paths are examples only; local credentials, logs, QA report, generated SBOM/scanner output, and browser artifacts remain ignored. Only this pre-approved ignored report was appended. No stage/commit/push/merge/switch/fetch or Git configuration mutation was executed. Provide explicit-file staging, review, commit, fetch/fast-forward synchronization, showcase push, main merge/push commands for the user to run manually; stop on errors/conflicts and never force-push.

[F1] Accessibility scans and keyboard navigation - BLOCKED
What I ran: Read AGENTS.md, project/QA/security instructions, the frontend manifest and existing Playwright configuration/fixtures/reporter, and Git status. Checked local module resolution for @playwright/test, @axe-core/playwright, and axe-core; checked only presence of the two approved password environment variables. Attempted a credential-free headless Chromium launch with a 10-second timeout and suppressed raw error output; no page or network request was opened.
Result: showcase-app has a clean tracked worktree. Playwright is installed, but @axe-core/playwright and axe-core cannot be resolved. Both approved credential variables are available; their values were not printed. Existing Playwright configuration disables screenshots, videos and traces and uses localhost:5173.
Result: The headless Chromium launch also reports a missing executable, not a detected sandbox denial. No browser download or package installation was attempted. Login/list/form/dashboard axe scans and keyboard tab-order/dialog-focus/Escape tests have not run, so no accessibility pass or application defect is asserted.
Result: No .env files, application data, or services were accessed/changed; no production/test/configuration code or Git state was modified. Only this pre-approved ignored QA report was appended. Prior successful E2-E9 runs do not establish browser availability in the current execution environment.
Likely cause / proposed fix: F1 prerequisites are missing from the current environment. Request separate approval for npm install --save-dev --no-audit --no-fund @axe-core/playwright in frontend/ (npm registry access, dev-dependency manifest/lockfile changes) and the existing local Playwright CLI install chromium --only-shell (browser-CDN downloads into the Playwright cache; no extra browser engines or system dependency installation). Then retry F1 against localhost only, keeping recordings disabled, making no product writes, and reporting any missing-service prerequisite before starting a service. No fixes or installations are authorized merely by this blocked result.

[F1] Accessibility scans and keyboard navigation (approved tooling setup and retry) - FAILED
What I ran: Installed the approved dev-only @axe-core/playwright 4.14.0 (bringing axe-core 4.14.0) with npm install --save-dev --no-audit --no-fund; npm added two packages. The existing Playwright install chromium --only-shell command exited 0. Confirmed localhost backend health UP/HTTP 200 and frontend login HTTP 200, created the approved ignored credential-safe docs/qa/f1-accessibility.mjs runner, checked its syntax, then ran timeout 180s node docs/qa/f1-accessibility.mjs with Chromium. Only localhost:5173 HTTP/WebSocket traffic was permitted, product writes were blocked, and all recordings were disabled. A preliminary package-version lookup failed because the package does not export its package.json subpath; a corrected direct local JSON read succeeded before the actual F1 attempt.
Result: Axe completed login, dashboard, and products scans. Rule-screen violation counts: login 3 (12 affected-node occurrences), dashboard 3 (15), products 2 (18). There are five distinct rule IDs: color-contrast (serious, 31 affected-node occurrences across three screens), landmark-one-main (moderate, login), region (moderate, login), heading-order (moderate, dashboard), and label-content-name-mismatch (serious, brand link on dashboard/products). These are occurrences, not 45 unique elements. Axe also reported incomplete rules needing review: login 1, dashboard 2, products 2; incomplete checks are not counted as passed.
Result: Sixteen recorded keyboard checks passed: login autofocus/Tab/Enter submission, header tab sequence, account-menu Escape/focus restoration, keyboard navigation to products, search/filter tab sequence, category Escape/focus restoration, and sort-control reachability. The runner then stopped with sanitized QA_RUNNER_OR_ASSERTION_FAILED during entry into the delete-dialog checks. No dialog focus/trap/Escape result or form scan/navigation result was completed; these remain unverified. The precise failing operation was not retained, so neither a dialog application defect nor a harness-only cause is established. Do not treat this as a complete F1 execution or rerun automatically without approval.
Result: Initial and final authenticated product totals were both 500; two integrity checks passed, for 18 recorded passes total and no false recorded passes for unexecuted checks. Product-write requests=0, blocked write attempts=0, rate-limit responses=0. Four external requests were intercepted/blocked before being sent; no non-local browser traffic was allowed. No qa- records were needed or created, and no services, application code, user data, .env files, or Git state were changed. Credentials remained in memory; raw errors, DOM HTML, request bodies and cookie values were not emitted.
Result: npm run lint passed (exit 0); node --check and git diff --check passed. The artifact check inspected four tooling/runner/existing-result files and found 0 exact dev-password matches, 0 JWT-looking strings, 0 Cookie/Set-Cookie header matches, and 0 recording files. Tracked changes are only frontend/package.json (+1) and frontend/package-lock.json (+27); ignored additions/updates are the F1 runner and this pre-approved QA report. No audit, app build, or production fix was performed; no backend restart is needed for this dev-tooling change.
Likely cause / proposed fixes (NOT APPLIED): Contrast failures point to frontend/src/styles.css (navigation line 29, eyebrow line 36, footer lines 38-39, CSRF note line 65, inactive chips line 79, metric labels line 93, chart units line 100, dashboard footnote line 103) and table-header styles; adjust the relevant foreground/background tokens after approval. LoginPage.tsx line 36 needs a main landmark covering the login content. DashboardPage.tsx lines 44/64/88 need a coherent semantic heading structure (metric numbers need not be headings; chart titles can be h2 with unchanged visual styles). AppLayout.tsx line 30 needs a brand accessible name matching its visible label, with decorative mark/punctuation hidden where appropriate. First request permission for test-only sanitized step diagnostics and robust locator-based focus checks in the runner, without weakening assertions, then rerun F1 to complete the missing dialog/form evidence. Any application fixes and documentation beyond this report require separate approval; do not proceed to F2 yet.

[F1] Accessibility scans and keyboard navigation (approved diagnostic/focus-assertion rerun) - FAILED
What I ran: Updated only the ignored docs/qa/f1-accessibility.mjs test runner with static step identifiers, sanitized error classification/active-element diagnostics, and retrying expect(locator).toBeFocused assertions that observe but never move focus. Replaced both textContent-based dialog focus waits, retained all five intended scans and all original checks, added a reopen focus assertion, and moved the complete form phase ahead of the dialog phase so a dialog failure would not suppress a required screen scan. Ran node --check, editor diagnostics, git diff --check, and one timeout 180s node docs/qa/f1-accessibility.mjs execution using the already installed Chromium/axe tooling. No dependency installation, production edit, or service restart was performed.
Result: All four required screen scans completed: login 3 rule violations / 12 affected-node occurrences; dashboard 3 / 15; products 2 / 18; form 2 / 6. Total: 10 rule-screen violations and 51 affected-node occurrences, not unique element counts. Five distinct rule IDs remain: serious color-contrast (36 node occurrences) and label-content-name-mismatch (brand link on three authenticated screens), plus moderate landmark-one-main/region on login and heading-order on dashboard. Form findings include contrast on inactive navigation, Back to products, eyebrow/footer text/chip, and the shared brand-name mismatch. Incomplete/manual-review rule counts are login 1, dashboard 2, products 2, form 2; they are not passes.
Result: Twenty-eight keyboard checks and two data-safety checks passed (30 total). The new locator-based assertion failed at delete-dialog-initial-focus after seven seconds: activeTag=DIV, activeIsBody=false, focusInDialog=true, dialogCount=1. Focus did not reach the intended Keep product button. This confirms the observable initial-focus mismatch is not merely the old textContent wait; the original failed operation itself was not logged. The dialog trap, Escape restoration, keyboard cancellation/reopen, and optional dialog axe scan remain unexecuted after this failure. Form field tab order and keyboard cancellation now pass. The safe-Cancel assertion was not removed, relaxed, or satisfied by programmatically focusing it in the test.
Result: Read-only inspection of the installed MUI implementation shows Dialog.js lines 311-312 marks its paper as data-mui-focusable with tabIndex=-1; FocusTrap.js lines 130-141 prefers a marked focus target, and utils/focusable.js lines 8/19 define that marker. This is consistent with the focused DIV despite ProductsPage.tsx line 173 using autoFocus on Keep product. Container focus can be a valid dialog accessibility pattern; the established failure here is the explicit safe-Cancel focus expectation, not proof that container focus alone violates WCAG. The exact React/effect timing was not traced.
Result: Initial/final authenticated product totals were both 500; product-write requests=0, blocked writes=0, rate-limit responses=0. Five external requests were blocked before transmission; browser traffic was restricted to localhost:5173. No qa- records, raw errors, credential values, request bodies, DOM HTML, cookies, recordings, .env reads, Git mutations, or application/service changes were involved. Four runner/tooling/existing-result files scanned: 0 exact dev-password matches, 0 JWT-looking strings, 0 cookie-header matches, and 0 recording files. Syntax/editor/diff checks passed; tracked changes remain exactly the earlier frontend manifest/lockfile additions, with this ignored runner/report updated.
Likely cause / proposed next fix (NOT APPLIED): The previously identified contrast and semantic markup issues remain unchanged. After separate approval, darken affected CSS/theme text tokens without removing checks; add a login main landmark; correct dashboard heading semantics; mark decorative brand content appropriately so the accessible name includes its visible label; and make initial Keep product focus deterministic after the dialog transition using a button ref/transition callback while retaining MUI focus trapping and restoration. Add/retain regression checks, document the accessibility behavior/tooling in a short README section if approved, then rerun F1. Request explicit approval for these application/documentation changes and the rerun; do not advance to F2 yet.

[F1] Accessibility remediation and full post-fix verification - FAILED
What I ran: Implemented the approved contrast/semantic/dialog-focus changes and README accessibility section. Retained the entire existing F1 runner, including all five scans and original focus/assertion checks, as version-controlled frontend/e2e/accessibility.mjs with npm run test:a11y; the old ignored docs entry point now forwards to it. Ran direct npm run lint, npm run test, npm run build, syntax/editor/diff checks, and one timeout 180s npm run test:a11y execution against localhost only. Separately used a network-blocked, credential-free static brand fixture to diagnose the remaining label mismatch; this was not a second full F1 execution.
Result: Completed all five scans: login 0 violations, dashboard 1, products 1, form 1, delete dialog 0. All earlier color-contrast, login landmark/region, and dashboard heading-order violations are cleared in these scans. The sole remaining rule is serious label-content-name-mismatch on the shared brand link on three authenticated screens. Axe incomplete/manual-review counts remain login 1, dashboard 2, products 2, form 2, dialog 2; they are not passing assertions or proof of full WCAG conformance.
Result: All 38 keyboard/data-safety assertions passed, with no runner interruption or failed keyboard check. This now includes Keep product initial focus on first open/reopen, forward/backward dialog focus wrapping, Escape focus restoration, keyboard cancellation, form field order, and form cancellation. Initial/final product totals were 500; product-write requests=0, blocked writes=0, rate-limit responses=0. Six external requests were blocked before transmission, recordings were disabled, and no qa- products were created. No backend or service restart was performed.
Result: Root cause of the remaining brand failure: aria-hidden removes decorative text from assistive-technology exposure but axe's label-content-name check still compares the visual text. The visible spans concatenate to FFieldnote., whereas the current explicit label is Fieldnote home. In the isolated fixture, the current label produced one violation, F Fieldnote. home also produced one, and FFieldnote. home produced zero. No application label or test locator was changed after this failed full run; the proposed narrow follow-up must retain the exact-name assertion rather than exclude the brand/rule.
Result: Direct lint passed; direct unit tests passed 12/12 across two files; TypeScript and production build passed, with the existing approximately 1,005 kB JavaScript / >500 kB chunk warning still present. Earlier captured subprocess invocations returned empty output, so they were not used as the final evidence; direct commands and the generated unit JSON independently confirm the result. The JSON reporter wrote frontend/.vitest/json/output.json rather than emitting parseable JSON on stdout; added **/.vitest/ to .gitignore so this generated result cannot be accidentally committed. Source maps=0. Scanned 18 changed-source/tooling/build/result files: 0 exact matches for either approved dev password, 0 JWT-looking strings, 0 cookie-header matches, and 0 recording files. No real .env files were opened or matching contents printed.
Changes / proposed next step: Contrast updates are limited to relevant CSS, dashboard axis ticks and App.tsx table-header theme; LoginPage adds main; AppLayout/LoginPage mark decorative brand spans; DashboardPage uses h2 chart titles and non-heading metric values; ProductsPage focuses the Keep product ref in the transition onEntered callback without disabling MUI trapping/restoration. README documents npm run test:a11y, credentials/prerequisites, no-write/recording controls, and manual-review limits. Preserved the prior package/lockfile additions; changed ten existing tracked files and added the tracked F1 runner (untracked until the user's manual staging). Request approval for the remaining exact brand accessible-name correction (including its visible F prefix/punctuation), corresponding exact locator update, report update and another F1 run. Do not proceed to F2 yet; do not mark F1 passed while the three label violations remain.

[F1] Automated accessibility and keyboard verification (approved brand correction) - PASSED
What I ran: Changed only the approved brand aria-label in frontend/src/components/AppLayout.tsx from Fieldnote home to FFieldnote. home, and updated the runner's exact-name locator to the same value. Retained every scan/focus assertion and all axe rules without exclusions. Ran node --check, editor diagnostics, git diff --check, timeout 180s npm run test:a11y, and direct npm run lint, npm run test, npm run build. No installations, dependency updates, service starts/restarts, or Git mutations were performed.
Result: The full F1 command exited 0. Axe reported zero violations on login, dashboard, products, form and delete dialog (five completed scans). All 38 keyboard/data-safety checks passed, with no runner failure or skipped phase. This includes initial safe-Cancel focus on both dialog opens, forward/backward wrapping, Escape restoration to the original trigger, cancellation/restoration, login/header/filter/form tab order and keyboard navigation. The brand correction resolved the three previously remaining serious label-content-name mismatches.
Result: Initial/final authenticated product totals remained 500; product-write requests=0, blocked write attempts=0, rate-limit responses=0. Six external requests were blocked before transmission; browser HTTP/WebSocket traffic was restricted to localhost:5173. No qa- records were created, and no cookies, passwords, raw Playwright errors, request bodies, or HTML were emitted or persisted. No browser recordings or storage-state snapshots were enabled; no real .env files were opened.
Result: Fresh direct lint and TypeScript/production build passed; unit tests passed 12/12 across two files. The existing >500 kB chunk warning remains: JavaScript approximately 1,004.95 kB, gzip 304.23 kB. Production source-map files=0. Scan of 18 changed-source/tooling/build/result files found 0 exact matches for either approved dev password, 0 JWT-looking strings, 0 cookie-header matches, and 0 recordings. Syntax/editor/diff checks passed; earlier approved application/tooling/documentation changes were preserved.
Result: Scope limitation: axe incomplete/manual-review results remain (login 1 rule, dashboard 2, products 2, form 2, dialog 2), covering contrast, an account-label review and hidden-focus checks. These are not violations or passes, and have not been silently suppressed; this PASSED status covers the executed automated axe and keyboard assertions, not full WCAG/screen-reader certification. README already documents these limits and the reusable runner. The pre-approved report was updated; F2 responsive smoke is next and requires approval, using installed Chromium at mobile/desktop widths without downloads, product writes, or service changes.

[F2] Chromium responsive smoke - FAILED
What I ran: Read project/QA/security instructions and current responsive source; created the approved ignored docs/qa/f2-responsive.mjs test runner; ran node --check, editor/diff checks and timeout 180s node docs/qa/f2-responsive.mjs. Used installed headless Chromium at 320x740, 390x844 and 1440x1000. Checked login, dashboard, products, delete dialog, create form and loaded edit form at each width. Reused one ADMIN login from exported credentials, kept browser HTTP/WebSocket traffic on localhost:5173, blocked product writes, and disabled all recordings. No package/browser downloads, application edits, build, or service changes occurred.
Result: All 18 expected screen/viewport phases completed with no runner errors: 198 recorded checks, 190 passed and 8 failed. At 390px and 1440px all 66 checks per width passed. At 320px 58/66 passed: the shared header causes page-level horizontal overflow on dashboard/products/create/edit, with document/body width 360px for a 320px viewport; the account button spans x=309.6 to 359.6 and is partially off-screen. The eight failures are these two checks repeated on four authenticated screens, not eight unrelated defects. Login and dialog checks pass at all three widths.
Result: Intended product-table horizontal scrolling stayed contained: 320px viewport has 286px table container / 792px content; 390px has 356px / 792px; desktop has 1390px / 1390px, all overflow-x auto. Last-column actions were reachable after local scrolling. Filters and form controls fit, mobile metric/chart/form grids changed columns as intended, both charts rendered, edit forms loaded without saves, form Cancel navigation worked, and dialog bounds/actions/Escape checks passed. This is viewport geometry/interaction smoke in Chromium, not a physical-device, touch, visual-pixel, Safari or Firefox audit.
Result: Initial/final authenticated product totals remained 500; product-write requests=0, blocked writes=0, rate-limit responses=0. No qa- records were created or needed. Fifteen external requests were intercepted/blocked before transmission; no non-local browser traffic was permitted. Artifact check of the ignored runner and existing test-result metadata found 0 exact dev-password matches, 0 JWT-looking strings, 0 cookie-header matches and 0 recording files; no matching contents or credential values were printed. No .env files were opened.
Result: Only ignored docs/qa/f2-responsive.mjs and this pre-approved report were added/updated. The pre-existing F1 changes in ten tracked files plus the untracked F1 runner were preserved unchanged. Syntax/editor/diff checks passed; no staging/commit/push/Git configuration changes were made. F2 remains failed and F3 was not started.
Likely cause / proposed fix (NOT APPLIED): frontend/src/styles.css line 24 and its mobile overrides at lines 127-132 leave a single-row flex header with non-shrinking branding, navigation and action controls whose combined width exceeds 320px; AppLayout.tsx lines 29-47 confirms the shared structure. Add a narrowly scoped small-screen header layout (for example wrap navigation onto a second row at the narrow breakpoint, or compact spacing without shrinking usable controls), preserving named navigation, create/account access and visible focus indicators. Do not mask the defect with body overflow-x hidden or hide required actions. Request approval for this application correction, retained responsive regression coverage, a short README responsive note, and another F2 run before proceeding to F3.

[F2] Chromium responsive smoke (approved header fix and regression rerun) - PASSED
What I ran: Applied the approved narrowly scoped max-width:380px CSS breakpoint: header wraps with navigation on a full-width second row while retaining brand, create and account controls, focus indicators and existing control sizes. Did not hide page overflow or remove controls. Retained the complete original F2 runner as version-controlled frontend/e2e/responsive.mjs, added npm run test:responsive, and made the old ignored docs entry point forward to it. Preserved all original checks/widths and added 380px/381px breakpoint-boundary cases. Updated README with the behavior, command, prerequisites and scope limits. Ran direct npm run lint, npm run test, npm run build, syntax/editor/diff checks, and one timeout 180s npm run test:responsive execution.
Result: The full F2 command exited 0: all 330 recorded checks passed, zero failed checks/phase errors, all 30 expected phases completed. Viewports were 320x740, 380x844, 381x844, 390x844 and 1440x1000. At every width, login/dashboard/products/delete dialog/create form/edit form checks passed. The former 320px document overflow and off-screen account-button failures are resolved, without dropping the document-width/account-bound assertions; original 390px/1440px checks and both sides of the new breakpoint also passed.
Result: Product-table scroll containment remains correct: container/content widths were 286/792 at 320px, 346/792 at 380px, 347/792 at 381px, 356/792 at 390px, and 1390/1390 at desktop, with overflow-x auto and last-column actions reachable after local scrolling. Responsive metric/chart/form grid columns, chart rendering, filters, all inspected form controls, form cancellation and dialog bounds/actions/Escape checks passed. Only viewport geometry/interaction was tested; physical devices, touch behavior, pixel-level visual review and non-Chromium engines are not covered.
Result: One ADMIN login was reused; initial/final product totals remained 500. Product-write requests=0, blocked write attempts=0, rate-limit responses=0, recordings enabled=false. Twenty-five external requests were blocked before transmission; permitted browser HTTP/WebSocket traffic used only localhost:5173. No qa- records were created, no real .env files were opened, and no package/browser download, service start/stop/restart or Git mutation occurred. Twelve relevant source/tooling/build/result files scanned: zero exact matches for either approved dev password, zero JWT-looking strings, zero cookie-header matches, zero recording files, zero production source maps; no matching contents were printed.
Result: Fresh lint, TypeScript/build and all 12 unit tests across two files passed. The pre-existing >500 kB JavaScript chunk warning remains (approximately 1,004.95 kB / gzip 304.23 kB; CSS 9.83 kB). Syntax/editor/diff checks passed. This phase changed only the focused header CSS, added the responsive npm script and retained runner, and extended README/report while preserving all earlier F1 work; no backend restart is needed. Changes remain unstaged/uncommitted for the user's workflow. F3 performance auditing is next and needs approval; inspect existing tooling first and request any installation/download separately.

[F3] Local production-artifact performance baseline and code-splitting review - PASSED
What I ran: Checked locally installed tools (Lighthouse/LHCI absent, Playwright available), existing production assets and route imports. Created the approved ignored [performance runner](./f3-performance.mjs), checked syntax/editor/diff diagnostics, then ran timeout 180s node docs/qa/f3-performance.mjs. Used existing Chromium PerformanceObserver/CDP APIs as the permitted measurement alternative, not a Lighthouse score. In the isolated browser only, intercepted localhost:5173 document/static requests with existing production dist files; live API requests continued through the running localhost proxy. No server/configuration changes or service starts were required. Measured three full navigations each to login and authenticated products at 1440x1000 with browser HTTP cache disabled, no CPU/network throttling, and a fixed one-second observation window after screen readiness. One ADMIN login occurred outside the measured samples.
Result: All six measurements completed, exit 0, no browser page errors, no unexpected request paths, no Vite dev-client/module resources. Each navigation loaded the same two production assets, totaling 1,014,798 decoded bytes. Median login: FCP 188 ms, observed LCP 188 ms, screen-ready 191.5 ms, observed CLS 0; individual observed LCP values 352/188/172 ms. Median products: FCP 140 ms, observed LCP 252 ms, screen-ready 279 ms, observed CLS 0.0431; individual observed LCP values 352/244/252 ms. Observed long-task blocking median was 0 ms for both screens, but the first login sample had 87 ms and first products sample had 5 ms; these are observed long-task sums, not Lighthouse Total Blocking Time scores.
Result: Static production bundle contains one JavaScript asset of 1,004,959 bytes plus CSS of 9,839 bytes. Node gzip estimates are 301,759 / 2,964 bytes respectively; these are offline estimates, not deployed HTTP compression measurements. Existing source eagerly imports every route in [App.tsx](../../frontend/src/App.tsx), including [DashboardPage.tsx](../../frontend/src/pages/DashboardPage.tsx), which eagerly imports Recharts. This explains why login and products both retrieve the complete chart-capable bundle and supports prioritizing route-level code splitting. No bundle/code changes were applied for this review.
Result: Measurement limits: this is a local, unthrottled production-artifact browser baseline, not deployed-site/network performance, a Lighthouse score, mobile throttling, field INP, or a performance SLA gate. Static assets/documents were fulfilled from local buffers, so document network/TTFB timings are not representative and were not used as deployment evidence. External fonts were blocked by the localhost-only policy, with fallback fonts used. HTTP cache was disabled, but the same browser process was reused (not three fresh-browser cold starts). LCP/CLS/long-task values cover only the stated observation window; no full-session/field certification or memory-leak conclusion is made.
Result: Initial/final authenticated product totals remained 500; product-write requests=0, blocked writes=0, rate-limit responses=0. Six external font requests were blocked before transmission; browser requests stayed on localhost:5173, no recordings or storage-state dumps were enabled, and no .env files or application/service/Git state were changed. Artifact check of the ignored runner and existing test-result metadata found zero exact dev-password matches, zero JWT-looking strings, zero cookie-header matches and zero recordings; no matching contents were emitted. Only this pre-approved ignored report and runner were added/updated; previous F1/F2 changes were preserved. Syntax/editor/diff checks passed. This PASSED status means baseline/review completed, not that the existing large-bundle warning is resolved.

Recommendations (NOT APPLIED; implementation/documentation beyond this report needs separate approval):

- Split route pages using React lazy/dynamic imports and an accessible Suspense fallback. Prioritize the dashboard so Recharts loads only when that route is needed; split the shared create/edit form route as well. Keep auth, role guards, query-client ownership and the top-level error boundary intact.
- Rebuild and repeat the same measurements, checking initial login/products bytes and dashboard/form chunk loading before deciding whether additional vendor chunks are useful. Retain the existing bundle-size warning rather than changing its threshold for this review.
- Investigate the observed products layout shift around authentication/loading transitions. The [products page](../../frontend/src/pages/ProductsPage.tsx) renders five skeleton rows for a ten-row page, a candidate source of unstable reserved space; attribution was not measured, so this is a hypothesis, not a confirmed cause.

Next approval: G1 concurrency checks use parallel creates/updates on qa-owned records, clean them up and verify the count returns to 500. These write data and must not run until the user approves. No code-splitting change, new Lighthouse installation or new server is authorized by completion of F3.

[HEALTH-F] Pre-commit branch health check - PASSED
What I ran: Read project/QA/security instructions; reviewed Git status/diffs, branch refs, ignore rules and tracked artifact paths; checked Mongo container health, localhost backend/frontend and authenticated product count; ran fresh npm run lint, npm run test, npm run build, both regression-runner syntax checks, and changed-file/build-output secret-pattern checks. No installs, external requests, product writes, service changes or Git mutations.
Result: On showcase-app; diff checks passed and nothing is staged. Ten tracked files are modified and two regression runners remain untracked for manual staging. Local branch refs match origin/showcase-app; no fetch was performed, so live remote synchronization was not verified.
Result: MongoDB healthy; backend health HTTP 200/UP with details/components hidden; frontend login HTTP 200 with app root. One successful ADMIN login using exported credentials confirmed totalElements=500; product writes=0. Credentials/cookies remained in memory and were not printed or persisted.
Result: Fresh lint passed; 12/12 unit tests across two files passed; TypeScript and production build passed. Both F1/F2 runner syntax checks passed. Existing JavaScript chunk warning remains: 1,004.95 kB (gzip 304.23 kB); production source maps=0. Prior F1/F2/F3 evidence was retained, not rerun; backend build was not rerun because this check covers frontend-only changes.
Result: Real .env files, logs, build/test outputs and this report are ignored; only environment examples matched the tracked environment-file check. Fifteen changed/new/build files scanned: zero exact dev-password matches, zero JWT values, zero private-key patterns and zero cookie-header values. No real .env files were opened.
Result: Only this pre-approved ignored report was edited during HEALTH-F; existing F changes were preserved. The user may now execute the previously supplied manual staging/commit/push/PR commands. G1 remains unrun and requires separate approval after the Git workflow.

[G1] Concurrent product creates and version-aware updates - FAILED
What I ran: Read AGENTS.md, project rules, gated QA protocol and SECURITY.md; confirmed a clean showcase-app at the locally fetched main merge commit; added frontend/e2e/concurrency.mjs; ran node --check, git diff --check and one timeout 180s node frontend/e2e/concurrency.mjs execution against localhost:8080 only. The runner uses exported ADMIN credentials/default username, in-memory authentication, five parallel qa-owned creates, three planned eight-request update races, ownership-checked cleanup and complete before/after inventory comparison. No installs, service changes, production-code edits or Git mutations.
Result: Backend health and ADMIN login succeeded. Initial inventory contained 500 distinct products and zero qa- records. All five parallel create requests returned HTTP 403, rather than the required 201; the runner exited 1 and stopped before any competing updates or stale replays. The intended 409/concurrency assertions therefore remain unverified, not passed.
Result: Cleanup discovery and final inventory succeeded: zero products created or deleted, count restored/remained 500, zero qa- records, and all seeded record fields—including ids, versions and GET-precision timestamps—equal the initial snapshot. No credential/token/cookie values or request bodies were printed or persisted.
Result: Read-only source comparison shows the new runner caches its CSRF header before authenticated inventory reads, while the existing QA API helper obtains CSRF immediately before each unsafe request. CSRF cookie/header lifecycle mismatch is a suspected harness cause of the uniform 403 responses, not a confirmed backend defect; this run did not capture enough sanitized denial diagnostics to distinguish CSRF rejection from another security rejection.
Result: Created only the reusable test runner and updated this pre-approved ignored report. No correction or second runtime attempt was applied after failure. G2 remains unrun.
Likely cause / proposed next step (NOT APPLIED): Approve a test-only diagnostic/correction to check cookie/header presence and equality as booleans, honor cookie deletion, obtain a fresh matching CSRF pair immediately before each parallel write batch, and snapshot that pair for the batch. Preserve every create, conflict, version, field-integrity and cleanup assertion; never disable CSRF or weaken authorization. Rerun G1 only after approval and stop again if 403 persists or login is rate limited.

[G1] Concurrent product creates and version-aware updates (approved harness correction and rerun) - PASSED
What I ran: Updated only frontend/e2e/concurrency.mjs with the approved CSRF lifecycle correction and boolean-only diagnostics; retained every original create, conflict, version, full-field/audit and cleanup assertion. Ran node --check, editor diagnostics, git diff --check and one timeout 180s node frontend/e2e/concurrency.mjs execution against localhost:8080. Used one ADMIN login from exported credentials/default username, in-memory cookies and no external traffic, installs, service changes or Git mutations.
Result: Five parallel POSTs returned 201 with five distinct server-generated ids and initial version 0; persisted fields/audit timestamps matched their inputs/responses. Count rose from 500 to 505, while all original seeded records stayed identical. Each of three eight-request same-product PUT races returned exactly one 200 and seven 409 ProblemDetails: totals 3 successful updates and 21 conflicts, with versions advancing exactly 1, 2, 3. Three additional stale replays returned 409 and left the complete persisted product snapshot unchanged.
Result: Every winner's persisted fields matched one complete contender, without mixed-field/lost-update corruption; createdAt was preserved and updatedAt was nondecreasing. The other four temporary products remained unchanged. Conflict bodies satisfied the ProblemDetail contract without the checked internal-class/stack-trace patterns. This is bounded concurrency smoke, not a sustained-load benchmark or proof against every possible interleaving.
Result: Thirteen CSRF pairs passed cookie-presence/header-equality checks. Runtime responses issued 38 CSRF-cookie deletions. The earlier runner cached its CSRF header across authenticated reads and did not honor deleted cookies; the corrected jar honors deletions, obtains a fresh matching pair immediately before writes and freezes the pair for parallel callers. The correction resolved all five prior 403 create failures without any backend/security-policy changes. No secret, token or cookie values were emitted; diagnostics contain only booleans/counts/statuses.
Result: Cleanup deleted all five owned qa- products and confirmed 404 for each. Final count=500, qa- records=0, and the complete sorted seeded inventory—including ids, versions, nested fields and GET-precision timestamps—matched the baseline exactly. Syntax/editor/diff checks passed. Only the new untracked reusable runner and this pre-approved ignored report changed; no backend restart is required.
Next approval: G2 load smoke proposes approximately 20 virtual users for 60 seconds on authenticated GET list requests, reporting p95 and error rate while avoiding repeated logins. Inspect installed tooling first; any tool installation/download requires separate permission. Do not start G2 until approved. The user retains the manual per-item commit/push workflow for the G1 runner.

[G2] Authenticated product-list load smoke - PASSED
What I ran: Read project/QA/security instructions; checked installed tools (k6/autocannon absent, Node available); added frontend/e2e/load-smoke.mjs as the permitted dependency-free equivalent. Ran syntax/editor/diff checks and timeout 120s node frontend/e2e/load-smoke.mjs against localhost:8080 only. Twenty asynchronous closed-loop workers ran for 60 seconds with one-second think time, five-second request timeouts and one shared ADMIN login from exported credentials/default username. No installation, product writes, external traffic, service changes, production edits or Git mutations.
Result: Completed 60.01 seconds, 1,204 requests, all HTTP 200; failed requests=0, error rate=0%, observed throughput=20.06 requests/second. Each worker completed 60–61 requests. Client-observed latency: p50=7.39 ms, p95=11.98 ms, p99=31.19 ms, max=83.83 ms. Timings include body consumption/JSON parsing and page validation; throughput includes think time. Setup/final inventory requests and login are outside the measured load totals.
Result: Every measured response matched the initial sorted 20-product page and totalElements=500, rather than only checking HTTP status. Initial/final full sorted inventories contained 500 distinct products and zero qa- records; all persisted response fields, ids, versions, nested specs and GET-precision timestamps matched exactly. Product writes=0; no cleanup was necessary.
Result: One login was reused in memory across all workers; no repeated-login limiter load was generated, no 429 responses occurred and no waiting/retry was performed. Source secret-pattern check found zero exact dev-password matches, zero JWT values and zero cookie-header values; only aggregate metrics/statuses were output. No real .env files, credential dumps, cookie jars, recordings or traces were used. Syntax/editor/diff checks passed; G1's untracked runner was preserved.
Result: Scope is a bounded local smoke, not k6, 20 distinct accounts, an arrival-rate/stress/capacity benchmark, production-network performance or an agreed latency SLA. Workers share one Node process/HTTP pool and one ADMIN identity; no CPU/memory/database telemetry or maximum throughput was measured. Existing backend health and inventory checks succeeded, but this item does not cover Mongo outage/restart behavior. Only the reusable untracked G2 runner and this pre-approved ignored report were added/updated.
Next approval: G3 would temporarily stop only this project's Mongo container, probe backend health/API error sanitization, restart the same container without removing its volume and verify recovery. This is intentionally disruptive and requires explicit approval before any stop. G3 has not run. Suggested manual G2 commit message: test: add bounded authenticated API load smoke.

[G3] Mongo outage handling and recovery - PASSED
What I ran: Read project/QA/security instructions and error handling; obtained configured Docker base commands; resolved the single existing mongodb container through exact Compose working-directory/service labels. Added frontend/e2e/mongo-outage.mjs with an explicit --approved-stop guard, ownership/named-volume checks, bounded Docker/HTTP operations and finally-block recovery. Ran syntax/editor/diff checks and one node frontend/e2e/mongo-outage.mjs --approved-stop execution. Used one in-memory ADMIN login from exported credentials/default username, stopped only the validated container with docker stop --time 10, issued parallel localhost health/product-list probes, and restarted the same container with docker start. No Compose .env loading, image pulls, volume removal, product writes, production edits, backend/frontend restarts or Git mutations.
Result: Initial container healthy, public health 200/UP, inventory=500 distinct products and zero qa- records. Confirmed the Mongo container was stopped and its named-volume mounts unchanged before sending outage probes. Public health returned HTTP 503/DOWN in 30,017 ms with details/components hidden; the authenticated product-list request returned HTTP 500 ProblemDetail in 30,015 ms. The API response used only standard ProblemDetail fields and passed the internal-class/stack-trace/connection-string/host/port/credential/token checks. Error bodies and cookie values were never printed or persisted.
Result: Finally-block recovery started the same existing container, then verified container healthy, public health HTTP 200/UP and identical named-volume mounts. Recovery plus final inventory validation completed in 6,464 ms. Final count=500, qa- records=0; the complete sorted inventory, including ids, versions, nested specs and GET-precision timestamps, matched the initial snapshot exactly. Product writes=0; no cleanup was necessary.
Result: Scope limits: this tests one local stop/start event with an already-issued JWT and a read request, not login or writes during an outage, prolonged outages, replica failover or a resilience SLA. Both outage responses took about 30 seconds; no shorter timeout requirement was defined. This latency is an observation for a separately approved timeout-budget review, not a change applied here. HTTP 500 was accepted as a controlled sanitized API failure; health correctly signaled unavailability with 503.
Result: Only the new reusable G3 test runner and this pre-approved ignored report were added/updated; existing G1/G2 runners were preserved. Syntax/editor/diff checks passed. Mongo was restored before reporting; no backend restart is needed for G3. Suggested manual commit message: test: verify Mongo outage handling and recovery.
Next approval: G4 checks backend restart/seeder idempotence. A backend restart is a separate disruptive action and has not been performed or approved by G3. The user may restart it manually, consistent with the established workflow, once G4's checks and required data-count visibility are agreed.

[G4] Backend restart and seeder idempotence (pre-restart baseline) - BLOCKED
What I ran: Read project/QA/security instructions and the Java launch guidance; inspected both dev seeders and the User document/repository; checked the existing port-8080 listener, public health, one ADMIN login, all five sorted 100-product pages and sanitized startup-log metadata. Saved only non-secret baseline metadata in docs/qa/g4-baseline.json. No Java launch/debug/restart operation, Mongo query, production edit or Git mutation occurred.
Result: Before restart: backend PID=10453, health HTTP 200/UP, 500 distinct products, zero qa- records. Full canonicalized inventory SHA-256=3f9ed625da98e9fbd1c60666acba8b75da6644eddcf168543443c35e4ad96372. Startup log confirms PID 10453, dev profile, completed startup and the nonempty-products seeding-skip message; recorded log inode=6948367 and byte offset=91840 to distinguish new startup evidence later. No raw log lines or credential values were printed.
Result: DevUserSeeder checks existsByUsername before inserting the fixed admin/user accounts, and User declares a unique username index. These source checks are not proof of the live users count or effective runtime index. The API exposes no users-list/count endpoint, so user-seeder idempotence cannot yet be verified independently through the approved HTTP access alone.
Result: The credential policy currently permits only exported DEV_ADMIN_PASSWORD/DEV_USER_PASSWORD and optional username variables. Reading Mongo container credentials would require an explicit scope exception; none were accessed. Backend restart and after-restart assertions remain unrun, not passed. Existing G1/G2/G3 runners were preserved.
Likely cause / proposed next step (NOT APPLIED): Before restarting, obtain approval for read-only users-count/username-uniqueness/index-metadata queries in this project's Mongo container, using its existing credentials transiently without printing values or reading .env; alternatively the user can supply counts from their own authenticated Mongo session before/after restart. Once the before-user baseline is available, ask the user to restart the backend manually, then verify a new PID/dev startup, fresh product-seeder skip evidence, identical product inventory and unchanged users counts. Do not proceed to H1 or label G4 passed until this evidence is complete.

[G4] Backend restart and seeder idempotence (user baseline captured) - BLOCKED
What I ran: With explicit approval for the limited credential-scope exception, read configured Docker commands and resolved this checkout's running Mongo service through exact Compose labels. Added frontend/e2e/support/mongo-user-metadata.mjs with an --approved-metadata guard, sanitized output and bounded operations; ran syntax/editor/diff checks and one metadata-only execution. Authentication referenced the existing root credentials only inside mongosh's container environment; credentials were not read into the host process, printed, persisted or placed in command arguments. No .env or password-hash fields were read and no data/service/Git changes were performed.
Result: The single application database with both products/users collections is springreactdemo. Products=500, users=2, admin=1, user=1, duplicate username groups=0; a non-sparse, non-partial unique single-field username index is present. Only counts, database name and the index boolean were returned, with no user documents/hashes. Saved this evidence in the existing ignored docs/qa/g4-baseline.json alongside the previously captured complete product-inventory digest and startup-log/PID metadata.
Result: The credential-visibility blocker is resolved. G4 is now waiting only for the user-owned backend restart, not a failed runtime assertion. No restart or after-restart checks have occurred, and G4 must not yet be reported as passed. The Java launch guidance was used to preserve manual restart ownership and avoid creating a second backend instance.
Proposed next step: Ask the user to restart only the backend from their terminal with the same dev profile/environment and existing QA log destination, leaving Mongo/frontend unchanged; then confirm Backend is UP. After confirmation, compare the new PID/startup and product-seeder skip evidence, API inventory digest and the same users/count/index metadata. Do not start H1 yet.

[G4] Backend restart and seeder idempotence (post-restart verification) - PASSED
What I ran: After the user manually restarted the backend and confirmed it was up, added frontend/e2e/restart-idempotence.mjs and ran node --check, editor/diff checks and one node frontend/e2e/restart-idempotence.mjs --approved-metadata execution. Compared the sole port-8080 listener and fresh startup-log section with the saved pre-restart baseline; checked public health, authenticated ADMIN product inventory, ADMIN/USER login plus /auth/me, and repeated the explicitly approved metadata-only Mongo helper. No agent-driven launch/restart, .env read, product/user write, dependency install or Git mutation occurred.
Result: Backend PID changed from 10453 to 157131. Fresh log evidence confirms the new PID, dev profile, completed startup and Product seeding skipped: products collection is not empty, with no fresh product-insert message. Health returned HTTP 200/UP with details/components hidden. This distinguishes a real new startup from an old log entry or unchanged running process.
Result: All five sorted 100-product pages contained 500 distinct products and zero qa- records. The full canonical inventory SHA-256 matched the saved pre-restart fingerprint exactly, covering ids, versions, nested fields, tags and GET-precision audit timestamps, not just the total count. Product writes=0; no cleanup was necessary.
Result: Mongo metadata matched the before-state exactly in springreactdemo: products=500, users=2, admin=1, user=1, duplicate username groups=0; the non-sparse/non-partial unique single-field username index remains present. Both accounts logged in with exported credentials/default usernames and /auth/me returned the expected identity/role. Two login attempts occurred; no rate-limit wait/retry was needed. No password hashes, credential values, JWTs or cookie values were returned or persisted.
Result: Syntax/editor/diff checks passed. Added only the reusable post-restart verification runner and updated this pre-approved ignored report, preserving all earlier G test files and the before-state checkpoint. Scope is one sequential manual restart against an already populated dev database; simultaneous multi-instance startup, empty-database seeding and password-hash equality are not covered. No backend/frontend code or configuration was changed.
Group G latest-result scoreboard: PASSED=4, FAILED=0, BLOCKED=0, SKIPPED=0. Historical failed G1 and pending G4 entries remain above for traceability; their latest completed reruns supersede those statuses. G1 concurrency, G2 bounded load, G3 Mongo outage/recovery and G4 restart idempotence are all passed within their stated scope limits.
Next approval: User's planned G commit/push/PR workflow comes before H1. Propose HEALTH-G (Git hygiene, current service health, product count, runner syntax, frontend lint/unit tests/TypeScript/build and secret-pattern checks) and wait for approval before running it. Commits/push/PR creation remain manual. Suggested G4 commit message: test: verify restart and seeder idempotence.

[HEALTH-G] Pre-commit branch health check - PASSED
What I ran: Read project/QA/security instructions; inspected Git branch/status/diffs, staged-file list, tracked environment/artifact paths and ignore rules; checked Mongo container health, localhost backend/frontend and the complete authenticated product inventory; ran fresh npm run lint, npm run test, npm run build, syntax checks for all five G runner/helper files, and changed/new/build-output secret-pattern checks. Did not rerun concurrency/load/outage/restart scenarios, query Mongo user metadata, install tools, change services or mutate Git.
Result: On showcase-app at aef0cdb; HEAD, cached origin/main and cached origin/showcase-app match. No fetch was performed, so live GitHub synchronization is not independently verified. Nothing staged and no tracked-file modifications; exactly five new G test/helper files await manual staging. Diff/syntax checks passed. Local main remains behind the fetched merge commit but is not the current branch or the PR head; manual commands will use origin/main for synchronization.
Result: Mongo healthy; backend HTTP 200/UP with details/components hidden; frontend localhost:5173/login HTTP 200 with the app root. One successful in-memory ADMIN login confirmed 500 distinct products, zero qa- records and an exact canonical inventory fingerprint match against the G4 baseline. Product writes=0; no credentials or cookies were output or persisted.
Result: Fresh frontend lint passed; 12/12 unit tests across two files passed; TypeScript and production build passed. The pre-existing JavaScript chunk warning remains (1,004.95 kB, gzip 304.23 kB); production source maps=0. Backend build was not rerun because G introduced only standalone QA scripts, with no application/dependency/configuration edits.
Result: Ten new/build files scanned: zero exact matches for either exported dev password, zero JWT values, zero private-key patterns and zero cookie-header values. Only .env.example/frontend/.env.example matched the tracked environment-file check; real .env, logs, build/test outputs and local QA report/checkpoint are ignored. No .env files were opened. The first scan attempt hit sandbox spawnSync git EPERM; the approved escalated rerun completed successfully, so this was a tool-sandbox restriction, not an application failure.
Result: Only this pre-approved ignored report was edited during HEALTH-G. Group G's latest completed statuses remain 4 passed, zero failed/blocked/skipped. Prepared manual commands for four separate per-item commits, push to showcase-app and a new PR targeting main; no stage/commit/push/fetch/merge/PR operation was executed by the agent. Stop on unexpected Git changes/conflicts; if synchronization introduces new code, repeat relevant verification before publishing. H1 remains unrun.

[HEALTH-G] Pre-commit branch health check (fresh rerun after reported chat limit interruption) - PASSED
What I ran: Re-read project/QA/security instructions and repeated Git/ignore checks, Mongo/backend/frontend health checks, one in-memory ADMIN login and complete authenticated inventory comparison, frontend npm run lint/test/build, node --check for all five G runner/helper files, and changed/new/build secret-pattern checks. All evidence below is from this fresh rerun, not only the earlier interrupted handoff. No load/outage/restart reruns, installations, service changes or Git mutations.
Result: On showcase-app at aef0cdb; HEAD equals cached origin/main and cached origin/showcase-app. Nothing staged, no tracked modifications; five untracked G scripts/helpers await manual staging. Diff and all five syntax checks passed. No fetch/live GitHub query was performed. Local main remains behind the remote-tracking merge commit; use origin/main when synchronizing rather than the stale local main branch.
Result: Mongo healthy; backend HTTP 200/UP with details hidden; frontend localhost:5173/login HTTP 200 with the app root. One successful ADMIN login verified 500 distinct products, zero qa- records and an exact full canonical fingerprint match against the G4 baseline. No product writes; credentials/cookies stayed in memory.
Result: Fresh lint, all 12 unit tests in two files, TypeScript and production build passed. Existing large JavaScript chunk warning remains: 1,004.95 kB / gzip 304.23 kB. Ten new/build files scanned: zero exact dev-password matches, zero JWT values, zero private-key patterns and zero cookie-header values; production source maps=0. Real .env, logs, build/test outputs and local QA report/checkpoint are ignored; only environment examples matched tracked environment paths. No .env files were read.
Result: Only this pre-approved ignored report was edited. Backend build and G1-G4 scenarios were not repeated because this scope was the approved pre-commit health check, with no backend/application changes. Group G's latest results remain 4 passed, zero failed/blocked/skipped. Provide manual commands for separate G1/G2/G3/G4 commits, push showcase-app and create its PR to main, preserving ignored QA evidence locally. H1 remains unrun; any synchronization that introduces new code requires re-verification before publishing.

[H1] Static analysis (tooling inspection and configuration proposal) - BLOCKED
What I ran: Read AGENTS.md, .codex/project-rules.md, .codex/qa-protocol.md and SECURITY.md; inspected Git status, Maven/frontend manifests, ESLint and TypeScript configuration, existing generated-analysis report names and ignore rules. Ran npm run lint and inspected effective ESLint configurations through its local API. Sandbox stream-permission warnings prompted an escalated local rerun; that lint check exited 0. No external traffic, package installation, Maven plugin execution, application request, database write, service change or Git mutation occurred.
Result: Clean showcase-app at 72377fd (merged G PR); existing lint passed. Backend targets Java 25 and declares JaCoCo 0.8.16, but no SpotBugs/FindSecBugs configuration. Coverage instrumentation is not a substitute for security static analysis.
Result: Installed ESLint 10.14.0 and typescript-eslint 8.72.1 are present; eslint-plugin-security is absent. Effective configurations contain 105 rules for sampled application/E2E TypeScript files, 78 for eslint.config.js and zero for e2e/concurrency.mjs; all sampled configurations contain zero security-plugin rules. This is a confirmed coverage gap, not evidence that application vulnerabilities were found or ruled out.
Result: Full H1 security scanning remains unrun pending separate approval for tooling/configuration and any necessary downloads. Only this pre-approved ignored report was edited. No backend restart is needed for the proposed tooling-only work.
Likely cause / proposed next step (NOT APPLIED): Add an opt-in Maven static-analysis profile with pinned Java-25-compatible SpotBugs and FindSecBugs versions, scoped to application bytecode with reports under target; preserve normal build/test behavior. Add an ESLint-10-compatible security plugin and security lint command, explicitly cover Node .mjs QA helpers with Node globals, preserve existing React/TypeScript rules, and review findings individually without blanket exclusions or automatic production fixes. Verify supported versions from official sources before installation; do not downgrade Java, ESLint or dependencies to force compatibility. Include a short README tooling/commands/limitations section in the requested approval. Then run both analyzers plus relevant build/tests, report findings by severity and request separate approval for any production fixes. Stop here for approval; H2 is not authorized.

[H1] Security static analysis (approved tooling, documentation and verification) - FAILED
What I ran: After explicit approval, verified versions/configuration from official SpotBugs/FindSecBugs/ESLint-plugin sources and npm/Maven metadata; installed pinned eslint-plugin-security 4.2.1 using npm install --ignore-scripts --no-audit --no-fund; added an opt-in Maven static-analysis profile (SpotBugs Maven 4.10.5.0/core 4.10.5 and FindSecBugs 1.14.0), dedicated frontend security configuration/command and Node .mjs lint coverage; documented commands, paths, gates and limitations in README. Ran timeout 240s ./mvnw -B -Pstatic-analysis -DskipTests compile spotbugs:check, both frontend lint commands with ignored JSON reports, npm run test, npm run typecheck:e2e, npm run build, six in-memory lint-configuration checks, editor diagnostics and Git diff/ignore checks. No production source, application YAML, test assertions, services, database records or Git history/index were changed; no .env files were read.
Result: Java 25.0.1 successfully ran the analyzer with FindSecBugs loaded. Compilation succeeded; the strict check exited 1 for 52 findings, with zero analysis errors and zero missing classes. Tool priorities: 31 normal/medium and 21 low, zero high-priority reports; these are analyzer priorities, not independently confirmed vulnerability severities. Native findings: backend/springreactdemo/target/spotbugsXml.xml; rendered reports: target/spotbugs/spotbugs.xml and spotbugs.html. Findings remain unsuppressed.
Result: Final normal lint passed with zero errors/warnings. Security lint completed with zero errors and 65 warnings, then exited 1 because --max-warnings 0 is enforced: 31 unsafe-regex, 30 object-injection, one non-literal-regexp and three non-literal-fs-filename warnings. Sixty-four warnings are in QA code and one in application code. Initially, newly covered Node runners also had 16 no-undef errors for DOM globals inside Playwright callbacks; the tooling-only correction declares five read-only browser globals only for accessibility/responsive runners. no-undef, React/TypeScript rules and every security rule remain enabled; no source suppression or baseline was added.
Result: Frontend 12/12 unit tests across two files, E2E TypeScript checking, TypeScript/production build and six synthetic configuration assertions passed. The assertions prove security rules are active (15), an unsafe eval fixture is detected without execution, Node globals work, unknown names still fail, browser globals are scoped, and React rules remain active. Existing bundle warning remains: JavaScript 1,004.95 kB (gzip 304.23 kB). Full backend clean verify was NOT RUN: MONGODB_TEST_URI is absent in both sandbox and actual escalated build environments; no development URI was substituted and no earlier test/coverage result is presented as fresh.
Result: Changed README.md, backend/springreactdemo/pom.xml, frontend/eslint.config.js, frontend/package.json and package-lock.json; created frontend/eslint.security.config.js. Only this pre-approved ignored QA report was additionally updated; generated reports/build outputs remain ignored. No backend restart is needed. H1 remains failed because both security gates have unresolved findings; successful tool execution is not a clean security result. Backend regression verification is separately blocked pending the exported dedicated test URI. H2 is not authorized.
Likely cause / proposed next step (NOT APPLIED): Review/classify the findings individually, approve focused fixes for confirmed issues and only narrow evidence-backed suppressions for false positives; never disable whole rules or raise thresholds to obtain a pass. Export MONGODB_TEST_URI in the agent/build environment before approving a full backend verification rerun. Request permission before fixes, further documentation changes, another H1 run or H2.

H1 initial finding triage (source review only; severity below is provisional human assessment, not the tool priority):

| Assessment | Finding and evidence | Proposed disposition, NOT APPLIED |
| --- | --- | --- |
| Medium design-hardening candidate | 26 EI_EXPOSE_REP/EI_EXPOSE_REP2 reports: Product getters/setters (Product.java:105,109,113,117), DTO collection components (ProductRequest/ProductUpdateRequest/ProductResponse/ProductPageResponse/AuthUserResponse), User roles (User.java:28,44) and injected collaborators (ProductController:42, ProductSeeder:56, ProductService:41, AuthService:36). Collection aliases are real, but constructor-injected framework collaborators are expected and do not prove an external attack. | Consider defensive collection snapshots, including nested specs and roles, with mutation-isolation tests. Review DI warnings separately; do not blindly copy Spring collaborators or make proxy-dependent classes final. |
| Low hardening candidate, exploitability unproven | CRLF_INJECTION_LOGS at api/ApiExceptionHandler.java:101 logs request URI with an exception. Parameterized logging does not itself escape line breaks; parser/container rejection may constrain input. DM_CONVERT_CASE at the same file:108 uses default-locale lowercasing in ProblemDetail type creation. | Consider bounded CR/LF-safe URI logging and Locale.ROOT, with log-injection/locale regression tests. Do not change logging or production behavior without approval. |
| Informational/expected design hotspots | 11 SPRING_ENDPOINT, one SERVLET_PARAMETER, one SERVLET_HEADER and four COOKIE_USAGE reports identify controllers/request inputs/cookie reads. SecurityConfiguration request authorization, typed validation and CSRF checks must be considered; a hotspot is not proof these protections are missing. | Retain the existing security tests and document individual source/dataflow reviews before any narrow suppression. No CSRF/CORS/cookie protection should be removed. |
| Expected dev-only behavior | Two PREDICTABLE_RANDOM reports at ProductSeeder.java:71,72 refer to the explicitly reproducible fixed-seed product generator, not password/token generation. Seeder is dev-profile-only. | Preserve reproducibility; consider only narrow seeder-specific justification after approval, not replacing the required deterministic fixture generator. |
| Low/in-process hardening review | Three CT_CONSTRUCTOR_THROW reports (AuthService.java:32; LoginRateLimiter.java:28,32) and two THROWS_METHOD_THROWS_CLAUSE_BASIC_EXCEPTION reports for SecurityFilterChain factory methods. Constructors intentionally reject invalid configuration; Spring configuration methods legitimately propagate framework exceptions. | Review finalizer/proxy constraints and expected framework signatures individually. Do not remove startup validation or broadly suppress constructor warnings. |
| Likely false positive in application code | security/detect-unsafe-regex at frontend/src/pages/ProductFormPage.tsx:151 flags the anchored price pattern with bounded repetitions (up to 12 whole digits and 2 decimals). No unbounded nested repetition appears in that pattern. | Keep client validation intact; a focused adversarial-input test and narrow documented disposition can support suppression if approved. No source change was applied. |
| QA-only security hotspots needing individual review | Remaining 64 frontend warnings cover response/token-redaction regexes, comparison/canonicalization dynamic keys, dynamic test regular expressions, and fixed repository-resolved log/checkpoint filesystem paths. Examples: concurrency.mjs:29/34, restart-idempotence.mjs:75/85/86, support/mongo-user-metadata.mjs:80, product-form.e2e.ts:16, support/safe-reporter.ts:7. | Review each flagged trust boundary; keep secret redaction and every existing assertion. Any regex/suppression changes require approval and regression tests. These heuristics do not establish a real NoSQL/prototype-pollution/path-traversal exploit. |

Compatibility references: https://spotbugs.github.io/spotbugs-maven-plugin/ ; https://spotbugs.github.io/spotbugs-maven-plugin/spotbugs-mojo.html ; https://github.com/spotbugs/spotbugs/releases ; https://find-sec-bugs.github.io/ ; https://github.com/eslint-community/eslint-plugin-security . Network use was limited to approved tooling documentation/registry metadata and plugin/dependency downloads; no vulnerability database or application traffic was generated.

[H1] Finding-by-finding remediation plan (inspection only; scanner status unchanged) - FAILED
What I ran: With approval for planning only, re-read repository/QA/security instructions, checked Git status and reviewed existing native Java/ESLint reports, affected source, validation tests and installed ESLint rule implementations. Created docs/qa/h1-remediation-plan.md with one disposition row per finding, proposed tests and separately gated implementation batches. Did not execute analyzers/tests, install packages, contact services/network, read .env, inspect database records or mutate Git.
Result: Inventory reconciled to 117 distinct row IDs: 52 Java findings and 65 frontend warnings, preserving separate same-line/column findings. Source review distinguishes 22 mutable-collection aliases from four expected DI aliases, locale/logging candidates, framework/input/cookie hotspots, dev-only RNG and constructor/signature reports. These are not 117 confirmed exploitable vulnerabilities.
Result: Corrected the initial broad frontend description: 29 of the 31 unsafe-regex warnings are controlled-DOM label locators, one is the bounded reporter-id parser and one the bounded price validator; none of these reported unsafe-regex locations is a token-redaction pattern. All 30 dynamic-property, three fixed-path filesystem and one dynamic-label-regexp finding have individual rows and trust-boundary actions. Existing redaction and QA assertions must be retained.
Result: Plan recommends P1 collection ownership with null-preserving nested snapshots and mutation-isolation/validation/JSON/Mongo tests; P2 locale/logging; P3 frontend/QA fixes or evidence-backed local exceptions; P4 narrow Java expected-design dispositions; P5 separately approved verification. No suppression, code fix, config edit, rerun or restart was authorized/applied by this planning approval. H1 remains FAILED from the existing unresolved gates; planning completion is not a scanner pass. MONGODB_TEST_URI availability was not rechecked; the prior full-backend-test blocker is not considered resolved.
Result: Added only the pre-approved ignored plan and this report; preserved all six existing tooling/README changes. Both QA documents remain Git-ignored, so they will not be included by normal staging. No backend restart is required for this planning step. Request approval for P1 implementation, focused tests and the specified README/QA documentation before making changes; H2 remains unauthorized.
Likely cause / proposed next step (NOT APPLIED): Strict gates still contain unremediated or undispositioned findings. Obtain separate implementation approval for P1 first, preserve optional/null JSON validation behavior and Spring/Mongo mapping, and require the dedicated exported test URI before claiming full backend regression success. Do not broadly exclude findings or alter assertions to make gates pass.

[H1/P1] Collection ownership (initial expanded offline regression) - FAILED
What I ran: After explicit Batch-1 approval, added null-preserving collection snapshots, entity/record ownership changes and focused tests. Initial 28-case isolated run passed; the expanded 41-case suite had seven failures, zero errors, zero skipped cases.
Result: The seven new parameterized validation cases reached HTTP 400 with the expected Request validation failed title, but their top-level $.errors map assertion failed. The new standalone JsonMapper lacked Spring's ProblemDetail mixin, so extension properties were not flattened as they are in the Boot application. This was a new test-configuration issue, not proof that collection snapshots removed production field errors. No existing test or production error handler was changed.
Proposed correction within approved test implementation: Configure the new standalone mapper with the cached Spring ProblemDetailJacksonMixin; retain all field-error assertions and rerun. The subsequent final result below supersedes this intermediate failure; it is retained for traceability.

[H1/P1] Collection ownership (implementation and focused offline verification) - PASSED
What I ran: Implemented approved Batch 1 only, then ran timeout 180s ./mvnw -o -B -Dtest=CollectionSnapshotsTest,CollectionOwnershipTest,CollectionContractTest,ProductRequestValidationTest,ProductServiceTest,LoginRateLimiterTest,SecurityConfigurationTest test. The final strengthened run included both POST and PUT null/field-validation checks. Used cached dependency source to confirm installed Spring/Jackson APIs; ran editor diagnostics, source/diff checks and a 12-file secret-pattern scan. No downloads, H1 analyzer rerun, live HTTP/database traffic, service change or Git mutation occurred.
Result: Final focused run PASSED: 41 tests across seven suites, zero failures/errors/skips (26 new collection/contract cases plus 15 unchanged isolated regressions). New tests verify input/output alias protection, recursive map/list isolation, null elements/values and numeric types, cycle/depth/node guards, shared noncyclic subtrees and the largest valid list tree. Existing validation/service/rate-limiter/CORS tests are unchanged; no assertion, coverage exclusion or security rule was removed.
Result: Standalone Jackson-3/MVC checks passed: optional null collections accepted on create/update; ordinary invalid tags, keys, nesting, name, stock and price still return field-level 400 ProblemDetail for both POST and PUT; unknown id/roles rejected; extreme depth returns sanitized 400 rather than 500; stale-version handling remains 409. Offline NoOpDbRefResolver/Mongo conversion preserves Decimal128 price, GET-independent stored timestamps, version and roles and exposes protected collections after field hydration. This is mapping/contract evidence, not a live Mongo/auditing/authentication test.
Result: Added common/CollectionSnapshots.java and three new tests; modified Product, User and five collection-bearing API records. Snapshots are null-preserving, immutable containers on entry/exposure; specs recursively copy Map/List containers and retain ordinary JSON scalar types. Guards reject cycles and more than 64 nesting levels or 100,000 visited nodes, above the valid specs envelope. Unsupported non-JSON leaves remain subject to existing validation, not arbitrary object cloning. README documents behavior, focused command, mapping limits and full-suite requirement; this report and the ignored remediation plan were updated. Prior H1 tooling/README changes were preserved.
Result: Compilation, editor diagnostics and diff checks passed. Twelve Batch-1 source/test/README files scanned: zero private-key markers, zero JWT values, zero exact matches for either available dev password; no values or matching lines were printed. Full ./mvnw clean verify remains BLOCKED because MONGODB_TEST_URI was not exported in the actual build environment; no development URI was substituted. No fresh full-suite/coverage/scanner count is claimed; H1 remains FAILED overall pending unresolved findings and rescan. Frontend checks were not repeated because Batch 1 changes only backend collection ownership and documentation.
Next approval: Make the dedicated MONGODB_TEST_URI available to the build process, then approve full backend verification and/or a Java-only analyzer rescan before Batch 2. No later-batch fixes/suppressions or live API/E2E reruns are authorized. No backend restart was performed or needed for these offline checks; a user-owned restart is required before later live verification of changed backend code. All changes remain unstaged/uncommitted on showcase-app.

[H1/P1] Full backend verification (approved preflight) - BLOCKED
What I ran: Re-read repository/QA/security instructions; inspected test profile and integration-test configuration, existing diffs and the actual escalated build environment using presence/equality booleans only. Did not start ./mvnw clean verify after its required environment prerequisite failed.
Result: MONGODB_TEST_URI is still not exported. application-test.yml requires it directly with no fallback to MONGODB_URI. No development URI, invented connection string or .env content was used. Full-suite test count and new full coverage remain unavailable; the previous focused 41-test pass is not presented as a fresh full build.
Result: Existing application-context tests were left intact; none was skipped or weakened to manufacture full-build success. No full-test database connection, application traffic, service change, Git mutation or production/config edit occurred. The separate approved Java-only scan proceeded independently because it does not require the URI.
Likely cause / proposed next step (NOT APPLIED): The dedicated variable has not reached this build process's inherited environment. Make MONGODB_TEST_URI available to this build session and confirm readiness, without pasting its value; then retry full clean verify before advancing to Batch 2. A backend restart is not needed to run tests.

[H1] Java-only rescan after Batch 1 - FAILED
What I ran: Saved the prior report's sanitized finding metadata in memory, then ran timeout 240s ./mvnw -o -B -Pstatic-analysis -DskipTests compile spotbugs:check using cached SpotBugs/FindSecBugs tooling. Parsed the new native report and compared findings by pattern/class/method/field as a multiset. Checked Git status/diffs and updated only the pre-approved ignored QA report/remediation plan. No new downloads, test application context, database access, production changes, suppressions, threshold changes or service/Git mutations.
Result: Analyzer completed and compilation succeeded. Strict check exited 1 for 30 findings, with zero analysis errors and zero missing classes. Previous 52 -> current 30: exactly 22 removed, zero new findings. Removed patterns: 11 EI_EXPOSE_REP and 11 EI_EXPOSE_REP2, across Product, ProductRequest, ProductUpdateRequest, ProductResponse, ProductPageResponse, AuthUserResponse and User. All targeted Batch-1 aliases are absent in this fresh scan; no findings were filtered out.
Result: Remaining counts: SPRING_ENDPOINT 11; EI_EXPOSE_REP2 on injected Spring collaborators 4; COOKIE_USAGE 4; CT_CONSTRUCTOR_THROW 3; PREDICTABLE_RANDOM 2; THROWS_METHOD_THROWS_CLAUSE_BASIC_EXCEPTION 2; CRLF_INJECTION_LOGS 1; DM_CONVERT_CASE 1; SERVLET_PARAMETER 1; SERVLET_HEADER 1. These counts are scanner findings/hotspots, not 30 confirmed vulnerabilities. Original plan IDs J04-J07/J20-J33/J40-J41/J51-J52 are now scanner-resolved; other Java rows remain open.
Result: Fresh native XML is backend/springreactdemo/target/spotbugsXml.xml; the report directory remains ignored. Frontend security lint was not rerun and its prior 65 warnings are unchanged as historical evidence. Full backend clean verify remains independently blocked as above. H1 is not PASSED overall, and no later batch or H2 has started.
Likely cause / proposed next step (NOT APPLIED): Thirty unsuppressed findings remain in the previously planned later batches; do not weaken the scanner gate. Resolve the isolated test-URI prerequisite and retry the approved full backend verification first, then seek separate approval for Batch 2 locale/logging changes and tests.

[H1/P1] Full backend verification (retry after user reported MONGODB_TEST_URI set) - BLOCKED
What I ran: Re-read project/QA/security instructions, checked Git status and performed one secret-safe environment preflight in the actual escalated command environment. Only availability/isolation/override booleans were emitted; no .env or URI value was read from disk or printed. Did not start Maven after the required variable was found absent.
Result: testUriExported=false. Direct Spring Mongo URI overrides and SPRING_APPLICATION_JSON are also absent. The user may have exported the variable in another terminal/process environment, but it has not reached this build process; no attempt was made to retrieve it from files or another process. Full clean verify and new full-suite/coverage results remain unrun, not failed tests.
Result: No source/config edits, runtime requests, database writes, new scan, service changes or Git mutations occurred. Prior evidence remains unchanged: 41 focused tests passed; latest Java scan has 30 findings, down from 52 with 22 removed and zero new findings. Only this pre-approved ignored report was appended.
Likely cause / proposed next step (NOT APPLIED): Shell exports affect child processes, not an already-running separate process environment. The user can run the approved offline ./mvnw -o clean verify from backend/springreactdemo in the same terminal where MONGODB_TEST_URI is exported and share only sanitized build/test summary lines; alternatively make the variable available to this agent's command environment and confirm readiness before another retry. Do not paste the URI, read .env, substitute a dev URI or start Batch 2 while this verification is pending.

[H1/P1] Full backend verification (user-executed build, locally corroborated) - PASSED
What I ran: The user ran the full backend build in their terminal and supplied sanitized Maven output showing BUILD SUCCESS, 63 tests and completed packaging/JaCoCo reporting. The agent did not execute this build. Read only aggregate Surefire suite attributes and top-level JaCoCo counters from existing local artifacts; checked packaged-JAR presence, Git status and diff whitespace. No .env, URI, credential, raw report properties, service or database access was needed.
Result: Local Surefire reports corroborate 63 tests across 10 suites, zero failures, zero errors, zero skips. User output shows successful jar/repackage and verify-phase JaCoCo report, with elapsed build time 34.738 seconds, finishing 2026-11-07 13:31:44 +05:30. The packaged JAR exists. This supersedes the previous full-verification BLOCKED results for this code state; it does not establish that the private variable has become visible in the agent environment.
Result: JaCoCo aggregate line coverage=516 covered/133 missed/649 total (79.51%); branch coverage=158 covered/78 missed/236 total (66.95%). Report modification time=2026-11-07T08:01:44.631Z, matching the user's build completion. No previous coverage figure was substituted and no coverage threshold/exclusion changed.
Result: Batch 1 now has focused tests, full backend test/build evidence and a fresh Java scan confirming exactly 22 targeted alias findings removed (52 -> 30, zero new findings/errors/missing classes). H1 remains FAILED overall for the remaining Java findings and prior frontend warnings; analyzers were not rerun after the user's clean build. Successful normal clean verify does not activate or pass the opt-in static-analysis profile.
Result: Only this pre-approved ignored QA report and remediation-plan status were updated. Existing source/tooling/README edits are preserved, nothing staged or committed, and no further fixes, tests, scans, runtime reruns or service changes occurred. Historical blocked/intermediate failed entries remain for traceability.
Next approval: Batch 2 proposes Locale.ROOT ProblemDetail type generation and bounded CR/LF-safe logging with regression tests and corresponding documentation. Do not apply it, introduce suppressions, restart the backend or begin H2 without approval. No restart is required to acknowledge the completed build; a user-owned restart will be needed before later live verification of changed backend code.

[H1/P2] Stable error contracts and bounded safe logging (approved conditions) - PASSED
What I ran: Read project/QA/security instructions and existing handler/contracts; implemented only the approved logging/locale changes, tests and documentation; showed the production diff/new helper and test/documentation scope before final verification. Ran timeout 180s ./mvnw -o -B -Dtest=ApiExceptionHandlerContractTest,LogSanitizerTest,CollectionSnapshotsTest,CollectionOwnershipTest,CollectionContractTest,ProductRequestValidationTest,ProductServiceTest,LoginRateLimiterTest,SecurityConfigurationTest test. Both the initial 79-case run and final 79-case run passed; the final run includes a shown test-only cleanup using the real controller MethodParameter instead of an unused reflection dummy. No assertion was removed, weakened or suppressed.
Result: 79 tests across nine suites, zero failures/errors/skips. Thirty-three new contract cases assert exact literal type URIs, statuses, titles, details, instances and serialized field names under root/English/Turkish defaults for 400/401/403/404/409/429, plus 400/401/404 alternatives and 415. The five new log tests also assert the unchanged 500 contract under Turkish locale. Existing ProblemDetail titles, statuses, URI literals, details and extension keys are unchanged; only type construction now uses Locale.ROOT.
Result: New package-private LogSanitizer replaces CR/LF, all ISO controls, Unicode format/line/paragraph controls and isolated surrogates, limits each logged value to 512 UTF-16 units including truncation suffix, and preserves normal Unicode without URL decoding. In-memory appender tests prove a CR/LF-containing very long value yields one rendered line and truncates, exact-boundary/Unicode handling works, and no new logs are emitted for handled client errors. Request bodies/query strings/headers/cookies and raw exception/cause/suppressed messages are never selected for this log; generated opaque private markers never reach captured output and are not persisted.
Result: Unexpected-error logging now retains only the already-logged path and original exception type. The raw Throwable attachment/stack trace is removed to prevent unsanitized exception messages from bypassing sanitization; this diagnostic reduction was explained before edits and in the pre-verification diff. No new request fields are logged and client 500 payload remains unchanged. API response instance paths are not log-sanitized. This is not a claim that arbitrary secrets placed in URL paths or unrelated application logs are automatically discovered/redacted.
Result: Changed ApiExceptionHandler and README; added LogSanitizer, ApiExceptionHandlerContractTest and LogSanitizerTest. Updated only approved ignored QA documentation otherwise, preserving all prior work. Editor/diff checks passed. Five P2 source/test/README files scanned: zero private-key markers, zero JWT values, zero exact matches for either available dev password; no values/matching lines emitted. No .env read, network/download/install, live HTTP/DB write, service/Git mutation, security/config change, or suppression occurred. Full clean verify for this revision was deliberately not run because the user will run it manually; no new full coverage is claimed.

[H1] Java-only rescan after Batch 2 - FAILED
What I ran: After showing the diff and passing focused tests, ran timeout 240s ./mvnw -o -B -Pstatic-analysis -DskipTests compile spotbugs:check with unchanged Max effort/Low threshold and cached plugins. Parsed native findings and errors, grouped/classified them in docs/qa/h1-batch2-findings.md. No exclusion file, suppressing annotation or POM filter reference was created/applied.
Result: Compilation and analysis completed; strict gate exited 1 for 28 findings, zero analysis errors, zero missing classes. CRLF_INJECTION_LOGS and DM_CONVERT_CASE disappeared without suppressions: 30 -> 28, zero new findings. Overall sequence: 52 -> 30 -> 28. Batch-1 collection aliases remain absent. Frontend lint was not rerun.
Result: Remaining pattern counts/classifications: CT_CONSTRUCTOR_THROW=3 REAL (conditional low in-process hardening, no demonstrated remote exploit); EI_EXPOSE_REP2=4 FALSE POSITIVE for intentional constructor-injected collaborators rather than caller-owned DTO state; SPRING_ENDPOINT=11, COOKIE_USAGE=4, PREDICTABLE_RANDOM=2, SERVLET_PARAMETER=1, SERVLET_HEADER=1 and THROWS_METHOD_THROWS_CLAUSE_BASIC_EXCEPTION=2 are DESIGN CHOICE. Totals REAL=3, FALSE POSITIVE=4, DESIGN CHOICE=21. Design/false-positive judgments do not suppress or pass the current gate and do not establish absence of all vulnerabilities.
Result: Four narrow, commented EI_EXPOSE_REP2 exclusion drafts are in the ignored P2 report, matching exact class, constructor signature and injected field. They are only proposals for a future spotbugs-exclude.xml and separate approval; no such file is added or configured. No CRLF/locale suppression is proposed because both reports are now gone. Constructor/finalizer items remain visible for a separately approved review/fix.
Next step: User runs ./mvnw clean verify in the backend module with the dedicated exported MONGODB_TEST_URI and pastes only sanitized summary lines. Expected full count is 101 (63 previous + 38 new), not yet verified. Do not apply proposed exclusions, begin P3/P4/H2, restart services or commit/push without separate approval. No restart is needed for offline tests; a user-owned restart will be needed before later live verification of the changed handler.

[H1/P2] Full backend verification (user-executed build, locally corroborated) - PASSED
What I ran: The user executed the full backend build and supplied sanitized Maven output. The agent read only aggregate local Surefire test-suite attributes and top-level JaCoCo counters, checked packaged-JAR presence and Git status/diff whitespace. The agent did not run this build, read any URI/.env/credentials, or rerun analyzers.
Result: Local reports corroborate 101 tests in 12 suites, zero failures, errors or skips. The user's build completed jar/repackage and verify-phase JaCoCo reporting, BUILD SUCCESS, elapsed 28.318 seconds, finished 2026-11-07 13:54:55 +05:30. Packaged JAR exists. All 38 new P2 test cases and the previous 63 full-suite cases are included.
Result: Current full coverage: 542 covered/129 missed/671 total lines (80.77%); 185 covered/77 missed/262 total branches (70.61%). JaCoCo report modification time=2026-11-07T08:24:55.871Z, matching the user's completion time. These replace the pre-P2 coverage figures for the current revision; no threshold or exclusion was changed.
Result: Batch 2 now has focused and full-build verification plus the completed unfiltered Java rescan reducing 30 to 28 findings. H1 remains FAILED overall for those remaining reports and the historical frontend warnings. A normal successful clean verify does not activate the static-analysis profile. No analyzer run or full-build execution by the agent is implied.
Result: Updated only the pre-approved ignored QA report, P2 finding-report handoff and remediation-plan status. No source/config edit, suppression, XML exclusion, install/download, HTTP/database traffic, service change or Git mutation occurred. Existing work is preserved and unstaged; all exclusions remain proposals requiring separate approval.
Next approval: Propose Batch 3 frontend/QA hardening and regression tests/documentation, with no suppressions unless separately approved. Do not begin P3/P4 or H2, apply DI exclusion drafts, restart services or commit/push merely because this full build passed.

[H1/P3] Initial new-fixture checks - FAILED
What I ran: Implemented the separately approved frontend/QA hardening and new offline tests, then ran unit tests and normal/security lint using installed dependencies.
Result: The first unit run passed 50/51 cases; one new test incorrectly expected the unchanged price regex to accept a final newline. A separate evaluation of the original regex confirmed rejection. Only the new expectation was corrected and expanded to CR/LF/Unicode terminators; production validation stayed unchanged.
Result: Initial lint found two no-unexpected-multiline errors in new it.each formatting. Corrected formatting without removing or weakening assertions. Existing tests were untouched. Subsequent final checks below supersede these intermediate failures, retained for traceability.

[H1/P3] Frontend/QA hardening and offline regression - PASSED
What I ran: After Batch-3 approval, added escaped literal E5 label matching, Map-backed G1/G2 counters preserving report JSON, unchanged price-rule extraction and 39 new offline tests. Ran npm run lint (JSON report), npm run test, npm run typecheck:e2e, npm run build, node --check on concurrency.mjs/load-smoke.mjs/qa-counter.mjs, editor diagnostics, git diff --check and a count-only 12-file secret-pattern/environment-value comparison. No .env read, installs/downloads, application traffic, live E2E, service change or Git mutation.
Result: Final normal lint has zero errors/warnings; all 51 unit cases in four files pass (12 existing + 39 new), zero failures/skips. E2E/app typechecks, production build, three runner syntax checks and editor/diff checks pass. Literal punctuation/required-marker matching, prototype-name counter keys/JSON compatibility, reporter boundaries/no raw output and price precision/long-input cases are covered; existing runner ownership/winner/cleanup assertions remain intact.
Result: Production JS is 1,004.98 kB (gzip 304.24 kB), approximately 0.03/0.01 kB above the earlier build; the existing >500 kB chunk warning remains. No production source maps emitted. Only application-source change is extracting the unchanged price predicate; no backend/API/security/config/dependency change in this batch. No backend restart required.
Result: Updated README, ignored remediation plan and this report; added ignored docs/qa/h1-batch3-findings.md with scope, exact commands, classifications and limits. Twelve source/test/README/finding-report files scanned: zero private-key markers, JWT values or exact matches for available approved dev passwords; no values or matching lines printed. Branch remains showcase-app; all earlier working-tree changes preserved, nothing staged/committed/pushed. QA docs and generated artifacts remain gitignored.
Result: No live E5/G1/G2 or database count check was run; isolated helper tests and syntax checks are not runtime/concurrency/load evidence. Batch-2 user-run 101-test full backend build remains latest backend verification; no new backend test, coverage or Java scan is claimed.

[H1] Frontend security rescan after Batch 3 - FAILED
What I ran: npm run lint:security -- --format json --output-file test-results/h1-p3-security.json with existing security rules and max-warnings=0; parsed only metadata/counts and classified remaining findings in docs/qa/h1-batch3-findings.md. No suppressions, rule disables, file ignores, threshold changes or XML exclusions added.
Result: Analyzer completed with zero errors and 61 warnings; exit 1 is the expected strict-gate failure. Baseline 65 -> 61: four plain-object counter-access warnings removed through Map hardening. The dynamic label warning moves to form-label.ts:4; the unchanged price-regex warning moves to productPrice.ts:3. No new warning category/count increase.
Result: Remaining by pattern: detect-unsafe-regex=31 FALSE POSITIVE for the reported exploit (29 controlled DOM locators, one bounded safe reporter parser, one bounded price grammar); detect-object-injection=26 DESIGN CHOICE (allowlisted/own-key reads and bounded array indexes); detect-non-literal-regexp=1 DESIGN CHOICE (escaped literal label construction); detect-non-literal-fs-filename=3 DESIGN CHOICE (fixed module-relative G4 reads). Totals: FALSE POSITIVE=31, DESIGN CHOICE=30, REAL remaining demonstrated by this review=0. Classification is not a suppression or general security guarantee.
Result: H1 overall remains FAILED for 61 current frontend warnings and 28 prior Java findings, which were not rerun in this batch. No live rerun, arbitrary-path access, extra logging or database operation occurred. Proposed next step: separately approve Batch 4 review/hardening and exact narrow dispositions where appropriate; do not automatically apply exclusions or change the gate. Await user approval before further QA items or Git/service actions.

[H1/P4] Remaining Java findings review and proposed narrow dispositions - PASSED
What I ran: With Batch-4 review/proposal approval, re-read AGENTS/project/QA/security instructions, the saved P2/P3 inventories, current affected Java source, POM and security/service/validation test declarations. Inspected installed JDK 25.0.1 Object/Finalizer source offline, checked source for explicit subclass/AOP annotations and reconciled the proposal inventory to 28 findings in 25 rows. No application build, test, analyzer, live HTTP/database traffic, dependency download, service change or Git mutation ran.
Result: Reviewed classifications remain REAL=3 conditional low constructor-hardening patterns, FALSE POSITIVE=4 intentional DI aliases, DESIGN CHOICE=21 framework/input/cookie/dev-fixture hotspots. Finalizer abuse needs hostile in-process subclass code and enabled finalization; no remote exploit or active policy was demonstrated. Source has no explicit subclasses/custom AOP annotations for the two beans, but proxy compatibility is not established. Proposed tests plus proxy-safe hardening; no final modifiers, validation removals or finalizer overrides applied.
Result: Eight exact exclusion candidates are documented only: four prior constructor-and-field EI_EXPOSE_REP2 drafts, two dev-seeder RNG findings in one run-method scope, and two exact Spring Security bean signatures. Seventeen endpoint/cookie/input hotspots remain visible pending stronger regression evidence; three constructor findings stay open. Main security integration suite has no app-test/logout path and no named duplicate-access-cookie test; existing CSRF/role/validation tests remain intact. Proposed additions require separate implementation approval.
Result: Added ignored docs/qa/h1-batch4-review.md with all exact member scopes, evidence/caveats, fix options and three additional commented XML Match proposals; updated ignored remediation-plan status and this report only. No filter file/POM reference/suppression exists from this batch. Exact bytecode match validation is explicitly deferred: the later clean build removed the native analyzer report, so expected filter counts are proposals, not verified exclusions. Diff whitespace passed; Git status stayed unchanged for existing source/config/test work, nothing staged/committed/pushed.
Result: H1 overall remains FAILED: prior Java=28 and current P3 frontend=61, neither rerun here. Latest backend full result remains the user-run 101 passing tests, not new P4 verification. QA docs are still gitignored; no restart required. Request separate approval for focused regression additions and proxy-safe constructor hardening, a shown diff before verification and an unfiltered Java rescan; all exclusions remain a separate approval decision. No unrelated QA item was started.

[H1/P4] Initial isolated-context regression setup - FAILED
What I ran: After separate implementation approval and showing the two-line production finality diff/new-test summary, ran the nine-suite focused offline Maven command using cached dependencies. Added three new test files; no existing test was edited.
Result: First run had 99 cases, zero assertion failures and one setup error: the new context used the immutable shared ApplicationConversionService, which Spring Security needs to extend. Changed only the fixture to a mutable service and installed Spring 7's nondeprecated message-converter builder hook. A subsequent 82-case matrix run had 14 failures: eleven missing Spring Data MVC/static fallback fixture effects, corrected in test-only infrastructure, and three real CSRF rejection failures retained below.
Result: No production validation/filter contract was changed to correct fixture setup. Added valid qa-only mock request bodies so the three CSRF cases demonstrate authorization reaching persistence rather than merely failing body parsing; expected 403 and no-service-call assertions remain. Marked the fixture @TestConfiguration to prevent component-scan leakage into other Boot tests and reran. Intermediate failures remain documented; final outcome follows.

[H1/P4] Constructor hardening and focused security regressions - FAILED
What I ran: Applied only final modifiers to AuthService/LoginRateLimiter; added SecurityComponentConstructionTest, CookieSecurityContractTest and SecurityAccessMatrixTest. After the shown diff and test-only fixture corrections, ran timeout 180s ./mvnw -o -B -Dtest=SecurityComponentConstructionTest,CookieSecurityContractTest,SecurityAccessMatrixTest,LoginRateLimiterTest,SecurityConfigurationTest,ApiExceptionHandlerContractTest,LogSanitizerTest,ProductServiceTest,ProductRequestValidationTest test. Inspected cached Spring Security bytecode read-only, checked new-test editor diagnostics/Git whitespace and performed a count-only five-file secret-pattern/environment-value comparison.
Result: Final run: 180 cases in nine suites, 177 passed, three failures, zero errors/skips; 127 new cases, all 53 selected existing regressions pass. All 64 access-matrix cases pass, including signed roleless JWT, USER write denial, authenticated stats/me/logout, anonymous/default-deny routes and non-dev docs. Constructor boundaries/finality, direct cookie/CSRF cases, JWT rejection, logout flags, repeated/unknown parameters, repeated sort and isolated dev-docs chain tests pass. Current test/dev contexts initialize with advisor auto-proxying; final components remain unproxied and constructor-injected. This is not a full Boot-context/proxy guarantee for future aspects.
Result: The three retained failures expose pre-existing empty-CSRF-pair acceptance: authenticated ADMIN requests with both CSRF values empty reach mocked POST/PUT/DELETE and return 201/200/204 instead of 403. Root cause is CookieCsrfHeaderFilter.java:40 accepting two equal empty strings, combined with Spring's resource-server CSRF exclusion for requests recognized by the configured cookie bearer converter. Cached framework bytecode confirms the matcher path. Real DB writes never occur; this proves an invariant violation, not a complete browser cross-origin exploit.
Result: New-test diagnostics and diff whitespace pass; five source/test files have zero private-key markers, JWT literals or exact matches for available approved dev passwords. An IDE nullness warning on the unchanged GrantedAuthority method reference remains; javac compilation passes. No .env read, real credential use/output, network/download/install, live HTTP/database/service change, restart, suppression or Git mutation. Existing test assertions and all prior dirty work are preserved. Full clean verify, new full coverage and live verification are not claimed; do not treat the historical 101-test P2 build as current green status.
Result: Created ignored docs/qa/h1-batch4-implementation.md and updated the ignored review/plan/report with exact results, caveats and approval request. README/SECURITY.md remain unchanged in this batch pending documentation approval. Proposed next step (NOT APPLIED): reject null/blank CSRF values before constant-time comparison, add empty/whitespace-pair regressions, rerun focused tests/analyzer and document the cookie-bearer CSRF exception in SECURITY.md plus a short README test/proxy note if approved. Stop for approval; keep all three failing assertions and do not merge this failing revision.

[H1] Unfiltered Java rescan after Batch 4 hardening - FAILED
What I ran: timeout 240s ./mvnw -o -B -Pstatic-analysis -DskipTests compile spotbugs:check, preserving Max effort/Low threshold and strict failure settings. Parsed native XML metadata/counts and compared with saved P2 inventory; no filter file, suppressing annotation or POM exclusion reference added.
Result: Analysis completed with 25 findings, zero analysis errors/missing classes, exit 1 for the strict gate. All three CT_CONSTRUCTOR_THROW findings disappeared through actual non-subclassability; sequence 52 -> 30 -> 28 -> 25, other pattern counts unchanged and no new pattern. Remaining: EI_EXPOSE_REP2=4 FALSE POSITIVE (intentional DI); SPRING_ENDPOINT=11, COOKIE_USAGE=4, PREDICTABLE_RANDOM=2, SERVLET_PARAMETER=1, SERVLET_HEADER=1 and THROWS_METHOD_THROWS_CLAUSE_BASIC_EXCEPTION=2 DESIGN CHOICE.
Result: Scanner classification totals are FALSE POSITIVE=4 and DESIGN CHOICE=21. Separately, new QA-B4-CSRF-EMPTY is a REAL functional validation defect, not a dedicated scanner report; related cookie/header hotspots are not security-cleared by their mechanism classification. H1 remains FAILED for this regression, 25 current Java findings and the prior 61 frontend warnings (not rerun). All narrow exclusion drafts remain unapproved/unapplied. Await approval of the CSRF correction/tests/documentation before further fixes, QA items, restarts or Git actions.

[H1/P4] Approved CSRF correction, regressions and documentation - PASSED
What I ran: After explicit approval, read project/QA/security instructions and checked Git status. Added null/blank guards to CookieCsrfHeaderFilter before the existing constant-time comparison; extended direct/full-chain tests without removing any assertion; updated approved README/SECURITY documentation. Showed the production/test/doc diff before verification, then ran timeout 180s ./mvnw -o -B -Dtest=SecurityComponentConstructionTest,CookieSecurityContractTest,SecurityAccessMatrixTest,LoginRateLimiterTest,SecurityConfigurationTest,ApiExceptionHandlerContractTest,LogSanitizerTest,ProductServiceTest,ProductRequestValidationTest test using cached dependencies only.
Result: BUILD SUCCESS: 201 tests across nine suites, zero failures/errors/skips, completed 2026-11-07 14:57:21 +05:30 in 13.249 seconds. Includes 11 constructor cases, 46 direct cookie/CSRF cases, 91 isolated real-chain cases and all 53 selected pre-P4 regressions. All 64 access-matrix cases pass. The three previously failing empty-pair cases now return 403 before any product-service call; 21 added direct/full-chain cases cover empty/space/tab/Unicode-blank pairs across POST/PUT/DELETE.
Result: Null/blank inputs are rejected before MessageDigest.isEqual; values are neither trimmed nor normalized. Valid matching requests, duplicate/missing/mismatched rejection, safe-method behavior, JWT/role handling and exact ProblemDetail contracts remain intact. Full-chain blank cases also assert 403 title/type/content type. Isolated servlet tests use mocked persistence and in-memory ephemeral material; no real credentials, socket, app or MongoDB operation. These cases do not establish HTTP parser behavior for every whitespace value or universal browser exploit resistance.
Result: SECURITY.md now explains nonblank double-submit validation and why recognized cookie-bearer requests rely on the custom filter rather than a second framework CSRF check. README documents the isolated command/limits and final-class proxy caveat. Updated ignored implementation note and remediation status, preserving historical failures. New-test/filter editor checks and Git whitespace pass; five changed source/test/docs files have zero private-key markers, JWT literals or exact matches for available approved dev passwords, with no values/lines printed. No .env read, new logging, dependency/config change, installs/downloads, service restart, suppression or Git mutation; prior work remains preserved and unstaged.
Result: QA-B4-CSRF-EMPTY is resolved in focused tests; full clean verify and new full coverage remain user-owned/pending. Expected full count=249, not yet verified. No live/API/browser rerun or DB count check is claimed; no data writes occurred. User may now run ./mvnw clean verify with the dedicated exported MONGODB_TEST_URI and paste sanitized summary. Build/testing requires no backend restart; a user-owned restart is needed before later live verification of the changed filter. Await that full-build result before unrelated QA or exclusion decisions.

[H1] Unfiltered Java rescan after approved CSRF correction - FAILED
What I ran: timeout 240s ./mvnw -o -B -Pstatic-analysis -DskipTests compile spotbugs:check after focused tests passed. Kept Max effort/Low threshold, strict gate and no filters/suppressions. Parsed native findings and aggregate Surefire counts only; no request/cookie/token/log bodies printed.
Result: Analysis completed with 25 findings, zero errors/missing classes; strict gate exits 1. Counts unchanged from the previous P4 scan: EI_EXPOSE_REP2=4 FALSE POSITIVE for intentional DI; SPRING_ENDPOINT=11, COOKIE_USAGE=4, PREDICTABLE_RANDOM=2, SERVLET_PARAMETER=1, SERVLET_HEADER=1 and THROWS_METHOD_THROWS_CLAUSE_BASIC_EXCEPTION=2 DESIGN CHOICE. No new pattern, no exclusion applied; three constructor reports remain absent. Relevant cookie source line numbers shifted by the added guard/comment.
Result: Remaining scanner dispositions total FALSE POSITIVE=4 and DESIGN CHOICE=21; the independently detected functional empty-CSRF defect is now fixed and regression-tested. Those classifications are not a blanket security clearance or a green analyzer gate. H1 remains FAILED for 25 Java findings and the prior 61 frontend warnings, which were not rerun in this backend change. Full clean verify is pending and all exclusion drafts still need separate approval. No unrelated checklist item, service or Git action was started.

[H1/P4] Full backend verification (user-executed, locally corroborated) - PASSED
What I ran: The user executed ./mvnw clean verify and provided sanitized build output. The agent read aggregate local Surefire suite attributes/root JaCoCo counters, checked packaged-JAR presence and Git status/whitespace, and updated only pre-approved ignored QA status documents. No build/test/analyzer was executed by the agent for this confirmation.
Result: Local reports corroborate 249 tests in 15 suites, zero failures/errors/skips, including all 148 current P4 cases and the previous 101 full-suite cases. Supplied output confirms JAR packaging/repackage and JaCoCo reporting: BUILD SUCCESS, 29.479 seconds, finished 2026-11-07 15:02:08 +05:30; packaged JAR exists. The three prior empty-CSRF regressions remain resolved without weakened assertions.
Result: Current full coverage is 561 covered/111 missed/672 total lines (83.48%) and 197 covered/69 missed/266 total branches (74.06%); supplied report analyzed 35 classes. Coverage XML mtime 2026-11-07T09:32:08.221Z matches build completion. These replace pre-P4 coverage figures for the current revision; no coverage gate or exclusion was changed.
Result: Full clean verify does not activate the opt-in static-analysis profile; it removed the native SpotBugs report. Last completed Java gate remains FAILED for 25 findings, frontend remains at the prior 61 warnings. No analyzer rerun or current green H1 gate is implied. All exclusion drafts remain proposals requiring separate approval; no live-runtime verification or restart occurred.
Result: Updated ignored implementation handoff, remediation status and this report only. No source/config/test changes, suppression, .env/credential access, network/download, app/database operation, service or Git mutation. Existing dirty work remains preserved/unstaged. Next proposed approval: prepare final exact-scope dispositions and verification plan for remaining H1 findings, without applying exclusions; do not start unrelated QA or Git/service actions merely because the full build passed.

[H1] Final exact-scope disposition proposal and verification plan (documentation only) - PASSED
What I ran: With explicit proposal-only approval, read project/QA/security instructions, saved Java/P3 findings, installed ESLint security rule implementations and relevant current source. Reconciled original Java/frontend IDs, inspected exact source signatures/spans, captured SHA-256 for 26 referenced source files, and checked documentation counts/fingerprint drift/Git status and whitespace. No scanner, test, build, fixture, live runner or service was executed.
Result: Created ignored docs/qa/h1-final-dispositions.md with 22 draft exact class/member/pattern XML Match elements covering the last 25 Java reports (four also require injected field), and all 61 frontend rule/file/span candidates across 55 statement anchors. Same-line warnings keep distinct columns/entries; F13/F14/F38/F39 remain fixed/absent, F43/F65 moved helpers retain original IDs. Group totals: 33 FALSE POSITIVE and 53 DESIGN CHOICE across 86 remaining reports. These are conditional review proposals, not applied exclusions or security guarantees.
Result: Proposed preserving raw Maven/ESLint commands and strict settings unchanged, with separately approved opt-in reviewed gates. Acceptance requires fresh raw reconciliation, exact per-entry identity/count, source/control-input fingerprint validation, stale/unused/overlap rejection and positive/mutation controls. No file/package-wide rule off, broad category match, automatic baseline regeneration or masking tool failures. All 26 source fingerprints matched at document consistency check; native Java match behavior remains unverified because the full clean build removed native XML. No fresh scan is claimed.
Result: Verification plan explicitly requires missing offline seeder profile/determinism and G4 canonicalizer own-key evidence before acceptance, installed-analyzer positive fixtures, changed-source/inside-scope mutation guard failures, unchanged functional assertions, frontend checks and user-owned full verify with the dedicated test URI. It prohibits importing live G1–G4 runners or executing intentionally unsafe fixture code. Recommended next approval is supporting evidence tests/guards with exclusions disabled; activating the exact XML/manifest/reviewed policy requires a second explicit approval.
Result: Updated only the ignored final proposal, remediation-plan current handoff and this pre-approved report. No XML filter, profile, manifest, inline suppression, reviewed wrapper, test/fixture, dependency or production code was created/modified; existing dirty work preserved. No .env/environment-secret/log/DB contents read, credentials/tokens printed, network/download, app/database traffic, service/restart or Git mutation. Documentation remains gitignored; normal staging will not include it. H1 stays FAILED on the last raw 25 Java/61 frontend gates; latest full backend verification remains PASSED at 249 tests, not rerun in this review.

[H1] Supporting evidence, positive controls and inactive review guards - PASSED
What I ran: Approved supporting-stage implementation/review with diff summaries before verification; focused offline Maven tests, frontend lint/unit/typecheck/build, runner/helper syntax and whitespace checks; isolated inert Java fixture compilation/SpotBugs and hardened XML verifier/tests. Updated docs/qa/h1-supporting-verification.md and remediation status. No exclusions/acceptance wiring or fresh raw application scans.
Result: 217 focused backend tests pass (16 new mock-only seeder cases); frontend lint/typechecks/build and all 173 unit cases pass (122 new: 94 candidate guards, 24 installed ESLint controls, four canonicalizer cases). Initial frontend lint failed on three new test call-layout errors; corrected formatting only, preserving assertions. Sandbox stream-fd denial was resolved by offline escalated execution, not installs. JS remains 1,004.98 kB/gzip 304.24 kB with the existing large-chunk warning, zero emitted production source maps.
Result: Isolated raw fixture scan intentionally exits 1 for ten findings, with zero analyzer errors/missing classes. All eight required Java patterns detected; two extra DMI_RANDOM_USED_ONLY_ONCE findings retained. Native fixture verifier passes (missing=0, controls=0); five parser/verifier test groups pass. Initial fixture option/path/cookie-detector assumptions were corrected in fixture-only files after installed-bytecode inspection. Fixture classes never execute. Full limitations, commands and historical attempts are in the supporting note.
Result: Pure candidate guard rejects supplied-data schema/identity/count/overlap/drift/report-health discrepancies, retains every raw finding/exit and always returns exclusionsActive=false. It does not independently prove report provenance, completeness, AST identity or evidence validity; no production native adapter/manifest/gate was activated. Extracting G4's unchanged canonicalizer makes earlier proposal locations/fingerprints stale; no hashes/counts silently refreshed. H1 overall remains FAILED on last raw gates Java=25/frontend=61; no current raw counts or full clean-build/coverage update is claimed. Expected user-owned full application test count is 265, pending dedicated test-URI verification.
Result: No .env/real credential/raw runtime log access, package download, app/database traffic, service/restart or Git mutation. Existing dirty work preserved and unstaged; generated fixture/app outputs and QA docs remain ignored. No application runtime behavior changed by this supporting stage; only the QA runner's identical canonicalizer moved to a tested helper. Next approval requested: fresh unfiltered Java/frontend H1 inventories and exact candidate reconciliation, with exclusions still disabled. README/SECURITY additions beyond the earlier approved batches were not made; QA reporting was already approved.

[H1] Supporting-stage final editor and backend confirmation - PASSED
What I ran: Focused editor diagnostics, replaced three new seeder-helper method references with explicit null-checked lambdas, reran the identical offline ten-suite Maven command, and checked Git whitespace/ignored outputs.
Result: No assertions removed or suppressions introduced; focused editor diagnostics clear. Backend rerun: 217 tests, zero failures/errors/skips, BUILD SUCCESS in 13.908 seconds, finished 2026-11-07 18:17:38 +05:30. Prior frontend 173-case/build and fixture/verifier results above remain unchanged. No new full verify, coverage report, raw application scan, live data/service/Git action; next step remains separately approved raw inventory reconciliation with exclusions disabled.

[H1] Supporting-stage saved-evidence confirmation - PASSED
What I ran: Read-only reconciliation of the completed supporting handoff, aggregate Surefire attributes, Vitest result cache, isolated Java fixture XML/summary, built asset sizes, branch/status and Git whitespace. No test/build/analyzer was rerun; appended this pre-approved report entry only.
Result: Current focused Surefire artifacts confirm 217 tests across ten suites, zero failures/errors/skips. Vitest cache confirms all seven recorded test files passed; the completed handoff records 173 cases and passing lint/typechecks/build. The cache alone does not establish case counts or a new run.
Result: Standalone Maven fixture XML retains ten findings across nine patterns with zero analyzer errors/missing classes; the separate CLI fixture summary records all eight candidate identities observed and retains nine findings. These are different isolated fixture sets, not contradictory application scan totals. Built JavaScript is 1,004,980 bytes with zero production source maps.
Result: Previous status saying supporting reruns were pending was outdated; the saved completion entries already recorded their success. H1 overall remains FAILED on the last raw application gates (25 Java findings, 61 frontend warnings), not freshly rescanned. No exclusions activated, full clean verify/coverage update claimed, secret access, live traffic, service restart, download or Git mutation. Next step requires separate approval for fresh unfiltered Java/frontend inventories and exact candidate reconciliation, with exclusions still disabled; H2/H3 have not started.


[H1] Fresh unfiltered static-analysis reconciliation - FAILED
What I ran: timeout 240s ./mvnw -o -B -Pstatic-analysis -DskipTests compile spotbugs:check; timeout 180s npm run lint:security -- --format json --output-file ../docs/qa/h1-frontend-raw-20261107.json; read-only exact Java identity/count, frontend rule/span and source-fingerprint comparison with the existing proposal. Recorded details in docs/qa/h1-raw-reconciliation-20261107.md. No fixes or exclusions applied.
Result: Java strict gate exits 1 with 25 findings, zero analysis errors/missing classes. All 22 proposed exact identities match the expected 25 reports; no unmatched, overlapping or excess identity membership. Pattern counts remain EI_EXPOSE_REP2=4 FALSE POSITIVE; SPRING_ENDPOINT=11, COOKIE_USAGE=4, PREDICTABLE_RANDOM=2, SERVLET_PARAMETER=1, SERVLET_HEADER=1 and THROWS_METHOD_THROWS_CLAUSE_BASIC_EXCEPTION=2 DESIGN CHOICE. The plugin's total_classes=0 metadata cannot prove full analyzed-class coverage; native report completeness/provenance verification remains a future gate prerequisite.
Result: Frontend strict gate exits 1 with 61 warnings, zero errors/fatal errors. 57 proposal entries match exact coordinates; F54 moved to canonical.mjs:5 and F55/F56/F57 shifted to restart-idempotence.mjs:68/78/79. All four relocations are explained by the approved helper extraction; no unexplained additions. Pattern totals remain unsafe-regex=31 FALSE POSITIVE; object-injection=26, dynamic-fs=3 and dynamic-regexp=1 DESIGN CHOICE. Existing non-security react-refresh directive suppresses one diagnostic, disclosed in the raw JSON; no security suppression or new directive introduced. Final escalated offline frontend rerun avoided initial sandbox stream-fd warnings.
Result: 25 of 26 old source hashes still match; only the extracted runner changed. The old proposal was not rewritten, refreshed or activated. Current helper/runner/control hashes are evidence-only in the new note. No current manifest, native acceptance adapter, source/config/test change, package download, secret access, app/database traffic, service or Git mutation. Tracked worktree remains clean on showcase-app; raw JSON/QA notes and generated outputs are ignored.
Result: H1 remains FAILED because raw strict gates reject the explained but unapplied findings; successful reconciliation is not a raw pass or acceptance approval. Proposed next step: approved documentation refresh for four moved entries, plus trusted exact-match reviewed-gate preparation with raw gates preserved and diff shown before any activation. No H2/H3 run or full build/coverage update is claimed. Ask approval before this next H1 step or proceeding to another checklist item.


[H1] Inactive reviewed-gate adapter preparation - PASSED
What I ran: Shown component diff summaries before verification; synthetic input-collector/frontend-native/Java XML parser tests, existing pure-guard regressions, full frontend lint/unit/typecheck/build, explicit TypeScript declaration check, editor/Git whitespace checks, proposal hash/span consistency and read-only saved-XML normalization. Documented in docs/qa/h1-reviewed-gate-preparation.md and refreshed the approved documentation-only F54–F57 entries/source provenance.
Result: Python parser: 41 tests pass. Frontend: 132 focused adapter/input/guard cases and all 211 unit cases in nine files pass; normal lint, E2E typecheck, declaration check and production build pass. A targeted lint command selected an unsupported declaration extension; checked it with TypeScript instead, adding TypeScript 6's required --ignoreConfig flag after TS5112. No configuration/assertion/rule weakened. JavaScript remains 1,004,980 bytes/gzip 304.24 kB, existing large-chunk warning, zero production maps.
Result: Prepared seven new inactive tooling/test files: bounded fixed-scope source/control discovery, native frontend diagnostic/AST normalization with lossless blockers, pure native Java XML/signature/coverage normalization, declarations and tests. Refreshed four explicit moved frontend entries without changing IDs/counts/rationale; all 27 candidate source hashes match. No real manifest, filter XML, npm/Maven wiring, acceptance policy or exclusion activated. Authentic execution provenance, full runtime inventories, Java source/member binding and valid evidence remain future gate prerequisites; preparation is not a working or green acceptance gate.
Result: Cached bytecode identifies the class-statistics reporting defect: Maven adds HTML before XML, BugReportDispatcher.getProjectStats returns the first reporter's statistics object, and findings dispatch to both. Saved XML normalization against 38 compiled class identities correctly blocks EMPTY_COVERAGE while retaining all 25 findings and raw exit 1. Proposed XML-only reporting correction is not applied or verified by a new scan. Existing non-security react-refresh suppression also remains a disclosed strict frontend adapter blocker; it was neither silently accepted nor removed.
Result: H1 overall remains FAILED on historical raw 25 Java/61 frontend gates; new preparation files have not been security-rescanned or auto-added to exceptions. No new Maven/full-build/coverage or live-runtime pass is claimed. Production source/configuration and raw scanner settings remain untouched; seven new reusable files remain untracked, pre-approved QA docs/build outputs ignored. No .env/real credential/log body access, network/install, app/DB traffic, service restart or Git mutation. Next approval requested: minimal XML-only reporting correction and fresh unfiltered H1 rescans, with exclusions still disabled; no H2/H3 started.

[H1] Static analysis - FAILED
What I ran: `./mvnw -Pstatic-analysis verify` from `backend/springreactdemo/` and `npm run lint:security` from `frontend/`; Maven was allowed to download the uncached SpotBugs/FindSecBugs plugins. No application, frontend, or MongoDB service was started, stopped, or restarted.
Result: Frontend ESLint completed with 0 errors and 61 security warnings, then failed because `--max-warnings 0` is configured. Maven did not reach the SpotBugs/FindSecBugs phase: 265 tests produced 21 application-context errors because the test MongoDB connection string was invalid; build failed during Surefire. SpotBugs/FindSecBugs findings were therefore not produced. No production code was changed.
Likely cause / proposed fix: Resolve the test-profile MongoDB URI/environment setup, then rerun the Maven profile. Triage or explicitly configure the 61 frontend security warnings—especially unsafe-regex, object-injection, and non-literal filesystem/regex findings—before enforcing zero warnings. No fixes were applied.

[H1] Static analysis rerun - FAILED
What I ran: Checked only whether `MONGODB_TEST_URI` was exported, ran `./mvnw -o -Pstatic-analysis verify` from `backend/springreactdemo/`, and ran `npm run lint:security` from `frontend/`. No application, frontend, or MongoDB service was started, stopped, or restarted.
Result: `MONGODB_TEST_URI` was not exported. The offline Maven wrapper could not start because its Maven 3.10.0 distribution was not cached, so backend tests and SpotBugs/FindSecBugs did not run. Frontend ESLint again found 61 warnings and failed the zero-warning gate.
Likely cause / proposed fix: Provide a valid exported `MONGODB_TEST_URI` and allow the Maven wrapper/plugin downloads when explicitly approved, then rerun. Resolve or narrowly justify the 61 frontend security warnings before expecting H1 to pass. No fixes were applied.


[H1] XML-only reporting correction and raw rescans - FAILED
What I ran: Changed only static-analysis htmlOutput from true to false in backend/springreactdemo/pom.xml and showed the one-line diff; ran timeout 240s ./mvnw -o -B -Pstatic-analysis -DskipTests compile spotbugs:check and timeout 180s npm run lint:security -- --format json --output-file ../docs/qa/h1-frontend-xmlonly-rescan-20261107.json. Checked fresh native XML with the tested adapter against all compiled class identities and compared exact Java/front-end findings with previous inventories. Updated docs/qa/h1-xmlonly-rescan-20261107.md and the candidate proposal's status note, without adding candidates.
Result: Reporting correction PASSED: XML now contains all 38/38 compiled class identities, zero missing/unexpected classes and zero analysis errors/missing classes. Native adapter is ready/healthy with no issues and preserves raw exit 1 plus all 25 findings. Java still has the same 25 findings, exactly matching all 22 existing proposed scopes/counts; strict gate remains FAILED. The prior simultaneous HTML/XML first-reporter statistics defect is resolved, not hidden or bypassed.
Result: Frontend strict gate FAILED with 85 warnings, zero errors/fatal errors across 49 files. All 61 previous diagnostics remain at the same coordinates; 24 additions are exclusively in new review tooling/tests: 15 non-literal filesystem path, eight object-index, one regex warning. Full totals: unsafe-regex=32, object-injection=34, dynamic-fs=18, dynamic-regexp=1. Initial candidate triage is one FALSE POSITIVE and 23 DESIGN CHOICE for these additions, not acceptance or blanket security clearance; exact source locations are documented and no exception entries expanded. Existing one non-security react-refresh suppression remains disclosed; no security suppressions introduced.
Result: POM/editor/whitespace checks pass. The only tracked change is the approved reporting line; previous untracked preparation files are preserved and unstaged. No production behavior, API, scanner effort/threshold/failure setting or test assertion changed. No .env, credential/token/cookie value or runtime-log body accessed, package download/network, tests/full verify/coverage update, app/DB traffic, service restart or Git mutation. Test URI is not required for the approved tests-skipped scanner command; unrelated full-verify attempts do not describe this scan. H1 overall remains FAILED on raw findings; no exclusions/manifest/reviewed gate activated.
Likely cause / proposed fix: Strict raw gates reject existing candidate findings and new tooling diagnostics, rather than failing on XML coverage now. Seek approval for focused review of the 24 additions and small-fix/exact-disposition proposals, plus README's now-outdated XML/HTML reporting wording. Do not change code, expand accepted scopes, activate exclusions, rerun unrelated QA or start H2/H3 without approval. No backend restart required.


[H1] Tooling-warning review and README correction - PASSED
What I ran: Read-only inspection of all 24 new diagnostic locations and their source/test trust boundaries; compared the four current source files to their saved raw-report text and hashes; corrected the approved README reporting paragraph; checked Git status/diff/whitespace. Recorded exact per-diagnostic rationale and proposed fixes in docs/qa/h1-tooling-warning-review.md. No tests, builds or scanners executed.
Result: All 24 native warnings reviewed: zero confirmed REAL vulnerabilities among those diagnostics, one FALSE POSITIVE (version regex) and 23 DESIGN CHOICE (15 filesystem paths, eight fixed-key/AST/test indexing). All four sources match saved native report source text. These are review classifications only, not accepted exceptions or security guarantees; no candidate expansion, baseline refresh, suppression or rule disable applied.
Result: Additional manual G01 finding (MEDIUM, real tooling robustness gap): collector maxFiles counts only selected reads, with no independent directory depth/visited-entry bounds; readdirSync allocates an entire directory before those checks. A deep/large local checkout can exhaust QA tooling resources. This is source-derived, not a stress reproducer or production API exploit. Proposed targeted depth/entry/incremental-enumeration limits and regression tests are not applied. G02 (LOW, defense in depth): propose a 1–128 version-string bound and malformed/boundary/long-value tests while preserving existing grammar; not a demonstrated ReDoS.
Result: README now points to native target/spotbugsXml.xml for findings/class statistics, explains XML-only output for the pinned reporter combination and warns that prior HTML may be stale. No other README section or SECURITY.md changed. Documentation diff/whitespace passes; existing POM fix and seven untracked preparation files preserved. No implementation/test edits, secret/.env/runtime-log access, network/install, app/DB traffic, service/restart or Git mutation.
Result: H1 overall remains FAILED on the last raw 25 Java/85 frontend gates; no reviewed policy/gate activated or current functional/coverage pass claimed. Existing non-security react-refresh suppression remains a strict adapter blocker. Next approval requested only for G01/G02 collector hardening, tests, associated QA docs and offline focused/unit/lint/typecheck/build/security verification, with diff before verification and exclusions still disabled. No new gate infrastructure, production behavior change or H2/H3 action proposed; no backend restart needed.


[H1] G01/G02 collector hardening - PASSED
What I ran: Implemented approved fixed traversal/version limits in review-inputs.mjs and appended regression tests in review-inputs.test.mjs; showed the diff summary before focused tests. Ran focused Vitest, full npm lint/test/typecheck:e2e/build and unfiltered lint:security, plus metadata-only real-checkout collector smoke, original-test preservation, editor/Git whitespace checks. Documented docs/qa/h1-collector-hardening.md and completion/status notes without expanding accepted candidates.
Result: G01 resolved: depth 64 succeeds and 65 blocks; global 10,000 entries (including empty directories/nonmatching files) succeed and 10,001 blocks. Incremental opendirSync(bufferSize=1) bounds listing allocation before sorting; directory handles close in finally. Real call-through spies confirm 69 handles closed on success and budget failure, and cleanup after injected read errors. No partial inventory escapes; budgets reset per call. G02 resolved: existing version grammar preserved, all four package names accept length 128 and reject 129; malformed/wrong-type/very-long inputs reject. No caller-adjustable limits or new gate infrastructure.
Result: All 15 original test bodies remain verbatim; 23 cases added. Focused collector: 38 pass. Full frontend: 234 pass in nine files. Normal lint, E2E typecheck, application build and editor/whitespace pass. Real-project collector returns 84 sources/11 controls/zero hidden inputs without printing content. Bundle unchanged at 1,004,980 JS bytes/gzip 304.24 kB, zero maps, existing large-chunk warning. No backend/Python tests, full verify/coverage or Java scan rerun; previous Java 25 findings/38-class coverage remains historical.
Result: Raw frontend security gate remains FAILED, exit 1: 89 warnings, zero errors/fatal errors across 49 files. Pattern counts unsafe-regex=32, object-injection=34, nonliteral-fs=22, nonliteral-regexp=1. Outside the two changed files all diagnostic coordinates remain unchanged, including original61. Removed full-directory API warning and five new synthetic-fixture FS calls produce net +4, not a new application issue. Detector does not flag opendirSync here; that coverage limitation is disclosed, not treated as safety proof. No suppression, rule/threshold change, policy activation or automatic acceptance/hash refresh.
Result: Only approved collector/tool tests and QA documentation changed in this stage; previous README/POM edits and unrelated untracked files preserved. Generated temporary fixture trees cleaned; no project/DB records deleted. No .env/credential/token/cookie/runtime-log access, download/network, app/DB traffic, service/restart or Git mutation. Targeted defects PASSED; H1 overall remains FAILED on residual raw findings (last Java25/current frontend89). Next decision is final residual-finding disposition review/acceptance, not further speculative runtime fixes or extra gate scaffolding. Ask approval before that decision, exclusions/activation, unrelated code or H2/H3. No backend restart required.

[H1] Final residual-finding disposition review - PASSED
What I ran: Documentation-only reconciliation of saved Java/frontend reports, current relevant sources, original source pins and exact finding identities; read-only saved-XML parsing, packet row/link checks and Git status/whitespace checks. No tests, builds or scanners rerun. Created docs/qa/h1-final-manual-disposition.md.
Result: All 114 reports accounted for with unique IDs: Java 25 (four FALSE POSITIVE, 21 DESIGN CHOICE); frontend 89 (32 FALSE POSITIVE, 57 DESIGN CHOICE). Total 36 FALSE POSITIVE, 78 DESIGN CHOICE; no confirmed REAL issue remains among these reviewed reports, not a universal security guarantee. G01/G02 remediation evidence remains intact.
Result: Saved Java evidence matches 38 compiled class identities and all 22 expected scopes/counts, with zero adapter issues or unknown/ambiguous findings. All 22 warning-bearing frontend sources match saved report text; all 27 original source pins match. Packet has 25 Java and 89 frontend rows, 114 unique IDs and no missing local link targets. Whitespace check passes. These consistency checks do not authenticate invocation provenance or constitute fresh scans.
Result: Raw gates remain FAILED (Java 25/frontend 89); H1 under the existing raw-gate criterion remains FAILED. No exclusions, accepted manifest or automated reviewed gate activated. Manual acceptance is PENDING; automated provenance/source-binding/evidence prerequisites and the existing non-security react-refresh adapter blocker remain disclosed. Current successful full backend clean verify remains user-owned/pending; no coverage update claimed.
Result: Only the final QA packet and this pre-approved summary written; prior tracked/untracked work preserved on showcase-app. No secret/.env/runtime-log access, live traffic/data changes, network/download/install, service/restart or Git mutation. No backend restart required. H2/H3 not started.
Next decision: Approve recording these specific snapshot dispositions as manual QA acceptance, keeping raw gates FAILED and exclusions disabled (yes / skip / stop). This does not authorize code changes, automated gate activation, future findings or H2 execution.

[H1] Manual disposition acceptance record - PASSED
What I ran: Recorded the user's explicit yes approving manual QA acceptance in docs/qa/h1-final-manual-disposition.md and this report; documentation/status/whitespace checks only. No tests or scanners rerun.
Result: Acceptance covers the existing 114 specific reports only: 36 FALSE POSITIVE and 78 DESIGN CHOICE, with their documented snapshot, evidence limitations and trust boundaries. No future findings or source drift accepted.
Result: Raw gates remain FAILED (25 Java findings, 89 frontend warnings); H1 remains FAILED under the unchanged raw-gate criterion. No exclusions, suppressions, scanner thresholds, executable manifests or automated reviewed gates changed or activated. Current full backend verification remains pending/user-owned.
Result: Only the two QA records updated. Existing working-tree changes preserved; no production/test code, secrets, network, live traffic/data, service/restart, install or Git mutation. No backend restart required. H2/H3 not run.
Next approval: H2 optional OWASP ZAP passive baseline against localhost only. Inspect available tooling first; image pulls/downloads, scanner execution and service changes require applicable separate approval. Run H2? (yes / skip / stop)

[H2] Optional DAST prerequisite check - BLOCKED
What I ran: Read AGENTS.md, project/QA rules and SECURITY.md; checked Git status, scanner executable availability, local Docker context/image inventory, listening sockets for ports 8080/5173 and artifact ignore rules. Initial sandbox socket restrictions required approved read-only escalation. No scanner, HTTP test traffic or download executed.
Result: Docker is available and uses the local Unix socket; DOCKER_HOST and DOCKER_CONTEXT overrides are unset. No zap.sh, zaproxy or zap-baseline.py executable is on PATH, and no ZAP container image is cached locally.
Result: Local sockets listen on 127.0.0.1:5173 and port 8080. This is listener evidence only, not a health check or completed DAST. Existing working-tree changes preserved; QA documentation is gitignored. No secrets, application data, services or Git state changed.
Likely cause / proposed fix: Missing scanner image. Request approval to pull ghcr.io/zaproxy/zaproxy:stable (registry network/download; may take more than five minutes), record its resolved digest, then inspect its supported controls offline and present the exact bounded scan command before execution. No image/container/app/Mongo start or stop is authorized by this prerequisite download request.
Proposed scan scope: Anonymous passive-only checks against http://localhost:5173 and http://localhost:8080, no credentials or authenticated product coverage, no active attack/AJAX spider/form submission or write methods. Enforce exact localhost origin/path scope and prevent external fetching/update checks before running; if installed tooling cannot enforce this, stop and report BLOCKED. Never save raw sessions, response cookie values, credentials or request bodies; persist only sanitized alert metadata/counts in ignored QA reports. No production fixes or H3 action without separate approval.
Next approval: Download the proposed ZAP image only, allowing the potentially longer download, then review its controls and exact execution plan. Run H2 prerequisite download? (yes / skip / stop)

[H2] ZAP prerequisite download - PASSED
What I ran: docker pull ghcr.io/zaproxy/zaproxy:stable, followed by read-only image inspection for digest, image ID, platform, size and version label. Checked local Docker context, Git status and report whitespace. No container or scanner executed.
Result: Pull exited 0. Resolved immutable image: ghcr.io/zaproxy/zaproxy@sha256:9624669db72f54d86c4b46a7064518bd9bf79d8c61a4c31befa9923489f328af. Local image ID: sha256:52ea8d2e5e4d6334337cd9037b297e62b01b36e63e0274417693797420450f32. Platform linux/amd64; Docker-reported size 2,428,484,563 bytes (not network transfer size). OCI version label absent; no application version inferred from the stable tag.
Result: Side effects limited to the approved registry download/local Docker image cache and this pre-approved QA summary. No app/backend/Mongo container started/stopped, no project data or production code changed, no credentials/.env accessed, no Git mutation. Existing working-tree changes preserved. No restart required.
Result: H2 DAST itself remains NOT RUN; this PASSED status covers only the image prerequisite, not a vulnerability assessment. Runtime safety controls/scan coverage still require inspection and approval. H1 raw failures and manual dispositions remain unchanged; H3 not started.
Next approval: Start a temporary digest-pinned, --pull=never, --network=none, read-only container with dropped capabilities and no-new-privileges solely to read bundled ZAP baseline scripts/control definitions (no project mounts, credentials, scanner daemon or app traffic), remove that temporary container afterwards, and present the exact bounded localhost-only scan plan before execution. This inspection does not authorize a live scan or service changes. Run H2 offline tooling inspection? (yes / skip / stop)

[H2] Offline ZAP tooling inspection - PASSED
What I ran: Temporary digest-pinned Docker containers with --pull=never, --network=none, read-only filesystem, dropped capabilities, no-new-privileges and CPU/memory/PID bounds; read bundled baseline/shared/launcher sources and import/export templates/descriptions using sed/ls/unzip. No project mounts, credentials, ZAP daemon, Java execution or app requests. Checked automatic container removal and Git status/whitespace; created docs/qa/h2-passive-plan.md.
Result: Packaged launcher references core 2.17.0; actual runtime/add-on selection remains unexecuted. Stock baseline automatically spiders (including possible path-to-origin widening), requests add-on updates unless -silent is supplied, and can dump raw logs on failure. Default invocation alone is insufficient for the approved strict scope/privacy contract.
Result: Bundled Import/Export 0.22.0 documents HAR recorded-response import with sendRequests=false and maxMessages, enabling a proposed physically network-disabled passive alternative. This is source/template evidence, not a completed import test. No inspection containers remained afterwards; no additional downloads or existing-service changes occurred.
Result: Plan proposes eight fixed anonymous localhost GET captures with no redirects/retries/login/cookies, strict byte/time caps and privacy filtering, followed by import-only passive analysis in network-disabled ZAP; sanitized alert metadata only. Scope limitations explicitly include no crawling, authenticated product bodies, SPA execution or production/TLS coverage. QA-only runner files/tests still require approval; none created or executed this step.
Result: Only the ignored QA plan and this pre-approved summary changed. Existing tracked/untracked work preserved; no .env/secret/runtime-log access, application data changes or Git mutation. H2 DAST remains NOT RUN; H1 raw gates/dispositions unchanged and H3 not started. No backend restart required.
Next approval: Approve the documented bounded import-only alternative, its QA-only helper/tests and finite passive run after showing the implementation diff and exact command. Run H2 bounded import-only assessment? (yes / skip / stop)

[H2] Limited import-only passive assessment - FAILED
What I ran: Approved QA-only runner/tests with diff summary and exact command shown before execution; 39 Node cases, eight Python unittest methods, network-disabled synthetic ZAP positive controls, then env -u NODE_OPTIONS -u NODE_TEST_CONTEXT node docs/qa/h2-passive.mjs. Read the sanitized result only, checked editor/whitespace/Git status and confirmed temporary container removal. Details: docs/qa/h2-passive-results.md.
Result: Completed analysis, exit 2, ZAP 2.17.0 with 62 enabled passive rules; eight fixed anonymous localhost GET responses imported with sendRequests=false, exact URL/status/body membership verified, passive queue/workers finished. Initial synthetic history-count failure was corrected only after native bytecode/runtime evidence distinguished seven empty type-0 ancestors from eight type-15 HAR responses; regressions and final positive control pass. No live requests preceded that validation.
Result: Eight alert instances across four rule IDs, all on frontend / and /login: four MEDIUM (CSP absent x2, anti-clickjacking header absent x2), two LOW (nosniff absent x2), two INFORMATIONAL (Modern Web Application x2), zero HIGH. No alert on the six captured backend responses; this is limited anonymous coverage, not proof of backend or production security. Health/frontend HTTP 200; protected backend routes HTTP 401.
Result: Only ignored QA helpers/tests/plan/results/report and sanitized JSON changed. No credentials/.env/runtime-log reads, authentication, write requests, database mutations, new downloads, production changes, existing-service restart/stop or Git mutation. All owned temporary containers/tmpfs removed; existing work preserved. Product count not independently rechecked in this read-only item. No backend restart required; H1 statuses unchanged, H3 not run.
Likely cause / proposed fix: Vite development HTML lacks CSP, anti-framing and nosniff headers. Approve a focused serving-layer header plan that distinguishes dev/HMR from future production hosting, then implement/test only approved changes and rerun H2. Modern Web Application is a coverage observation, not an exploit. Do not suppress findings or claim production hardening from a dev-only fix.
Next approval: Review the focused frontend-header remediation/documentation plan before deciding on implementation and an H2 rerun (yes / skip / stop). No fixes applied or H3 authorized.

[H2] Focused frontend-header remediation plan - PASSED
What I ran: Read-only review of project/security/QA instructions, saved sanitized H2 findings, frontend Vite/bootstrap/styles/API/test configuration, relevant installed Vite/React/Emotion definitions and repository serving-config inventory. Created docs/qa/h2-header-remediation-plan.md and appended this pre-approved summary; status/whitespace checks only. No tests, app/browser/scanner traffic, external network or service operations.
Result: Missing headers belong to Vite-served HTML, not backend responses. Current React Refresh inline preamble, Emotion runtime styles and existing Google Fonts import require compatibility handling. No production hosting/nginx config was identified; a dev-only fix cannot certify production.
Result: Proposed minimal dev-only CSP/framing/nosniff headers, exact reviewed bootstrap hash (no unsafe JavaScript/fixed nonce), focused tests and short README/SECURITY additions. Inline-style permission is an explicit dev tradeoff that may retain CSP warnings; existing font hosts do not authorize external QA traffic. All browser checks must block third-party requests. No dependency, backend, deployment or production UI change is approved/applied.
Result: H2 assessment remains FAILED on its saved findings. Informational SPA detection stays visible; the runner's current any-alert exit 2 behavior and acceptance criteria remain unchanged. Proposed implementation must warn/confirm Vite restart timing, show diff before verification, verify UI/HMR and rerun the same bounded scan only after readiness. Backend/Mongo restart not needed for the proposed frontend-only work.
Result: Only the ignored plan and QA summary changed in this step; previous tracked/untracked edits preserved. No .env/secret/runtime-log access, data mutation, code/config edit, download, Git mutation or H3 run. No restart required for planning.
Next approval: Approve the documented bounded dev-header/tests/README/SECURITY scope, including dev style/font tradeoffs, and confirm Vite restart ownership/timing before implementation. No fixes or acceptance-criterion changes applied by this planning approval.

[H2] Approved development headers and passive rerun - FAILED
What I ran: Implemented the approved dev-only header helper/Vite integration, ten unit cases, two mocked Chromium header/CSP/HMR tests and README/SECURITY documentation; showed diff/header scope before verification and warned before Vite config save. Final npm lint/test/typecheck:e2e/build, explicit root-test TypeScript check, editor/whitespace checks, readiness GET and the unchanged eight-GET isolated H2 runner completed. Details: docs/qa/h2-header-remediation-results.md.
Result: Implementation checks PASSED: 244 unit cases across ten files, both browser cases, lint/typechecks/build. Actual headers and exact Refresh bootstrap hash verified; unauthorized inline script blocked; Emotion/chart rendering and navigation work; intercepted Fast Refresh update preserves typed synthetic username state without page navigation or app-source edits. Missing-extension warning fixed without suppression; final bundle unchanged at 1,004,980 JS bytes/gzip 304.24 kB, zero source maps, existing large-chunk warning.
Result: All original missing-header instances resolved (10038 CSP, 10020 framing, 10021 nosniff: two each to zero). Rerun completed with eight imported responses, 62 enabled passive rules and no pending work; raw exit 2 retained. Remaining findings: two MEDIUM 10055 style-src unsafe-inline and two INFORMATIONAL 10109 SPA observations, all on frontend / and /login; zero HIGH/LOW. No risk downgrade, suppression, threshold/exit change or automatic manual acceptance.
Result: Only approved frontend/config/tests/README/SECURITY and ignored QA records/results changed; prior POM/unrelated review tooling preserved. Vite readiness 200 after approved config auto-reload; backend/Mongo untouched. Browser API calls mocked, no credentials or real login, third-party traffic blocked, no DB/data writes; product count not rechecked. No direct .env/runtime-log inspection, install/download or Git mutation. All temporary ZAP containers/tmpfs removed; no backend restart required. H1 not rescanned/acceptance not extended to new files; H3 unrun.
Likely cause / proposed next step: Residual medium warnings are the documented dev inline-style allowance for Emotion/MUI/charts; strict nonce/style refactoring requires separate approval and browser verification. SPA detection is informational. Request manual development-only disposition for these specific remaining instances while keeping raw H2 FAILED and production requirements pending, or obtain approval for a separate stricter style-CSP plan. No additional fixes or unchanged rerun applied.
Next approval: Record manual dev-only dispositions for the two style warnings and two informational observations, without changing raw H2 failure/criteria, exclusions or production policy? (yes / skip / stop)

[H2] Manual dev-only disposition acceptance record - PASSED
What I ran: Recorded the user's explicit yes in docs/qa/h2-header-remediation-results.md and this report; read-only membership/hash reconciliation of the saved sanitized rerun plus Git status/whitespace checks. No tests, build, scan or app requests rerun.
Result: Accepted only four exact saved instances: rule 10055 Medium on frontend / and /login as documented dev-only inline-style compatibility; rule 10109 Informational on those same URLs as SPA coverage observations. Snapshot SHA-256 7c1c9b96cf3c210a8359ce5803eb9ac45b0315a3fe9c2e9258346f3baed9fd4c. Membership matches all four unique entries; no future findings/source drift or production exception accepted.
Result: Raw H2 remains FAILED, exit 2; native counts and severities unchanged (two medium, two informational). No code/configuration, exclusions, suppression, thresholds, executable policy, native JSON or checklist acceptance criteria changed. Production hardening remains pending; H1 not rescanned or acceptance expanded.
Result: Only two ignored QA records updated; existing working-tree changes preserved and unstaged. No secrets/.env/runtime-log access, network/download, live traffic/data changes, service/restart or Git mutation. No restart required. H3 not run.
Next approval: H3 docs accuracy review—read-only comparison of documented setup/security/environment-variable requirements with current source/configuration and recorded QA evidence, reading only the placeholder .env.example (never real .env files). Append findings to the pre-approved QA report; do not execute setup commands, change documentation/code, install/download or operate services. Run H3? (yes / skip / stop)

[H3] Documentation accuracy - FAILED
What I ran: Read-only comparison of README.md, SECURITY.md, AGENTS.md, both placeholder environment examples, Maven/npm manifests, Spring/Vite configuration, relevant authentication/product/error-handling source and the recorded QA results. Checked local Markdown file-link targets and reconciled the latest primary A-G checklist results. Did not execute any documented setup, build, test or scanner command.
Result: README onboarding is incomplete and partly obsolete: frontend development requires VITE_BACKEND_PROXY_TARGET, but setup never tells the reader to copy/configure frontend/.env.example. The greeting request/proxy description is no longer the frontend's behavior and does not match the actual proxy/security rules. Backend setup explicitly replaces only the Mongo password, leaving JWT/dev-password placeholder replacement unstated there.
Result: SECURITY.md largely matches source and the recorded C1-C9 evidence for cookies, CSRF, stale-cookie login, role restrictions, throttling, bounded typed queries, version conflicts, hidden Actuator details, dev-only docs and sanitized errors/logging. Its CORS default description omits the configured 127.0.0.1 origin. This is historical evidence reconciliation, not fresh security/runtime verification or a guarantee of current log hygiene.
Result: Environment coverage PASSED: the 11 root-template names and two frontend-template names cover the inspected explicit application/Compose inputs plus database-name composition. No missing application variable was identified. The test profile requires MONGODB_TEST_URI with no default or MONGODB_URI fallback; the example selects a distinct -test database. The example origin allowlist contains both configured dev origins and no wildcard. Container-internal MONGO_INITDB_* names are derived Compose values, not missing caller inputs; frontend template-literal locals are not environment variables. Default seeded usernames are the literal admin/user; optional QA username overrides are not application seeder settings.
Result: All six README local file links resolve. Related drift remains in AGENTS.md's JavaScript-only stack/dependency snapshot and in README's description of a named Mongo health result even though public health hides components. External compatibility/release-document claims were not independently verified; no internet access was used. No fresh product count, coverage, full backend verification or scanner result is claimed.
Result: Only this pre-approved ignored QA report was appended. Existing tracked/untracked changes on showcase-app were preserved. No real .env file, runtime secret, credential environment value or backend log was accessed; no network, live traffic/data mutation, install/download, service/restart, Git mutation or production/documentation fix was performed. No restart required.
Likely cause / proposed fix: Documentation retained skeleton-era setup text while the implementation evolved. Approve focused README/SECURITY corrections; separately include the related AGENTS snapshot refresh if desired. Do not change application behavior, CORS policy, example credentials, scanner criteria or manual dispositions to fix documentation.

Findings, in priority order (paths relative to the repository root):

| ID | Severity | Location | Evidence and proposed correction |
| --- | --- | --- | --- |
| H3-01 | MEDIUM | README.md:16 | Frontend startup omits the required dev proxy setup. frontend/vite.config.ts:7-9 explicitly rejects development startup without VITE_BACKEND_PROXY_TARGET. Document copying frontend/.env.example to its ignored local counterpart, setting the local proxy target, and keeping browser API base configuration separate. No actual local environment file was inspected. |
| H3-02 | MEDIUM | README.md:22 | The README still says the frontend calls /api/app-test and Vite rewrites it to /app-test. frontend/src/api/client.ts:75,123 onwards instead calls auth/products APIs; frontend/vite.config.ts:16 proxies /api without a rewrite; SecurityConfiguration.java:157 denies unmatched paths, consistent with recorded C1. Describe the authenticated product workspace and distinguish VITE_BACKEND_PROXY_TARGET from VITE_API_BASE_URL; do not make /app-test public. |
| H3-03 | MEDIUM | README.md:362 | Backend setup explicitly instructs replacement of only MONGODB_ROOT_PASSWORD, despite the root example also containing JWT_SECRET and both dev-user-password placeholders. SECURITY.md:68 correctly says replace every placeholder. Align the README or link directly to those prerequisites, include secret generation and minimum password requirements without real values, and explain that existing seeded users are not password-rotated by changing environment variables. This finding concerns unsafe/incomplete onboarding instructions, not evidence that real runtime credentials are defaults. |
| H3-04 | LOW | SECURITY.md:44 | Development defaults are documented as localhost only. application-dev.yml:18 and application-test.yml:13 configure localhost and 127.0.0.1, matching final C7. Document both exact origins and that an exported CORS_ALLOWED_ORIGINS replaces the default list; no wildcard or CORS code change needed. |
| H3-05 | LOW | AGENTS.md:42 | Dependency snapshot omits current validation/security/OAuth2/OpenAPI/Datafaker additions, and line 49 still says JavaScript/JSX rather than TypeScript. Refresh the detected stack from manifests/lockfiles and cross-reference the required run/test environment setup. Do not claim current installed runtime versions from historical observations. |
| H3-06 | LOW | README.md:393 | The public /actuator/health response reports aggregate status with component details hidden; it cannot display a named MongoDB component status. Describe the aggregate connectivity/health check accurately while retaining hidden details; do not expose extra Actuator data to satisfy the wording. |

Final checklist scoreboard, using latest recorded primary outcomes rather than counting attempts or supporting/manual-acceptance steps:

| Group | PASSED | FAILED | BLOCKED | SKIPPED |
| --- | ---: | ---: | ---: | ---: |
| A | 5 | 0 | 0 | 0 |
| B | 7 | 0 | 0 | 0 |
| C | 9 | 0 | 0 | 0 |
| D | 4 | 0 | 0 | 0 |
| E | 9 | 0 | 0 | 0 |
| F | 3 | 0 | 0 | 0 |
| G | 4 | 0 | 0 | 0 |
| H | 0 | 3 | 0 | 0 |
| Total | 41 | 3 | 0 | 0 |

Non-passing primary items: H1 raw static-analysis gates remain FAILED (25 Java findings and 89 frontend warnings in the saved assessment; exact-snapshot manual dispositions accepted, not suppressions or passes). H2 raw passive gate remains FAILED (two dev inline-style CSP Medium instances and two SPA Informational observations; exact-snapshot dev-only manual dispositions accepted). H3 FAILED on the documentation discrepancies above. No primary item currently recorded BLOCKED or SKIPPED. A-G successes are historical, not reruns in H3; a successful current full backend verification after the latest H1 changes remains user-owned/pending as recorded in H1, and H1 manual acceptance was not extended to later frontend source changes.
Next approval: Approve focused documentation-only corrections for H3-01 through H3-06 and a read-only H3 recheck? Otherwise specify which findings to address. No fixes, builds, service operations, H1/H2 reruns, scanner suppressions, commits or pushes authorized by this report.

[H3] Documentation accuracy (approved corrections and recheck) - PASSED
What I ran: Applied the six approved documentation-only corrections in README.md, SECURITY.md and AGENTS.md, preserving existing edits. Rechecked against tracked Maven configuration, npm manifest/lockfile, relevant Spring/Vite/authentication source and recorded C1-C9 evidence. Ran a one-shot, read-only Node assertion script, editor diagnostics for the three Markdown files and git diff --check; reviewed the documentation diff and Git status. No documented application/setup command was executed.
Result: H3-01/H3-02 resolved: README now covers non-overwriting frontend example setup, the required proxy target, browser API-base/build-time configuration, authenticated product APIs and the blocked legacy greeting route. H3-03 resolved: backend prerequisites now cover Mongo/JWT/dev-password placeholders, signing-key/password minimums, fixed lowercase seeded usernames and the fact that changing environment passwords does not rotate existing users. No actual secrets or local environment files were read, copied or generated.
Result: H3-04 resolved: SECURITY documents both exact dev origins and environment replacement semantics, while keeping localhost-only QA and rejecting wildcard expansion. H3-05 resolved: AGENTS now identifies TypeScript and current dependencies/tool versions from repository metadata, removes unverified installed-runtime claims and cross-references run/test prerequisites. H3-06 resolved: README describes aggregate public health with hidden component details rather than promising a named Mongo status. No security/configuration behavior changed.
Result: Recheck PASSED: 74 documentation/source assertions, 16 local Markdown link targets (with applicable heading anchors), all 13 identified example-variable names covered, balanced code fences, clean editor diagnostics and clean whitespace check. Test configuration still requires MONGODB_TEST_URI with no fallback to MONGODB_URI. External release/platform compatibility claims were not revalidated online; setup/build/runtime commands, product counts, coverage and H1/H2 scans were not rerun.
Result: This turn changed only the three approved Markdown documents and this pre-approved ignored QA report. Existing POM, Vite, frontend tests/header helpers and review-tooling changes were preserved. No credentials/environment-value inspection, real .env access, network/download/install, data mutation, service start/stop/restart, Git staging/commit/push or scanner policy change occurred. No backend, frontend or Mongo restart is required.

Updated primary-item scoreboard (historical latest results, not fresh A-G reruns):

| Group | PASSED | FAILED | BLOCKED | SKIPPED |
| --- | ---: | ---: | ---: | ---: |
| A | 5 | 0 | 0 | 0 |
| B | 7 | 0 | 0 | 0 |
| C | 9 | 0 | 0 | 0 |
| D | 4 | 0 | 0 | 0 |
| E | 9 | 0 | 0 | 0 |
| F | 3 | 0 | 0 | 0 |
| G | 4 | 0 | 0 | 0 |
| H | 1 | 2 | 0 | 0 |
| Total | 42 | 2 | 0 | 0 |

Remaining non-passing items: H1 raw static-analysis gates remain FAILED on the saved 25 Java findings and 89 frontend warnings; exact-snapshot manual dispositions are accepted but do not change gate status or cover later source drift. H2 raw passive gate remains FAILED on the two dev inline-style CSP Medium instances and two SPA Informational observations; their dev-only manual dispositions remain accepted. No primary item remains BLOCKED or SKIPPED. H3's six findings are resolved; current full backend verification remains user-owned/pending as previously recorded, not inferred from this documentation recheck.
Remaining fix priorities, only if separately requested: plan and verify a production serving-layer CSP/header policy without dev exceptions; review any H1 residual changes against their exact trust-boundary evidence before proposing narrow remediation; avoid blanket suppressions or treating manual acceptance as a scan pass. These are separate scopes, not implemented by this documentation approval. Ask which remaining work the user wants next; no further item, health/build check, service operation or Git mutation is authorized here.

[H1] Fresh unfiltered static-analysis reconciliation (Phase 1) - FAILED
What I ran: Approved fresh cached-tool scans: backend ./mvnw -o -B -ntp -Pstatic-analysis -DskipTests compile spotbugs:check; frontend npm run lint:security -- --format json --output-file ../docs/qa/h1-phase1-frontend-20261108.json. Used bounded one-shot supervisors, suppressed raw console output, the existing read-only XML adapter, exact disposition membership/signature comparisons and source/control hash checks. Details: docs/qa/h1-phase1-reconciliation-20261108.md. Initial sandbox EPERM attempts and an adapter subprocess timeout required approved outside-sandbox execution; final runs completed with no tool/spawn/timeout failure. An early single-quote XML metadata mismatch was corrected in the analysis, not scanner/application code; only final adapter-backed results are evidence.
Result: Java raw exit 1 in 13,834 ms: 25 findings, zero analyzer errors/missing classes, all 38 compiled class identities present. Existing adapter ready/healthy with zero issues. All 25 accepted file/start-line/member/field rows and all 22 documented signature/count scopes match; no unmatched/ambiguous identity or count mismatch. Classification remains 4 FALSE POSITIVE, 21 DESIGN CHOICE, 0 confirmed REAL within the reviewed findings.
Result: Frontend raw exit 1 in 4,918 ms: 89 warnings, zero errors/fatal errors across 52 files. Zero added/removed exact diagnostics; all previous warning-bearing source text matches. Three newly scanned header/test files each have zero diagnostics. Groups remain unsafe-regex 32 FALSE POSITIVE, object-injection 34 DESIGN CHOICE, filesystem-path 22 DESIGN CHOICE and dynamic-regex 1 DESIGN CHOICE. The existing non-security react-refresh suppression remains separately visible; zero security suppressions introduced.
Result: All 27 original source pins match and all 92 captured source/control inputs remained unchanged during this phase. Both original report hashes matched the accepted record before scanning; the native generated Java XML was then regenerated and the fresh frontend JSON saved separately. No accepted fingerprints, manual disposition scope, exclusions, thresholds, analyzer configuration or reviewed gate changed. Raw H1 remains FAILED; comparison work completed successfully, not a clean-scan pass. H2/H3 and overall 42 PASSED / 2 FAILED / 0 BLOCKED / 0 SKIPPED remain unchanged.
Result: Only generated analysis/build output and ignored QA reports were written; unrelated tracked/untracked work was preserved. No real .env/credential-environment-value/runtime-log access, network/download/install, app requests, data mutation, full build/test/coverage/browser/H2 run, service/restart or Git mutation. No restart or manual intervention required. Current full backend verification remains separately pending; compile/class coverage is not a reproducible-build or complete toolchain-provenance claim.
Likely cause / proposed next step: Strict raw gates reject the unchanged reviewed hotspots/false positives/design choices. No new confirmed defect supports speculative Phase 2 code changes; keep existing dispositions and raw failures visible. Request Phase 3's read-only CSP feasibility report before choosing any styling/serving-layer changes. No suppression, implementation, new dependency, deployment or gate-criteria change is proposed as an automatic action.
Next approval: Phase 3 read-only CSP feasibility review and implementation/test-plan report only; no source/configuration changes, installs/downloads, live traffic or service operations. Run Phase 3? (yes / skip / stop)

[PHASE-3] CSP feasibility and implementation/test plan - PASSED
What I ran: Approved read-only review of repository/project/security/QA instructions, frontend bootstrap/theme/pages/CSS/header/test configuration, installed Emotion/cache/sheet, React DOM, MUI, Recharts and Vite implementations/types/package versions, and the repository serving-config inventory. Created docs/qa/h2-phase3-csp-feasibility-20261108.md and appended this pre-approved summary. No code/configuration fix, tests, build, browser, scanner or HTTP traffic executed.
Result: Nonce-based style-element support exists in installed Emotion cache 11.14.0/sheet 1.4.0 and Vite 8.3.5, but the application has no custom cache/nonce wiring. Vite's own contract requires unique per-request replacement of its HTML nonce placeholder; a fixed config value is insufficient. No production HTML-serving layer was identified in the inspected repository; deployment capability must be confirmed by the user before production scope is chosen.
Result: React DOM/MUI/Recharts use direct style-property/CSSOM paths as well as style elements, so a visible style attribute does not itself establish a CSP failure or justify a bulk rewrite. The plan separately tests style elements, parsed/attribute payloads and property writes, plus menus/dialog transitions/chart measurement/tooltips/resizing. Conditional MUI layer-order insertion and exact font hosts remain explicit compatibility boundaries, not newly asserted active defects. No browser compatibility or production security claim is made from source inspection.
Result: Plan proposes a bounded serving/cache/bootstrap integration, report-only then enforced candidate, only evidence-backed incompatibility fixes, and an explicit unit/browser/accessibility/responsive/static/passive matrix before enforcement. Missing/malformed nonce handling, per-response header/body/cache coherence, default-dev preservation, exact origins, no unsafe-inline/eval/wildcards, and no mutation of installed libraries or test weakening are required. Importing the transitive cache package directly would require a separately approved dependency/lockfile change; none made here.
Result: Only ignored QA documentation written; prior tracked/untracked changes preserved. No real .env/credential-environment-value/runtime-log access, network/download/install, app or data mutation, service/restart, Git mutation, source/configuration/package edit or root-documentation update. No restart/manual intervention needed now. This PASSED is for planning only: raw H1/H2 remain FAILED with accepted dispositions, H3 remains PASSED and scoreboard stays 42/2/0/0. All proposed verification cases are NOT RUN in this phase.
Next decision: Ask whether production HTML can be generated/modified per request (recommended nonce-capable direction for the current runtime styling stack), must be static-only, or is undecided and needs a bounded local proof-of-concept plan. Confirm the intended serving boundary/origins and seek exact Phase 4 implementation/test/documentation approval before any changes or service operations.

[PHASE-4A] Standalone nonce HTML server and offline verification - FAILED
What I ran: Implemented the separately approved Node HTML/static/API-proxy serving path, per-document nonce CSP and Emotion cache/bootstrap integration, 98 new offline tests, direct declaration of the already-resolved cache dependency, frontend example variables and README/SECURITY updates. Showed the diff/scope summary before npm lint/test/typecheck/build checks. Ran final full dot-reporter tests, startup syntax check, generated-build indexing/render checks, unfiltered security lint, editor/whitespace/link/lock checks. Details: docs/qa/phase4a-results-20261108.md.
Result: Functional verification PASSED: lint, 342 tests across 15 files (all 244 old + 98 new, no failures), E2E typecheck, production build, syntax and offline generated-build checks. Two generated assets, independent HTML policies, marker substitution, no dev client or source maps. JS=1,005,340 bytes (+360); gzip build output 304.51 kB; existing chunk warning unchanged. Initial new lint/test-table typing and mock Buffer-identity assertion issues were corrected without suppressions, case removal or changes to existing assertions; final body preservation checks compare all bytes.
Result: Candidate has fresh 192-bit HTML nonces, strict nonced style elements/style-attribute none policy, no-store HTML without validators, bounded startup asset snapshot and fixed-target bounded /api proxy. Production metadata fails closed, while dev keeps its existing nonce-free style behavior. Backend code/config and Vite configuration/policy were not edited in this phase. HTTPS/cache/header coherence and the existing proxy-peer login-limiter grouping limitation are explicitly documented; this is not public-production certification.
Result: Unfiltered security gate FAILED, exit 1: 108 warnings, zero errors/fatal across 62 files. All previous 89 diagnostics remain, zero removals. Added 19: six startup-loader filesystem operations, twelve owned temporary-fixture filesystem operations and one bounded test-array lookup. Exact locations/spans/hash snapshot and DESIGN CHOICE recommendations are documented; new manual acceptance is PENDING. No rule disable, new suppression, exclusion, accepted fingerprint refresh or gate-criteria change. Earlier exact-scope acceptance is not expanded. Primary scoreboard remains 42/2/0/0; H1/H2 raw remain FAILED, H3 PASSED.
Result: Only approved frontend code/tests/manifest/example/docs and generated/ignored QA/build output changed; unrelated edits preserved, no Git mutation. No package/version download/install, direct real .env/credential-value/log inspection, listener/browser/application request, data mutation or backend/Mongo/service restart. Tests use mocked HTTP and owned qa-prefixed temporary files, cleaned afterwards; no live product count queried. Ordinary source HMR/reload may occur in user-owned Vite, but no configuration restart or port handover was performed. New Node server is NOT RUNNING.
Likely cause / proposed next step: Functional implementation is complete, but strict raw lint rejects reviewed design-choice operations. Do not refactor valid operations merely to hide warnings. Obtain explicit approval before recording the 19 new exact-scope manual dispositions; retain raw FAILED either way. Real HTTP/browser CSP/proxy/auth/accessibility/responsive and passive verification remain NOT RUN and require separately approved Phase 4B scope. No runtime fix inferred from mock success.
Next approval: Record manual dispositions for these 19 specific warnings only, preserving native counts/failure and excluding future changes? This does not authorize port-5173 handover, starting/stopping Vite/Node, browser traffic, real logins/writes or a passive container scan; seek separate permission for those actions.

[PHASE-4A] Manual disposition acceptance record - PASSED
What I ran: Recorded the user's explicit Approved decision in docs/qa/phase4a-results-20261108.md and this pre-approved QA report. Read-only saved-report/source-hash/membership reconciliation plus Git status and whitespace checks only; no tests, build or scanner rerun.
Result: Accepted exactly A01-A19 as the documented DESIGN CHOICE reports: six trusted startup-loader filesystem operations, twelve owned temporary-fixture filesystem operations and one bounded test-array lookup. Saved report SHA-256 93c1ed0aef7ef457634331fc0d2717f9e455ec1c70567fd7b9b0c952e4fbc827 matches; 19 unique IDs/exact spans/rules, zero mismatches, all three source hashes unchanged. No future finding/source drift or production exception accepted.
Result: Raw frontend lint remains FAILED with 108 warnings and zero errors/fatal diagnostics. Earlier H1/H2 decisions remain separate; H1/H2 raw FAILED, H3 PASSED and primary scoreboard 42 PASSED / 2 FAILED / 0 BLOCKED / 0 SKIPPED are unchanged. This PASSED status covers only recording the explicit manual decision, not a clean scan or runtime verification. No exclusion, suppression, threshold, accepted-fingerprint, executable manifest, native JSON or acceptance-criterion change.
Result: Only the two ignored QA Markdown records changed. Existing tracked/untracked changes preserved; no source/configuration/test edit, secret/real .env/credential-environment-value/runtime-log access, network/download, live traffic/data mutation, service/restart/port handover or Git mutation. No restart required; runtime/browser/proxy/passive verification remains NOT RUN.
Next approval: Phase 4B handover of localhost:5173 from user-owned Vite to the standalone Node server, followed by bounded localhost-only mocked-browser verification with recordings off and external/API traffic blocked or mocked. Confirm service ownership and explicit permission before stopping/starting anything. Real authentication/product writes and passive container assessment are separate scopes, not authorized by this manual decision.

[PHASE-4B] Node frontend handover and mocked Chromium verification - PASSED
What I ran: After the user confirmed Vite stopped, verified port 5173 was free and started the approved standalone Node frontend server with explicit localhost host/port and the configured localhost backend target. Added frontend/e2e/nonce-csp.e2e.ts; ran a bounded readiness GET, E2E typecheck, focused ESLint, the five-case mocked Chromium suite, editor/whitespace/ignore checks and Git status. Details: docs/qa/phase4b-results-20261108.md.
Result: Final browser run PASSED: five tests, zero failures, exit 0. Initial document plus six conditional/concurrent HTML GETs had seven distinct coherent nonces; no-store/no validators, empty HEAD body, security headers and reserved/missing-path 404s verified. Correctly nonced styles worked; missing/wrong-nonce styles, parsed style attributes, inline scripts and event handlers were blocked; direct CSSOM property writes worked. No nonce/header/body/cookie values printed.
Result: Mocked ADMIN catalogue, MUI menus, delete-dialog transitions/focus trap/Escape/focus return, create validation/switch, edit rendering, mobile layout and chart tooltip/resizing passed. Normal checked screens had zero observed CSP violations/page errors/unexpected API calls/WebSocket attempts, and all checked Emotion style elements had matching document nonces. All APIs mocked before dispatch, external traffic blocked, recordings/service workers disabled. No credentials or actual .env files accessed, real authentication, API forwarding, data writes or count check. Backend/Mongo untouched.
Result: Sandbox socket/process restrictions required approved outside-sandbox execution. First actual browser run passed three cases then timed out on the harness's checkbox selector; installed MUI explicitly uses switch role. Corrected only the two role locators without weakening checked-state checks, then reran all five successfully. Final typecheck/focused lint/editor/whitespace checks passed. No production code changes, installs/downloads, scanners or Git mutations. New test plus ignored QA records only; existing worktree changes preserved; test artifacts/reports ignored.
Result: Node frontend remains running at http://localhost:5173; Vite stays stopped. This production-build server has no source HMR and snapshots assets at startup. Real proxy/cookie/auth, external fonts, full accessibility/responsive/multibrowser checks and passive assessment remain unverified. This is a supporting mocked-runtime PASSED only: raw H1/H2 FAILED, H3 PASSED, exact-scope dispositions and primary scoreboard 42/2/0/0 remain unchanged; no acceptance extended to new test source.
Next approval: Prepare a bounded real-proxy/auth verification plan for separate approval before any actual login/write; broader accessibility/responsive and passive assessment also require their applicable separate approval. Do not infer real security or production deployment certification from these mock results.

[4C1] Anonymous Node-proxy and CSRF checks - BLOCKED
What I ran: Added frontend/e2e/proxy-anonymous.e2e.ts; ran focused lint, E2E typecheck and the single guarded Chromium test with a 60-second global limit. Followed its failure with bounded anonymous GET diagnostics to http://localhost:5173, listener and boolean-only process metadata checks. Details: docs/qa/phase4c1-results-20261108.md.
Result: Browser case FAILED in 1,984 ms: document cache-control expected no-store, actual no-cache. Diagnostics confirmed development/Vite HTML: Vite client present, nonce marker unresolved, no nonce policy or strict style-attribute directive. One Node listener observed on 5173, PID 33619, working in this repository's frontend; exact entrypoint/how it replaced the earlier server not established. Intended standalone Node candidate is not currently serving this port, so 4C1 is BLOCKED rather than verified by the different proxy.
Result: Current frontend GET /login=200; proxied /api/v1/auth/me=401 ProblemDetail with expected generic fields; /api/v1/auth/csrf=200 with nonempty token and XSRF cookie header present. No token/cookie/body/CSP values printed. Browser CSRF cookie/token equality and attributes were not reached; no 429 observed. These partial diagnostics do not establish the standalone Node proxy's behavior.
Result: Final focused ESLint, E2E typecheck and editor checks passed. Corrected only an initial new-harness variable shadowing issue before the browser run; no assertion removed. No login/password/environment-file access, product requests/writes, data-count check, backend/Mongo interaction outside approved proxy GETs, service start/stop/restart, installs/downloads, recordings, scanner or Git mutation. New test plus ignored QA records only; earlier worktree changes preserved. 4C2-4C4 NOT RUN; H1/H2 raw statuses and primary scoreboard unchanged.
Likely cause / proposed fix: Port 5173 is serving the development path instead of the approved standalone nonce server. Have the user stop the current frontend listener manually, then—only with explicit startup approval—confirm the port is free, start the documented Node server and rerun 4C1. Do not weaken production headers, alter the test to accept Vite, or stop any user-owned service automatically.
Next approval: Stop the current development frontend manually and confirm; approve starting the standalone Node frontend and rerunning 4C1. Do not proceed to 4C2 until this serving-path issue is resolved and separately approved.

[4C1] Anonymous Node-proxy and CSRF checks (approved handover/rerun) - PASSED
What I ran: After the user confirmed the development frontend stopped, verified port 5173 was free, documented the explicit standalone command and handover/stop/rebuild guidance in README.md with an AGENTS.md cross-reference, and started the Node server against the existing build. Reran npm run test:e2e -- e2e/proxy-anonymous.e2e.ts --global-timeout=60000; checked documentation diagnostics, whitespace, ignore rules and Git status. Details: docs/qa/phase4c1-results-20261108.md, retaining the earlier BLOCKED attempt.
Result: Standalone startup reported ready. Exact same browser test PASSED: one case, zero failures, exit 0, 474 ms. GET /login returned 200 with no-store and visible login UI; real proxied /api/v1/auth/me returned 401 ProblemDetail with the expected generic contract. The serving-path mismatch is resolved without weakening assertions or headers.
Result: CSRF GET returned 200 JSON/no-store; token matched the browser-readable XSRF cookie in memory. Exactly one cookie, HttpOnly false, SameSite Lax, path /; no access-token cookie. No disallowed local requests, WebSocket attempts or page errors; external traffic blocked and recordings/service workers disabled. No 429 observed; no secret/cookie/token/body values output or persisted.
Result: Only approved README/AGENTS documentation and ignored QA records changed this rerun; existing production/test/worktree changes preserved. No rebuild, install/download, password/environment-file access, login, product requests/writes/count check, backend/Mongo restart, scanner or Git mutation. Node frontend remains running at http://localhost:5173, Vite stays stopped. Documentation diagnostics/whitespace/ignore checks passed; typecheck/lint were not rerun because the previously validated test was unchanged. 4C2-4C4 NOT RUN; primary H1/H2 raw statuses and historical scoreboard unchanged.
Next approval: 4C2 real ADMIN login, cookie flags, me/reload/logout and read-only products/stats/count checks through localhost:5173; only exported credentials, no recordings/token output/product writes/service changes. Stop on 429 and ask before any wait. Run 4C2? (yes / skip / stop)

## User follow-up: manual H1/H2 instructions and checklist I reminder

The user requested reproducible manual H1/H2 commands and review guidelines.
Clarification: the prior manual dispositions are already-recorded user decisions
on specific finding snapshots, not missing manual execution steps. They did not
change scanner exits, suppress findings or authorize relabeling H1/H2 PASSED.
Fresh findings/source drift require new review. A completed rescan can still
fail the unchanged strict gates; H2 currently fails even on informational alerts.
Manual rerun instructions were supplied without executing scans, starting any
container, changing services/production code or changing QA criteria/statuses.
User-run results are pending and must be recorded as user-provided evidence,
not agent-executed verification. No new test result is asserted by this note.

Milestone reminder explicitly requested by the user: once H1 and H2 have an
explicitly recorded PASSED outcome and all 4C items (4C1 through 4C4) are PASSED,
remind the user to discuss their proposed QA checklist group I. Do not invent
its contents, add/execute it or treat manual acceptance of a raw FAILED gate as
fulfilling that trigger. At this note, 4C1 is PASSED; 4C2-4C4 remain unrun and
H1/H2 raw gates remain FAILED. This is a conversation milestone reminder, not
a scheduled/background notification or approval to proceed with another item.

## User decision: retain H1/H2 dispositions and resume 4C

The user said, "Leave [H1 & H2] as Disposed" and authorized 4C2. Treat the
previous exact-scope disposition decisions as closed for this workflow; do not
keep requesting H1/H2 manual reruns merely to change their labels. Preserve raw
FAILED results, report counts and historical scoreboard; no criterion change,
suppression, new/future finding acceptance or fresh scan pass is authorized.
At completion of 4C, raise the requested checklist I discussion reminder and
clarify the user's earlier PASSED milestone in light of this disposition
decision, rather than silently relabeling H1/H2 or automatically defining I.

[4C2] Real ADMIN authentication and read-only proxy checks - BLOCKED
What I ran: Added frontend/e2e/proxy-admin.e2e.ts for the approved one-login/logout cookie/session/read flow. Confirmed ADMIN password presence only; ran E2E typecheck, focused ESLint, editor diagnostics and a single guarded Chromium case with a 60-second global limit. After failure, ran a bounded anonymous frontend readiness GET and read-only listener inspection. Details: docs/qa/phase4c2-results-20261108.md.
Result: Typecheck/lint/editor checks PASSED. Browser case FAILED in 118 ms, exit 1, with raw error/call logs withheld by the existing privacy-safe reporter. Anonymous localhost:5173/login diagnostic returned ECONNREFUSED; port 5173 had no listener. Intended standalone frontend prerequisite is unavailable, so overall 4C2 is BLOCKED, not an established authentication/cookie defect.
Result: The test requires a loaded login document/heading before filling/submitting credentials. No successful login, authenticated reads/count, cookie/TTL checks, reload or logout result was established; no login retry or product writes performed. No 429 observed, wait/reset or service change. Password/cookie/token/header/body values were never printed or saved; actual .env files were not read; external traffic/recordings disabled. No installs/downloads, backend/Mongo restart or Git mutation.
Result: Only the new test and ignored QA records changed; existing source/config/test edits preserved. Previous 4C1 PASSED is historical; 4C3/4C4 NOT RUN. H1/H2 left disposed per explicit user direction with raw failures and exact-scope boundaries retained. Primary historical scoreboard unchanged; no scanner or criterion change.
Likely cause / proposed fix: No frontend listener is available; why the previous Node process ended is not established. Start the documented standalone Node server in a dedicated terminal and keep it open (not Vite), then confirm readiness and approve rerunning 4C2. Agent-owned startup also requires explicit approval. Do not restart backend/Mongo or weaken tests/security settings.
Next approval: Confirm standalone frontend ready and rerun 4C2? (yes / skip / stop). Do not proceed to 4C3 or automatically restart a service.

[4C2] Real ADMIN authentication and read-only proxy checks (approved rerun) - PASSED
What I ran: Confirmed ADMIN password presence only and performed a bounded anonymous readiness GET to localhost:5173. Ran the unchanged guarded proxy-admin.e2e.ts via Playwright once with a 60-second global limit and debug/protocol logging overrides removed. Updated QA evidence, checked whitespace/ignore rules, editor diagnostics and Git status. Details: docs/qa/phase4c2-results-20261108.md; earlier BLOCKED attempt retained as history.
Result: Readiness confirmed the standalone nonce server: 200/no-store, matching HTML/CSP nonce, no Vite client/unresolved marker. Browser case PASSED: one test, zero failures, exit 0, 2,194 ms. Exactly one real ADMIN login returned 200; expected identity/role, dashboard, me and reload persistence verified through the real same-origin Node proxy, without API mocks.
Result: Access cookie HttpOnly/SameSite Lax/path /; Max-Age matched JWT exp-minus-iat, stored expiry within two seconds of exp. CSRF cookie/header matched; JWT cookie unreadable to JavaScript, local/session storage empty. Products totalElements=500 with bounded size-one content, stats counts summed to 500 with plausible averages, and products table restored 1–10 of 500 after reload. Exactly one logout returned 204/Max-Age 0, removed the access cookie, returned to login and yielded 401 ProblemDetail on me.
Result: Zero blocked local requests, WebSocket attempts or page errors; no 429, retries/waits, product writes, recordings, secret/cookie/token/body/header-value output, actual .env reads, installs/downloads, builds, service restart or Git mutation. External traffic blocked. Only ignored QA records changed; unchanged harness retained earlier passing typecheck/lint results, not freshly rerun. Non-dev Secure/HTTPS, real expiry/revocation, CRUD and qa-name inventory were not tested. H1/H2 remain disposed with raw failures preserved; 4C1/4C2 PASSED, 4C3/4C4 NOT RUN. Checklist I reminder retained for the end of 4C.
Next approval: 4C3 USER login, read access, hidden write controls, blocked direct create/edit navigation and logout through localhost:5173 using only the exported USER password; no product writes, recordings or service changes. Run 4C3? (yes / skip / stop)

[4C3] Real USER read access and role-aware UI - PASSED
What I ran: Verified USER password presence only and bounded standalone readiness on localhost:5173. Added proxy-user.e2e.ts without changing existing tests; ran E2E typecheck, focused normal ESLint, editor diagnostics and one guarded Chromium case with a 60-second global limit. Checked whitespace, ignored artifacts/reports and Git status. Details: docs/qa/phase4c3-results-20261108.md.
Result: Typecheck/lint/editor checks passed. Browser case PASSED: one test, zero failures, exit 0, 2,069 ms. Exactly one real USER login returned 200 with expected identity/USER and no ADMIN role. Dashboard chart regions and catalogue rendered through the standalone Node proxy; authenticated me/products/stats reads succeeded with no-store. Product counts before/after were 500 and stats counts summed to 500.
Result: Populated ten-product table plus header confirmed before absence checks; no create/edit/delete/remove buttons or links including hidden elements, and no Actions column. Direct create and edit URLs redirected to /products with no editor displayed, using an existing product ID only in memory. Exactly one logout returned 204, removed access cookie, returned to login and yielded 401 on me.
Result: Zero blocked local requests, WebSocket attempts or page errors; no product writes, 429/retry/wait, secret/cookie/token/header/body output, actual .env access, recordings, install/download, build, service operation, scanner or Git mutation. External traffic blocked. New test plus ignored QA records only; existing worktree changes preserved. Backend USER-write authorization matrix was not rerun. H1/H2 remain disposed with raw results retained; 4C1/4C2/4C3 PASSED, 4C4 NOT RUN. Checklist I reminder retained for completion of 4C.
Next approval: 4C4 missing/wrong CSRF rejected, valid-token logout accepted, and tampered access cookie rejected on me while CSRF bootstrap/login still recover; use auth/logout probes only, no product writes, recordings or service changes. Stop on 429 without waiting. Run 4C4? (yes / skip / stop)

[4C4] CSRF rejection and tampered-cookie recovery - FAILED
What I ran: Confirmed ADMIN password presence only and anonymous standalone readiness on localhost:5173. Added proxy-csrf-recovery.e2e.ts; ran E2E typecheck, focused normal lint, editor diagnostics and one guarded Chromium case with a 60-second global limit and no retries. Checked whitespace, ignored artifacts/reports and Git status. Details: docs/qa/phase4c4-results-20261108.md.
Result: Readiness 200/no-store, no Vite client, matching HTML/CSP nonce. Typecheck/lint/editor checks PASSED. Browser case FAILED, exit 1, 870 ms; privacy-safe reason QA_CHECK_FAILED with no exact assertion/status retained. Current evidence cannot classify a production security defect or identify which expected stage failed. Full CSRF/recovery chain and fresh product count NOT VERIFIED.
Result: Harness caps two login and four logout requests, permits approved GETs, blocks product writes/external traffic/WebSockets, and uses ephemeral cookies with recordings disabled. Actual completed stage/request counts were not retained. No login retry, limiter wait/reset or production fix applied after failure; 429 cannot be conclusively excluded without status evidence. No private cookie/token/password/header/body values printed or persisted; no signing-key/actual .env/runtime-log access, installs/downloads, service changes or Git mutation.
Result: Only the new approved test and ignored QA records added; existing tests/source/config/worktree changes preserved. H1/H2 remain disposed with raw historical results retained. 4C1/4C2/4C3 PASSED, 4C4 FAILED; follow-up scoreboard 3/1/0/0. Primary historical A-H scoreboard unchanged. Checklist I milestone reminder remains pending; do not claim 4C completion or add I yet.
Likely cause / proposed fix: Undetermined; the privacy-safe harness lacks sanitized stage-level failure evidence. Propose test-only literal stage/status/boolean/count diagnostics with no raw error or sensitive material, validate diagnostic privacy, then separately rerun 4C4. Preserve all assertions/reporter/capture controls; no production change until evidence and explicit approval.
Next approval: Add the proposed test-only safe diagnostics and rerun 4C4 within the same two-login/no-product-write limits? Stop on any 429 and ask before waiting. (yes / skip / stop)

[4C4] CSRF/recovery with approved safe diagnostics - FAILED
What I ran: Added closed-schema diagnostic helper/declaration/offline privacy tests and instrumented only the 4C4 harness, keeping assertions/shared reporter/capture controls. Final offline run reported seven passing cases, typecheck/lint/editor checks passed; readiness confirmed standalone frontend. Ran one bounded real-proxy browser case, read only its safe JSON artifact and updated QA evidence; whitespace/ignore/Git checks. Details: docs/qa/phase4c4-results-20261108.md.
Result: Browser FAILED, exit 1, 867 ms at csrf-missing. One ADMIN login succeeded (200), product GET returned count 500 and access cookie was present. Helper could not find the browser-readable XSRF cookie and returned synthetic status 0/sanitizedProblem false; assertion expected 403/true. Explicit logout request count was 0: no missing-CSRF HTTP probe reached the server. Thus this is an identified harness-precondition failure, not proof of an application CSRF bypass/error response defect.
Result: Safe counters: login=1, logout=0, blocked local=0, WebSockets=0, page errors=0; rateLimited=false. Remaining CSRF/recovery stages NOT RUN. Initial native-TS offline execution was unsupported; changed diagnostic helper to JS/declaration without installs. Sandboxed file-only test output was not treated as seven-case proof; final approved outside-sandbox run explicitly passed all seven privacy cases. No assertions removed, raw errors/private values emitted or production changes applied.
Result: Only approved diagnostic test files and ignored QA records/artifact changed; existing worktree edits preserved. No product writes, auth retry/wait/reset, actual .env/runtime-log/signing-key access, recordings, install/download, build, service operation, scanner or Git mutation. Product count observed 500 before failure; browser context disposed but successful server logout not reached. H1/H2 remain disposed; 4C scoreboard 3 PASSED / 1 FAILED, checklist I milestone pending.
Likely cause / proposed fix: Test helper assumes a JS-readable CSRF cookie remains after login/reads. Frontend logout explicitly bootstraps CSRF immediately before writing. Propose test-only GET csrf plus strict token/cookie checks before each existing missing/wrong/valid logout probe, retaining every 403/204/401, session/count/recovery assertion. Exact cookie-clearing event was not established and no backend change is justified by this result.
Next approval: Apply that test-only CSRF-bootstrap correction, verify offline and rerun 4C4 once within the same two-login limit? No product writes/service changes; stop on 429 and ask before waiting. (yes / skip / stop)

[4C4] CSRF/recovery after approved test-only bootstrap correction - PASSED
What I ran: Added strict CSRF bootstrap/token-cookie checks before each existing logout probe, preserving all prior assertions, privacy controls and request caps. Ran seven offline privacy cases, E2E typecheck, focused lint, editor/whitespace checks and bounded readiness. Executed one real-proxy browser case with max two logins and a 60-second global limit; read its safe stage/status/boolean/count summary and checked ignores/Git status. Details: docs/qa/phase4c4-results-20261108.md; earlier failed attempts retained.
Result: Offline seven cases/typecheck/lint/editor checks PASSED. Browser PASSED: one test, zero failures, exit 0, 1,931 ms; diagnostic stage complete/bodyCompleted true/rateLimited false. Missing and wrong CSRF headers each produced 403 sanitized ProblemDetail after valid bootstrap; authentication/cookie remained intact. Correct-token logout returned 204, cleared access cookie and yielded 401 on me.
Result: Signature-tampered access cookie yielded 401 sanitized ProblemDetail on me, but CSRF bootstrap returned 200/matching cookie-token. Recovery login returned 200 while its request still carried the tampered cookie; a new HttpOnly access cookie replaced it and me returned 200 ADMIN. Product counts before/after were 500; final UI logout returned 204, cookie absent, me 401. Counters: logins 2, logout requests 4, blocked local 0, WebSockets 0, page errors 0. No 429/wait/retry or product writes.
Result: Only the existing 4C4 test and ignored QA evidence/artifact changed; all other worktree edits preserved. No production/config/shared-reporter/diagnostic-schema change, private-value output or persistence, actual .env/runtime-log/signing-key access, recordings, install/download/build, service operation, scanner or Git mutation. No actual-expired-token/revocation/HTTPS test, full backend verification or broader A-H/accessibility/responsive/passive rerun claimed.
Result: Latest 4C scoreboard 4 PASSED / 0 FAILED / 0 BLOCKED / 0 SKIPPED. H1/H2 remain disposed with historical raw failures retained; primary historical A-H scoreboard stays 42/2/0/0. No production fix is indicated by this successful rerun. Prior failed attempts remain audit history, not current 4C outcomes.
Next discussion/reminder: The user planned checklist I after this work. Raise that discussion now that 4C is complete and H1/H2 are left disposed per their latest direction; do not call those raw scanners PASSED or assume an acceptance-criterion change. Ask what checklist I should cover and agree scope/pass criteria before adding or executing anything.

[HEALTH-H] Post-merge branch health verification - PASSED
What I ran: On 2026-11-08, read AGENTS.md, SECURITY.md and the repository rules/QA protocol; checked Git status, history, merge ancestry/tree identity, integrity, whitespace, tracked sensitive/artifact paths and ignore rules. Ran cached-only ./mvnw -o -B -ntp clean verify, frontend npm run lint, npm run typecheck:e2e, npm run test and npm run build; read aggregate JaCoCo counters and build metadata. Ran python3 -B -m unittest discover -s tools/qa/reviewed -p test_java_report.py. Used read-only Docker status, anonymous localhost health/proxy requests, one in-memory ADMIN login for bounded product/stats reads, frontend asset-byte comparison and logout. No static-analysis/passive scan or browser E2E suite was rerun. Sandbox process/network/socket restrictions required approved outside-sandbox retries; frontend checks were repeated there for reliable evidence. JSON reporter attempts supplied no recognized count summary; the final normal reporter established the frontend count below. No dependency install/download or service change occurred.
Result: showcase-app HEAD 5c54f1a is the second parent of the locally available origin/main merge 0cf1894. Both have the identical tree e5a51c33adc3de438156aaad9596d2a102093b1d; therefore the verified checkout covers that merged content without switching/updating branches. Worktree/index clean; Git integrity/whitespace checks passed, with dangling objects only and no corruption. Sensitive local environment/log/test-artifact paths are untracked and ignored. Remote refs were not fetched; this is evidence for the locally available merge, not a fresh GitHub-state query.
Result: Backend BUILD SUCCESS in 29.361 seconds: 265 tests, zero failures/errors/skips. JaCoCo aggregate line coverage 94.35% (634/672), branch coverage 83.46% (222/266). The required MONGODB_TEST_URI was present and passed a localhost/test-database-name safety check; test YAML has no MONGODB_URI fallback. Real development passwords/JWT secret/development URI were removed from build/test child environments. No production source or test assertions were changed.
Result: Frontend lint, E2E typecheck, unit tests and production build exited zero outside the sandbox. Final normal unit reporter: 15 files and 342 tests passed. Offline Python review-adapter suite: 41 tests passed. Production output has five files, zero source maps; JS entry 1,005,340 bytes and CSS 9,839 bytes. The build retains a large-chunk warning; code splitting remains a separate improvement, not implemented here.
Result: Project Mongo container healthy; backend health HTTP 200/UP with only groups/status and no component/details fields, matching the accepted public-health contract. Standalone frontend login HTTP 200/no-store with nonce CSP, nosniff and frame DENY; no Vite client/unresolved nonce marker. Anonymous proxied me returned 401 ProblemDetail. One ADMIN login returned 200; bounded reads found 500 total/fetched/distinct products, zero qa-prefixed names and stats count sum 500. Served asset references and bytes matched the fresh build. Logout 204, access cookie cleared, subsequent me 401; no 429 or product writes.
Result: Only this pre-approved ignored QA report was edited; generated build/coverage outputs remain ignored and the tracked worktree stays clean. Credentials/cookies stayed in memory and were neither printed nor persisted; actual local environment files were not inspected. No Git mutation, app/container start/stop/restart, production edit, scanner suppression or QA-criteria change. H1/H2 remain disposed with historical raw failures retained; this health result does not relabel them or claim a fresh security scan/full A-H rerun.
Next approval/discussion: The user may manually fast-forward showcase-app to origin/main and push after confirming a fresh fetch introduces no additional file changes beyond the verified merge. If new code appears, stop and agree relevant verification first. No backend/frontend restart is needed solely for the verified tree-identical merge. Remind the user to share proposed checklist I, then agree its scope, side effects and pass criteria before adding or running it.

[I1] A-H test traceability - PASSED
What I ran: Read-only inspection of project/security/QA instructions, Git status/history/tracked-file inventory, committed Maven/npm/Playwright configuration, backend test methods and assertions, frontend tests and standalone QA runners, and the historical local QA report. Audited commit 0cf1894 on showcase-app, synchronized with the locally recorded origin/main and origin/showcase-app. No test, build, scanner, service request, credential/environment inspection, external network operation or Git mutation was run. Only this pre-approved ignored QA report was appended.
Result: Mapped all 44 primary A-H items below to exact committed test names, suite commands or standalone runner entry points, or explicitly marked manual/ad-hoc only. Classification counts: 23 T (committed suite/runner coverage), 15 P (partial committed coverage with named gaps), 6 M (manual/ad-hoc only). These are traceability classifications, not new runtime pass/fail results or line/branch coverage measurements.
Result: Manual/ad-hoc-only items are A1, D1, D2, D3, F3 and H3. Their historical successful executions do not make their ignored scripts/reports available on a fresh clone. Recommended committed automation and deliberately human review boundaries are listed after the matrix. No historical outcome was changed; H1/H2 remain disposed with raw failures retained.
Result: Important partial gaps include malformed/wrong-type JSON and request error cases; reversed price bounds; alg=none; actual HTTP 429 plus unknown-user/wrong-password equivalence; login/operator and regex-heavy query cases; full exact-origin CORS preflights; runtime header/log-leak checks; production bundle scanning; and G4 pre-restart baseline capture. Existing CSRF/access-matrix/unknown-field tests must be retained, not rewritten merely to increase test counts.
Result: Fresh-clone readiness and suite orchestration need follow-up: backend test configuration requires MONGODB_TEST_URI with no fallback and the Maven manifest has no Testcontainers dependency. Playwright discovery currently includes both Vite-only HMR/header specs and standalone Node-only nonce/proxy specs under one server URL. The shared proxy peer limiter can affect repeated real-login runs. G4 depends on an ignored baseline file generated outside its committed post-restart verifier. These are source findings, not newly executed failure tests.
Result: Tracked worktree/index remained clean; no production/configuration/test files changed, no files staged/committed/pushed, and no application records accessed or modified. The full matrix is local/ignored for now; root TESTING.md and any committed codification changes remain gated by their approved I items.

### I1 traceability matrix — snapshot 0cf1894

T = committed automated suite, named test(s), or standalone assertion runner identified for the item's intended checks. P = relevant committed tests exist but specific checklist subchecks remain manual/ad-hoc or need orchestration. M = no committed automation for the item's primary verification. T is not a fresh execution, exhaustiveness proof, CI integration claim or assertion that mocked persistence equals live Mongo integration. Tests cited together can cover one item across layers. Standalone MJS files without test-framework names are identified by their actual function/stage/entry point rather than invented test names. The four 4C follow-ups are supporting mappings, not extra primary A-H rows.

| ID | Item | Class | Committed evidence: file and exact test name/entry point | Remaining boundary/gap |
| --- | --- | --- | --- | --- |
| A1 | Git hygiene/history secrets | M | Manual/ad-hoc only. Ignore policy is committed in [gitignore](../../.gitignore), but policy is not a history-scanning test. | Commit a read-only tracked-path/history secret gate with safe reporting and synthetic positive controls; do not read real local environment files. |
| A2 | Backend build/tests/coverage | T | [Maven lifecycle and JaCoCo](../../backend/springreactdemo/pom.xml): `./mvnw clean verify`; representative [SpringreactdemoApplicationTests](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/SpringreactdemoApplicationTests.java): `contextLoads`. | Current suite requires the dedicated test URI; Docker-only self-containment is I2, not established by the build declaration. |
| A3 | Frontend install/static checks/tests/build | P | [npm scripts](../../frontend/package.json): `lint`, `typecheck:e2e`, `test`, `build`; [client.test.ts](../../frontend/src/api/client.test.ts): `sends product filters and pagination with cookie credentials`. | No committed end-to-end install/check/report driver; bundle size/source-map reporting remains ad-hoc. I7 should compose checks without silently installing dependencies. |
| A4 | Runtime health | P | [mongo-outage.mjs](../../frontend/e2e/mongo-outage.mjs): initial container-state checks and `health`; [proxy-anonymous.e2e.ts](../../frontend/e2e/proxy-anonymous.e2e.ts): `4C1.anonymous-proxy-and-csrf`. | Container/health assertions exist inside the disruptive G3 runner, not a standalone read-only A4 preflight. Do not run G3 merely to obtain A4 evidence. |
| A5 | 500 seeded products | T | [proxy-admin.e2e.ts](../../frontend/e2e/proxy-admin.e2e.ts): `4C2.admin-cookie-session-reads-and-logout`; [ProductSeederEvidenceTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/product/ProductSeederEvidenceTest.java): `emptyCollectionGetsExactlyTheConfiguredCountInBoundedBatches`. | Browser test verifies runtime total 500; seeder generation/batching test uses mocks, not a live database. |
| B1 | Authentication flow/cookie metadata | T | [proxy-admin.e2e.ts](../../frontend/e2e/proxy-admin.e2e.ts): `4C2.admin-cookie-session-reads-and-logout`; [AuthSecurityIntegrationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/AuthSecurityIntegrationTest.java): `loginSetsAnHttpOnlyJwtCookieWithoutReturningTheToken`; [SecurityAccessMatrixTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/SecurityAccessMatrixTest.java): `logoutClearsOnlyTheAccessCookieWithTheRequiredNonDevFlags`. | Includes TTL/claims comparison, me and logout; real non-dev HTTPS deployment is outside these local dev/MockMvc tests. |
| B2 | ADMIN CRUD/version-aware contract | T | [product-form.e2e.ts](../../frontend/e2e/product-form.e2e.ts): `E5.create-edit-validation-and-conflict`; [delete.e2e.ts](../../frontend/e2e/delete.e2e.ts): `E6.delete-cancel-confirm-refresh`; [concurrency.mjs](../../frontend/e2e/concurrency.mjs): create/read/update stages, `verifySaved`, `cleanup`. | Combined committed runners cover live CRUD, version/audit fields, conflict ProblemDetail, delete and subsequent 404; no dedicated B2-named spec exists. |
| B3 | Validation/JSON rejection | P | [ProductRequestValidationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/product/ProductRequestValidationTest.java): `rejectsInvalidRequiredFieldsAndPricePrecision`, `rejectsMongoOperatorKeysAndDeepOrOversizedSpecs`; [CollectionContractTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/common/CollectionContractTest.java): `existingValidationStillReturnsFieldLevel400WithoutCallingService`; [AuthSecurityIntegrationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/AuthSecurityIntegrationTest.java): `productWritesRejectEachUnknownFieldIndependently`. | Add complete HTTP malformed-JSON/wrong-type/oversized-field cases with exact sanitized 400 contracts; validator-only assertions are not equivalent to full HTTP coverage. |
| B4 | Search/pagination/sort/filters | P | [ProductServiceTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/product/ProductServiceTest.java): `searchCapsRequestedPageSizeAtOneHundred`, `searchAppliesFiltersStableSortAndBoundedOffset`, `searchRejectsExcessiveOffsetAndUnknownSortFields`; [product-list.e2e.ts](../../frontend/e2e/product-list.e2e.ts): `E4.product-list-states-and-controls`. | Explicit minPrice greater than maxPrice and complete HTTP boundary/real Mongo text/filter semantics still need dedicated regression cases. |
| B5 | Category statistics | T | [dashboard.e2e.ts](../../frontend/e2e/dashboard.e2e.ts): `E7.dashboard-live-charts-empty-error`; [proxy-admin.e2e.ts](../../frontend/e2e/proxy-admin.e2e.ts): `4C2.admin-cookie-session-reads-and-logout`. | Live responses assert totals 500 and positive finite averages; an independently calculated aggregation result against a controlled DB fixture would strengthen this further. |
| B6 | Optimistic locking | T | [ProductServiceTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/product/ProductServiceTest.java): `updateRejectsStaleVersionWithoutSaving`; [AuthSecurityIntegrationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/AuthSecurityIntegrationTest.java): `concurrentProductUpdateReturnsConflict`; [concurrency.mjs](../../frontend/e2e/concurrency.mjs): `competing-updates-${round}` stages and stale replay. | Mocked service/HTTP tests are complemented by the live competing-writes runner. |
| B7 | Unknown route/method/media/body errors | P | [DevApiDocsNotFoundIntegrationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/api/DevApiDocsNotFoundIntegrationTest.java): `canonicalOpenApiPathWorksAndTrailingSlashGetsSanitizedNotFound`; [AuthSecurityIntegrationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/AuthSecurityIntegrationTest.java): `unsupportedProductWriteMediaTypeReturnsSanitized415ProblemDetail`; [app.test.mjs](../../frontend/server/app.test.mjs): `rejects unsupported methods without opening a transport` and bounded-body cases. | Node proxy 405/413 tests are not backend PATCH/body-limit tests. Add authenticated backend unknown-route, unsupported-method and oversized-body response/leak regressions. |
| C1 | Role/access matrix | T | [SecurityAccessMatrixTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/SecurityAccessMatrixTest.java): `realRequestChainEnforcesTheAccessMatrix`, `devDocsChainIsPublicWithoutOpeningProductsOrLegacyEndpoint`; [AuthSecurityIntegrationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/AuthSecurityIntegrationTest.java): `actuatorEnvIsUnauthorizedAnonymouslyAndDeniedForAdmin`, `apiDocumentationIsUnauthorizedInTestProfile`. | Uses real MVC/security/JWT components with mocked product persistence; documentation-policy review itself remains human. |
| C2 | CSRF | T | [AuthSecurityIntegrationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/AuthSecurityIntegrationTest.java): `productMutationsRequireTheCsrfHeaderToMatchTheCookieToken`; [CookieSecurityContractTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/CookieSecurityContractTest.java): `unsafeRequestsRejectMissingMismatchedEmptyOrDuplicateCsrfMaterial`, `unsafeRequestsWithMatchingMaterialReachTheNextFilter`; [proxy-csrf-recovery.e2e.ts](../../frontend/e2e/proxy-csrf-recovery.e2e.ts): `4C4.csrf-and-tampered-cookie-recovery`. | Includes missing/wrong/empty/duplicate controls and accepted writes/logout; retain the existing strict bootstrap and privacy checks. |
| C3 | JWT abuse/recovery | P | [SecurityAccessMatrixTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/SecurityAccessMatrixTest.java): `invalidAccessCookiesAreRejectedByTheRealDecoderBeforeProducts`; [AuthSecurityIntegrationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/AuthSecurityIntegrationTest.java): `validJwtWithoutRolesClaimIsForbiddenInsteadOfServerError`, `expiredJwtReturnsUnauthorized`, `staleAccessCookieDoesNotBlockCsrfOrLogin`; [proxy-csrf-recovery.e2e.ts](../../frontend/e2e/proxy-csrf-recovery.e2e.ts): `4C4.csrf-and-tampered-cookie-recovery`. | An explicit alg=none HTTP rejection case is not committed. Wrong issuer/tampered/opaque/expired and roleless tokens already have coverage. |
| C4 | Brute-force HTTP 429/generic errors | P | [LoginRateLimiterTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/LoginRateLimiterTest.java): `blocksTheSixthAttemptFromTheSameClientWithinTheWindow`, `expiresAttemptsAfterTheConfiguredQaWindow`; [AuthSecurityIntegrationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/AuthSecurityIntegrationTest.java): `loginFailureReturnsGenericProblemDetail`; [ApiExceptionHandlerContractTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/api/ApiExceptionHandlerContractTest.java): `exactExistingTypesTitlesStatusesDetailsAndFieldsDoNotChange` includes 429. | Add actual repeated login requests reaching HTTP 429, plus exact unknown-user versus wrong-password error equivalence. A limiter unit test/direct advice call is not that integration test. |
| C5 | Operator/regex injection | P | [AuthSecurityIntegrationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/AuthSecurityIntegrationTest.java): `operatorStyleSearchParameterIsRejected`; [SecurityAccessMatrixTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/SecurityAccessMatrixTest.java): `searchRejectsUnknownOrRepeatedNonSortParametersBeforeService`; [ProductRequestValidationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/product/ProductRequestValidationTest.java): `rejectsMongoOperatorKeysAndDeepOrOversizedSpecs`. | Missing dedicated login operator-object, JSON-like category and regex-heavy q HTTP cases with no-500/no-query-shape-change assertions. |
| C6 | Mass assignment/server-owned fields | T | [AuthSecurityIntegrationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/AuthSecurityIntegrationTest.java): `productWritesRejectUnknownServerControlledFields`, `productWritesRejectEachUnknownFieldIndependently`, `updateRequiresVersion`; [client.test.ts](../../frontend/src/api/client.test.ts): `only sends declared fields on %s even with a wider input object`; [concurrency.mjs](../../frontend/e2e/concurrency.mjs): `verifySaved` and initial GET/stale replay checks. | Strict DTO rejection/no service writes is tested separately from live generated-id/version/audit-field checks; the old monolithic C6 harness itself is not committed. |
| C7 | CORS preflight matrix | P | [SecurityConfigurationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/SecurityConfigurationTest.java): `corsRejectsWildcardOriginWhenCredentialsAreEnabled`. | Exact localhost and numeric-loopback Origin headers, evil-origin 403, credentials and disallowed method/header preflight outcomes remain ad-hoc. Test Origin header strings without sending traffic to those hosts. |
| C8 | Security headers/error leakage | P | [proxy-admin.e2e.ts](../../frontend/e2e/proxy-admin.e2e.ts): `4C2.admin-cookie-session-reads-and-logout` checks authenticated no-store; [ApiExceptionHandlerContractTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/api/ApiExceptionHandlerContractTest.java): `exactExistingTypesTitlesStatusesDetailsAndFieldsDoNotChange`; [SecurityAccessMatrixTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/SecurityAccessMatrixTest.java): `realRequestChainEnforcesTheAccessMatrix`; [security-headers.test.ts](../../frontend/security-headers.test.ts): `sets framing and MIME protection alongside the bounded dev CSP`. | Add the complete backend authenticated/anonymous nosniff/frame/cache/Server/X-Powered-By/health-details and sanitized-error matrix. Frontend/proxy checks do not prove every backend header. |
| C9 | Runtime log hygiene | P | [LogSanitizerTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/api/LogSanitizerTest.java): `replacesCrLfAndOtherControlsAndBoundsOneRenderedLogLine`, `unexpectedHandlerLogsOnlyExistingPathAndTypeWithoutSensitiveSourcesOrThrowable`, `handledClientErrorsDoNotIntroduceLogging`. | The six risky HTTP paths plus whole-backend-log secret/token/cookie/body scan are still ad-hoc. Add isolated capture/canary integration tests; never commit real logs or credentials. |
| D1 | npm vulnerability audit | M | Manual/ad-hoc only; no committed audit script, advisory assertion test or CI job. | Commit a lockfile-based audit command/report adapter with safe output, explicit network requirements and approved policy; never run audit fix automatically. |
| D2 | Maven vulnerability/outdated checks | M | Manual/ad-hoc only; prior one-off CycloneDX/OSV and outdated-report commands are recorded locally, not configured as committed automation. | Commit a reproducible pinned SBOM/OSV and outdated-report workflow with explicit advisory/network policy and safe parser tests. |
| D3 | Secret scanner | M | Manual/ad-hoc only; no committed scanner workflow or synthetic secret-detection regression. | Add a pinned scanner or reviewed fallback wrapper, tracked/history scope and positive/negative controls. Tool installation remains separately gated. |
| D4 | Built-bundle secrets/maps/URLs | P | [assets.test.mjs](../../frontend/server/assets.test.mjs): `rejects forbidden asset type/name: %s`, `indexes a generated build, not arbitrary public/source files`. | These fixture/indexing tests reject maps/private asset types but do not scan the actual production JS/CSS for secrets, internal URLs or sourceMappingURL references. Add a post-build artifact assertion. |
| E1 | E2E setup/safety | P | [playwright.config.ts](../../frontend/playwright.config.ts): headless Chromium, zero retries and disabled recording; [qa-safety.test.ts](../../frontend/e2e/support/qa-safety.test.ts): `refuses a non-500 baseline before allowing mutations`, `attempts all tracked cleanups and verifies the total even after failures`. | Setup plan/approval remains intentionally human; commit a prerequisite/mode validator. Existing source/config is committed, not the original ignored setup notes. |
| E2 | Authentication UI | T | [auth.e2e.ts](../../frontend/e2e/auth.e2e.ts): `E2.anonymous-invalid`, `E2.user-restore-logout`, `E2.admin-restore-mid-session-401`. | Live environment/password/browser/server prerequisites remain; no three-run stability proof is asserted here. |
| E3 | Role-aware UI/route guards | T | [roles.e2e.ts](../../frontend/e2e/roles.e2e.ts): `E3.user-controls-and-direct-routes`; [proxy-user.e2e.ts](../../frontend/e2e/proxy-user.e2e.ts): `4C3.user-read-access-and-direct-route-guards`. | Real populated-table checks precede hidden-control assertions. |
| E4 | List states/filtering/sort/pagination | T | [product-list.e2e.ts](../../frontend/e2e/product-list.e2e.ts): `E4.product-list-states-and-controls`. | Loading/empty/error use interception; remaining controls exercise live reads. |
| E5 | Create/edit/validation/conflicts | T | [product-form.e2e.ts](../../frontend/e2e/product-form.e2e.ts): `E5.create-edit-validation-and-conflict`. | Includes real server field errors, version-aware updates/reload and conflict messaging with qa-owned cleanup. This is browser coverage, not isolated MSW component coverage. |
| E6 | Delete cancel/confirm/refresh | T | [delete.e2e.ts](../../frontend/e2e/delete.e2e.ts): `E6.delete-cancel-confirm-refresh`. | Real qa-owned item, no DELETE on cancel, one confirmed delete, API 404 and count restoration. |
| E7 | Dashboard metrics/charts/states | T | [dashboard.e2e.ts](../../frontend/e2e/dashboard.e2e.ts): `E7.dashboard-live-charts-empty-error`. | Real initial API statistics and category tooltips; controlled empty/error responses exercise UI recovery. |
| E8 | Browser storage/cookie/XSS | T | [browser-security.e2e.ts](../../frontend/e2e/browser-security.e2e.ts): `E8.cookie-storage-and-inert-xss`. | Metadata-only cookie/storage checks and inert qa-owned product-name probe; does not claim arbitrary XSS proof. |
| E9 | Routing/boundary/offline recovery | T | [routing-errors.e2e.ts](../../frontend/e2e/routing-errors.e2e.ts): `E9.routing-boundary-offline-recovery`. | Controlled render/query/offline faults exercise 404, error boundary and recovery without changing app source. |
| F1 | Accessibility/keyboard | T | [accessibility.mjs](../../frontend/e2e/accessibility.mjs): `main`, `scan`, `focusByTab`; literal stages `login-keyboard-submit`, `form-keyboard-tab-order`, `delete-dialog-initial-focus`, `dialog-escape-focus-restoration`. | Committed standalone runner via `test:a11y`, not Playwright test discovery; axe and keyboard assertions do not replace every human accessibility judgment. |
| F2 | Responsive Chromium smoke | T | [responsive.mjs](../../frontend/e2e/responsive.mjs): `phase`, `horizontalFit`, `loginFit`, `dashboardFit`, `productsFit`, `dialogFit`, `formFit`. | Committed `test:responsive` entry point; viewport phases are standalone assertions, not named Playwright specs. |
| F3 | Performance baseline/code splitting review | M | Manual/ad-hoc only. Historical runner [f3-performance.mjs](./f3-performance.mjs) exists only in ignored QA storage and is absent from Git. | Commit the approved bounded PerformanceObserver/CDP baseline or an approved Lighthouse alternative, thresholds only after approval. Architectural recommendations remain human; historical results are not Lighthouse scores. |
| G1 | Concurrent creates/updates | T | [concurrency.mjs](../../frontend/e2e/concurrency.mjs): parallel create block, `parallel`, `verifySaved`, `conflict`, `cleanup`, `competing-updates-${round}` stages. | Standalone live-data runner; qa-owned writes, exact inventory protection and 409/stale replay assertions. Not part of npm run test:e2e. |
| G2 | Bounded load smoke | T | [load-smoke.mjs](../../frontend/e2e/load-smoke.mjs): `worker`, `percentile`, `inventory` and top-level 20-user/60-second run. | Reports p95/error counts and validates unchanged inventory; no pre-agreed p95 SLA is enforced. Explicit load approval still required. |
| G3 | Mongo outage/recovery | T | [mongo-outage.mjs](../../frontend/e2e/mongo-outage.mjs): guarded `--approved-stop` entry point, `health`, `sanitized`, `restore`, `inventory`. | Stops/restarts only the resolved project container; must remain opt-in and outside default non-disruptive verification. |
| G4 | Restart/seeder idempotence | P | [restart-idempotence.mjs](../../frontend/e2e/restart-idempotence.mjs): guarded `--approved-metadata` post-restart verifier; [ProductSeederEvidenceTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/product/ProductSeederEvidenceTest.java): `secondRunSkipsOnceTheMockCollectionReportsSeededProducts`, `anyNonemptyCollectionPreventsSeeding`; [mongo-user-metadata.mjs](../../frontend/e2e/support/mongo-user-metadata.mjs): guarded metadata entry point. | Before-state capture/restart orchestration is not committed; the verifier requires ignored g4-baseline.json plus a backend log. Commit a safe baseline phase and isolated restart fixture before claiming fresh-clone reproducibility. |
| H1 | Static analysis | T | [Maven static-analysis profile](../../backend/springreactdemo/pom.xml): `-Pstatic-analysis` SpotBugs/FindSecBugs check; [npm scripts](../../frontend/package.json): `lint:security`; [check-report.test.mjs](../../tools/qa/java-fixtures/check-report.test.mjs): `complete native report passes and every extra finding remains counted`; [review-guard.test.ts](../../frontend/e2e/support/review-guard.test.ts): `reconciles exact per-entry counts while retaining every finding and raw failed-gate exit`. | Scanner definitions/positive controls are committed; accepted finding dispositions and associated evidence are local/manual. Raw gates remain historically failed/disposed, not clean passes or active suppressions. |
| H2 | Passive DAST | P | [security-headers.e2e.ts](../../frontend/e2e/security-headers.e2e.ts): `H2.headers-csp-and-rendering`, `H2.fast-refresh-preserves-state`; [nonce-csp.e2e.ts](../../frontend/e2e/nonce-csp.e2e.ts): `H2.nonce-response-cache-coherence`, `H2.nonce-negative-and-positive-controls`. | CSP/browser regression automation is committed, but the actual bounded ZAP/HAR passive runner and its controls remain in ignored QA storage. These browser tests are not a DAST rescan. |
| H3 | Documentation accuracy | M | Manual/ad-hoc only. README/SECURITY/AGENTS/template content is committed but there is no test comparing the claims against configuration and supported commands. | Add link/command/env-template contract checks without reading real local environment files; retain human review of semantic security claims. |

### I1 codification priorities — proposals only

1. Preserve existing tests and close high-value backend HTTP gaps in I4: explicit alg=none, real login-to-429, unknown-user/wrong-password response equivalence, operator login bodies/typed queries, and exact-origin/method/header CORS preflights. C1, C2 and strict unknown-field rejection already have committed regressions; strengthen precise omissions rather than duplicate or weaken them. Complete B3/B4/B7/C8/C9 edge/error/leak contracts as separately scoped additions.
2. In I2, first show the Testcontainers dependency/configuration/isolation plan. Current required dedicated test URI is safer than a development fallback but does not meet Docker-only/no-database-environment readiness. Do not assume Docker/image prerequisites or download/start anything under I1 approval.
3. In I5/I6, add the approved component tests/coverage separately from browser coverage, and separate Vite-only HMR checks from Node-only nonce/proxy checks. Agree a safe clean-state/limiter strategy before three consecutive suites; do not silently retry, sleep out windows, weaken the limiter or reset the development database.
4. Commit deterministic wrappers for the six manual-only items: A1 tracked/history hygiene, D1 npm audit, D2 Maven SBOM/OSV/outdated checks, D3 secret scanning, F3 bounded performance measurement, and H3 documentation contracts. A1/D3 can share one reviewed implementation. Networked vulnerability audits should be an explicit opt-in workflow, not an unannounced download during normal offline verification. Real scanner services and acceptance judgments are not replaced by parser unit tests.
5. Also preserve portable scripts currently missing for the partial items: non-disruptive A4 preflight, actual D4 production-bundle scan, G4 before-state capture, C9 scoped log capture/scan and H2 bounded passive assessment with positive controls. Selectively migrate sanitized tooling only; never force-add the ignored QA tree, logs, HAR captures or credential-bearing artifacts.
6. I7 should compose the appropriate deterministic suites with nonzero exits. Keep disruptive G3/G4, load tests and networked audits explicitly gated. I8 should place the durable traceability/results summary and commands in root TESTING.md. Human approvals, exact-snapshot dispositions, architectural recommendations and semantic documentation review remain intentionally manual.

Next approval: I2 begins with a read-only fresh-clone readiness/Testcontainers isolation assessment and proposed exact changes. Dependency downloads/image pulls/container operations, production/test configuration edits and failure-path experiments need their applicable approval before execution. Run I2? (yes / skip / stop)

[I2] Backend self-contained readiness assessment - BLOCKED
What I ran: Approved read-only inspection of the roadmap, Git status, Maven manifest/wrapper settings, Spring profile resources, all backend test-context and database-write call sites, seeders and affected documentation/template references. Checked only the default Maven metadata/cache locations visible to this process for Boot 4.1.2 BOM and Testcontainers artifacts; they were not available. No Maven command, build/test, Docker command, application request, fresh clone, network lookup, dependency/image download, real local environment-file inspection or code change occurred. Only this pre-approved report was appended; the existing untracked roadmap was preserved.
Result: Current source does not meet I2's Docker-only/no-database-environment contract. application-test.yml requires MONGODB_TEST_URI; pom.xml has no Testcontainers dependency/wiring. This is a source-based readiness finding, not a newly executed build failure or proof of unavailable Docker. Full I2 verification remains unrun.
Result: Three full Boot contexts require explicit treatment: SpringreactdemoApplicationTests and AuthSecurityIntegrationTest use the test profile; DevApiDocsNotFoundIntegrationTest uses dev and an explicit local Mongo URI. The latter disables product seeding by count and mocks UserRepository, but still creates database-capable Boot infrastructure. Other tests use mocked persistence or in-process MVC/conversion contexts and should stay Docker-free.
Result: Existing product writes/deletes in unit/security tests target mocks; the offline converter uses no live DB reference resolver. No explicit real database deletion/drop was found in current tests. Full Boot contexts can still construct real Mongo clients; test-profile configuration does not prevent a mistaken exported external test URI from addressing development data. Passing context creation alone is not a successful live Mongo ping/round-trip assertion.
Result: Proposed implementation affects the Maven manifest, test profile, three Boot test classes, new shared test-only owned-container wiring/guard and focused isolation/live-Mongo tests, plus README/SECURITY/AGENTS/root example/roadmap documentation updates as approved. Development connection settings and Compose service/volume remain unchanged. Exact managed dependency versions/module coordinates and Spring integration API remain unverified because the expected local metadata is unavailable; do not invent a version or infer that no cache exists anywhere on the machine.
Result: Tracked worktree/index remained unchanged, with only the previously created untracked roadmap. No production data/service or Git mutation. I2 remains BLOCKED pending the narrowed metadata lookup and implementation/execution approvals; I3 is not started.
Likely cause / proposed fix: The backend retains manually supplied test-database configuration rather than an owned ephemeral container connection. Confirm the Boot 4.1.2/Testcontainers compatibility and exact artifact/API details through approved official documentation/BOM metadata, then show the final bounded implementation proposal/diff scope before writing. Replace the default external-URI requirement with mandatory owned-container wiring that fails closed; add a real ping/qa-owned round trip, environment-override isolation and clear unavailable-Docker checks without weakening or skipping existing tests.

### I2 proposed implementation scope — not yet authorized

| Existing/proposed file | Proposed change |
| --- | --- |
| [pom.xml](../../backend/springreactdemo/pom.xml) | Add compatible test-scoped container/Spring integration dependencies only after exact coordinates/managed versions are verified. No production dependency or application-version upgrade. |
| [application-test.yml](../../backend/springreactdemo/src/main/resources/application-test.yml) | Remove the default external test-URI prerequisite in favor of required test-owned connection wiring; preserve disabled automatic indexing and existing security/CORS contracts. No default localhost/development fallback. |
| [SpringreactdemoApplicationTests](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/SpringreactdemoApplicationTests.java) | Attach shared owned-container wiring; retain both existing tests. |
| [AuthSecurityIntegrationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/security/AuthSecurityIntegrationTest.java) | Attach shared wiring without replacing mocks or weakening authentication/validation assertions. |
| [DevApiDocsNotFoundIntegrationTest](../../backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/api/DevApiDocsNotFoundIntegrationTest.java) | Replace the explicit local connection with owned-container wiring while retaining dev-only docs behavior, seeding-disabled guard and mocked user repository. |
| Proposed shared test-support class(es) | Own connection/lifecycle, disable reuse, provide bounded startup/failure handling and prevent external Mongo configuration from redirecting tests. Final file/class names depend on the verified Boot integration mechanism. |
| Proposed isolation/live-Mongo test class(es) | Assert actual container connection/ping, qa-owned persisted product round trip and cleanup, external-URI non-override, mandatory container wiring and actionable unavailable-Docker failure. No destructive development-DB tests. |
| [README](../../README.md), [SECURITY](../../SECURITY.md), [AGENTS](../../AGENTS.md), [root environment example](../../.env.example), [roadmap](../../TEST-CODIFICATION-PLAN.md) | Update database-test prerequisites/commands and I2 status after approved implementation/evidence. Remove obsolete default test-URI instructions/templates rather than rename variables or silently add an alternative external-database mode. Retain dev environment setup and test-profile-only restrictions. |

Proposed evidence sequence, each requiring its applicable approval:

1. Read official Spring Boot/Testcontainers documentation and relevant Maven BOM/POM metadata only. No builds, JAR/tool/image downloads, containers, services or credential access in that lookup. Return exact dependencies/APIs and final implementation scope for approval.
2. Implement approved test/configuration/documentation scope and show the diff before final verification. Preserve every existing test assertion. Ask separately for dependency/image acquisition, bounded owned containers/test ports and any work expected to exceed five minutes.
3. Verify the modified checkout with database environment variables removed and test-owned connections enforced. A dedicated real-Mongo smoke test must ping/read/write only qa-owned isolated data and clean up. Record test counts/coverage/resource cleanup; inspect only safe status/identity comparisons, not connection credentials.
4. Validate external-URI isolation using a harmless sentinel and prove unavailable-Docker behavior using an isolated process/configuration, not by stopping the Docker daemon or existing Mongo. Missing infrastructure must fail clearly without skipping database tests or falling back to another database.
5. After the user manually commits the approved candidate, verify a genuine fresh local clone of that commit with Docker as its only external service. If only an uncommitted-source snapshot is available, label it accurately and leave fresh-clone acceptance pending. Do not create a commit or contact GitHub automatically.

Next approval: Permit read-only official Spring Boot/Testcontainers documentation and Maven BOM/POM metadata lookup over the network? This does not authorize implementation, Maven builds/dependency downloads, Docker access/image pulls or service operations. After lookup, return the exact dependency and implementation proposal for a separate approval; do not proceed to I3.

[I2-METADATA] Dependency and integration API lookup - PASSED
What I ran: Approved read-only official Spring Boot/Testcontainers documentation/API/source lookup, plus HTTPS reads of four public Maven BOM/module POMs into memory: Boot dependencies 4.1.2, Testcontainers BOM 2.0.5, Testcontainers MongoDB 2.0.5 and Boot Testcontainers 4.1.2. Web access to raw Maven metadata was unavailable; direct in-memory retrieval initially hit sandbox DNS restrictions, then succeeded with approved outside-sandbox access. Read only version/coordinate metadata. No Maven command, dependency installation, JAR/image download, Docker access, build/test, service change or credential/local-environment-file access occurred.
Result: Boot 4.1.2 BOM returned HTTP 200, declares testcontainers.version=2.0.5 and imports org.testcontainers:testcontainers-bom. The imported BOM and module POMs confirm org.testcontainers:testcontainers-mongodb:2.0.5 and core Testcontainers transitively. Boot manages org.springframework.boot:spring-boot-testcontainers:4.1.2. All four metadata requests succeeded without writing downloaded artifacts to disk.
Result: Selected approach is a test-only Spring-managed typed MongoDBContainer bean with @ServiceConnection, imported into the three existing full Boot test contexts. Official Boot documentation describes connection-detail priority over URI properties and context-aligned container lifecycle. This avoids a separate JUnit-managed container lifecycle; no Testcontainers JUnit extension dependency is proposed. New container/missing-wiring/override assertions are still required to prove fail-closed behavior, not inferred from annotation choice.
Result: Official Mongo module documentation and version-tagged 2.0.5 source confirm the package org.testcontainers.mongodb.MongoDBContainer and the testcontainers-mongodb artifact name. Propose mongo:7.0.45 to match the repository's existing image, owned temporary storage, explicit no reuse and ephemeral local mapped ports, not the shared Compose service/volume. Container/image compatibility and cleanup remain unexecuted acceptance checks. The tagged cleanup-helper source references testcontainers/ryuk:0.14.0; required support images/socket access must be disclosed and approved before any pull/start.
Result: Lookup substep PASSED only. Full I2 remains BLOCKED pending implementation, dependency/image/resource approvals, actual no-database-environment verification, unavailable-Docker/override checks and user-committed fresh-clone proof. Existing tracked files and the untracked roadmap are unchanged; only this pre-approved ignored report was appended. I3 is not started.

#### I2 verified sources and dependency proposal

- [Boot 4.1.2 dependency BOM](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-dependencies/4.1.2/spring-boot-dependencies-4.1.2.pom) and [managed coordinates](https://docs.spring.io/spring-boot/appendix/dependency-versions/coordinates.html).
- [Testcontainers 2.0.5 BOM](https://repo.maven.apache.org/maven2/org/testcontainers/testcontainers-bom/2.0.5/testcontainers-bom-2.0.5.pom), [Mongo module POM](https://repo.maven.apache.org/maven2/org/testcontainers/testcontainers-mongodb/2.0.5/testcontainers-mongodb-2.0.5.pom) and [Boot integration POM](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-testcontainers/4.1.2/spring-boot-testcontainers-4.1.2.pom).
- [Boot Testcontainers integration](https://docs.spring.io/spring-boot/reference/testing/testcontainers.html), [ServiceConnection API](https://docs.spring.io/spring-boot/api/java/org/springframework/boot/testcontainers/service/connection/ServiceConnection.html), [Mongo module documentation](https://java.testcontainers.org/modules/databases/mongodb/), [pinned Mongo container source](https://raw.githubusercontent.com/testcontainers/testcontainers-java/2.0.5/modules/mongodb/src/main/java/org/testcontainers/mongodb/MongoDBContainer.java), [mapped-port behavior](https://java.testcontainers.org/features/networking/) and [no-reuse rationale](https://java.testcontainers.org/features/reuse/).
- [Pinned cleanup-helper source](https://raw.githubusercontent.com/testcontainers/testcontainers-java/2.0.5/core/src/main/java/org/testcontainers/utility/RyukContainer.java). Do not use the older illustrative image tags on the generic configuration documentation page as version pins.
- Version caution: one unversioned MongoConnectionDetails API page carried a cached 4.1.1 banner. It was not used as authority for the dependency version; the successful version-pinned BOM/module reads and Boot reference/coordinate pages establish the proposal. No library compilation/linkage verification is claimed by this lookup.

| Direct dependency to add | Managed version | Scope |
| --- | --- | --- |
| org.springframework.boot:spring-boot-testcontainers | 4.1.2 | test |
| org.testcontainers:testcontainers-mongodb | 2.0.5 | test |

Omit explicit dependency versions in the project POM so the existing Boot
parent supplies the verified managed versions. No Boot/Java/Maven/database-image
upgrade or production dependency is proposed. The existing JUnit test support
is retained; org.testcontainers:testcontainers-junit-jupiter is managed at
2.0.5 but is unnecessary for the selected Spring-bean lifecycle.

#### I2 bounded implementation proposal — awaiting approval

Existing files to modify:

- Maven manifest and test-profile resource from the prior scope table.
- The three existing Boot test classes, preserving assertions/mocks/dev docs
  restrictions while importing owned-container support and neutralizing stale
  external URI placeholders. Plain removal of the URI requirement is not an
  acceptable solution: missing wiring must fail before a default/local client
  can be used.
- README, SECURITY, AGENTS, the tracked root environment example and roadmap,
  to accurately describe the new test lifecycle, Docker/bootstrap requirements,
  no-environment contract and pending versus proven acceptance evidence. Do
  not read or update real local environment files or production dev settings.

Proposed new files, relative to the backend module:

- src/test/java/com/vaibhav/springreactdemo/support/MongoContainerTestConfiguration.java:
  typed @Bean/@ServiceConnection, pinned existing Mongo image, owned lifecycle,
  bounded startup, no reuse and guarded local connection/storage.
- src/test/java/com/vaibhav/springreactdemo/support/MongoTestIsolationInitializer.java
  and src/test/resources/META-INF/spring.factories: test-classpath-only startup
  guard requiring owned container wiring before real Mongo client creation;
  no production registration.
- src/test/java/com/vaibhav/springreactdemo/support/MongoContainerConfigurationTest.java:
  Docker-free guard/lifecycle configuration regressions, including missing
  wiring and actionable prerequisite failures without skipped tests.
- src/test/java/com/vaibhav/springreactdemo/support/MongoContainerIsolationIntegrationTest.java:
  actual managed connection/ping and non-override using harmless external
  configuration sentinels; no connection to the sentinels or dev database.
- src/test/java/com/vaibhav/springreactdemo/product/MongoProductPersistenceIntegrationTest.java:
  qa-owned real persistence/read/auditing/version round trip with finally cleanup
  and no changes to shared development data.

Proposed named checks include containerConnectionOverridesExternalMongoSettings,
missingContainerWiringFailsBeforeMongoClientCreation,
unavailableDockerHasAnActionableFailureWithoutSkipping,
ownedContainerConnectionRespondsToPing, and
qaOwnedProductRoundTripPreservesAuditingAndVersion. Final implementation must
retain all existing tests; show the actual diff before verification and report
any justified departure from these proposed names/file boundaries.

Implementation/documentation work is estimated at 15-25 minutes and needs
explicit approval for that scope/duration. This proposal does not authorize
compilation, downloads or containers. Afterwards, ask separately for the exact
dependency/image bootstrap and bounded verification operations, including any
ephemeral Mongo/cleanup-helper ports and Docker-socket access. No restart of
the running backend/frontend/Compose Mongo is required merely to edit test
configuration. Genuine fresh-clone acceptance remains after the user's manual
candidate commit, not an agent-created commit or dirty source export.

Next approval: Approve this I2 implementation and listed documentation scope
only (estimated 15-25 minutes)? Show the diff before requesting separate
dependency/image/resource/build verification approval. No implementation,
build/test/container operation or I3 work has started.

[I2] Backend self-contained tests — implementation candidate - BLOCKED
What I ran: Applied the approved test/build-configuration and documentation changes; reviewed official Boot/Testcontainers APIs/source, the diff and Git status; ran git diff --check and requested editor diagnostics. No Maven command, compilation, test execution, Docker access, dependency/image download, service operation or Git mutation was performed.
Result: Added test-scoped spring-boot-testcontainers (Boot-managed 4.1.2) and testcontainers-mongodb (managed 2.0.5). All three existing full Boot contexts now import an owned mongo:7.0.45 service connection; their assertions/mocks are unchanged. Removed the dev-docs test's fixed localhost URI and the test profile's external MONGODB_TEST_URI requirement.
Result: Added test-classpath missing-wiring/client-definition guards, an invalid non-network URI marker, owned-endpoint/settings-order validation, explicit override checks, bounded startup and disabled reuse. New unexecuted regressions cover guard failures, external URI sentinels, actual ping/loopback port binding, and a qa-owned product round trip with auditing/Decimal128/version-conflict assertions and finally cleanup. Pure mocked/unit contexts do not import the container configuration.
Result: Updated README.md, SECURITY.md, AGENTS.md, the tracked root .env.example and TEST-CODIFICATION-PLAN.md with the owned-container lifecycle, no-external-URI contract, acquisition/cleanup side effects and pending evidence. Actual local environment files and credential values were not read or changed. Production Java, dev configuration, Compose and frontend code are unchanged; no application restart is required for these edits.
Result: git diff --check passed and editor diagnostics reported no errors on the changed Java/configuration paths checked. These are static checks, not compilation or runtime proof. A separate .gitignore edit appeared during the turn and was preserved without alteration; the local QA report remains ignored. No claim is made about a fresh dev product count because no database was accessed.
If BLOCKED: Verification/download/container approvals are still required. First propose bounded dependency resolution, test compilation and Docker-free guard tests; separately approve local Docker preflight, all required images/socket/ephemeral ports, full no-database-environment verification, cleanup and the isolated unavailable-Docker path. Default local Docker discovery is the supported prerequisite; arbitrary remote discovery/custom bootstrap code requires a separate isolation review. Genuine fresh-clone proof remains after the user's manual candidate commit. I3 has not started.

[I2-STAGE1] Dependency resolution, test compilation and Docker-free guard tests - PASSED
What I ran: timeout -k 10s 240s ./mvnw -B -ntp -gs target/qa-i2-stage1.vkNII6/settings.xml -s target/qa-i2-stage1.vkNII6/settings.xml -Dtest=MongoContainerConfigurationTest test, from backend/springreactdemo. Temporary ignored settings mirrored all Maven repositories to Maven Central, leaving user settings unchanged. The first wrapper attempt was sandbox-blocked; the approved outside-sandbox retry succeeded. Read the safe Surefire summary and checked Git status/diff whitespace afterwards.
Result: BUILD SUCCESS; total Maven time 43.414 seconds. MongoContainerConfigurationTest: 21 tests, 0 failures, 0 errors, 0 skipped; test elapsed time 1.020 seconds. Expected context-startup warnings are assertions of rejected missing wiring/custom client definitions, not unexpected test failures.
Result: Maven completed the focused test lifecycle, including test compilation. Guard assertions cover missing/wrong owned-container metadata, lazy non-instantiation, explicit custom-client/settings rejection, trailing customizer rejection, external-property masking, prerequisite error handling and local/remote/malformed endpoint classification. They do not contact Mongo or prove the actual Docker-unavailable path.
Result: Maven cache/wrapper/build outputs were updated, with Central-only cache revalidation. Temporary settings contain no secrets and remain under ignored target. No Docker daemon access, image pulls, container/service operations, application database writes, production/test-source edits or Git mutations occurred. Local secret files and actual credential values were not read or printed.
Result: Updated the already-approved README/SECURITY/roadmap status notes with the focused result, preserving the distinction from full verification. Full I2 remains BLOCKED pending read-only Docker preflight, separately approved image/resource/runtime tests, cleanup/no-database-environment verification, actual unavailable-Docker failure evidence and user-committed fresh-clone proof. I3 has not started.
Next approval: Run I2 stage 2, a read-only local Docker preflight to classify the effective endpoint, check daemon availability and identify cached required images? No image pulls, container starts/stops or existing application-service changes are included.

[I2-STAGE2] Read-only Docker and image-cache preflight - PASSED
What I ran: Read the configured container CLI, then bounded one-shot checks using docker context inspect, docker version, docker image inspect and exact-reference docker image ls. Classified only relevant Docker/Testcontainers environment and user-property metadata without printing configuration values. Sandbox daemon access failed; the approved outside-sandbox retry and cache confirmation succeeded.
Result: Effective Docker CLI endpoint is a local Unix socket; the default local Docker socket exists and Docker server 28.5.1 is reachable. No Docker context/host override, Testcontainers host/strategy override, or Docker JVM override in MAVEN_OPTS/JAVA_TOOL_OPTIONS/JDK_JAVA_OPTIONS was found. Testcontainers user properties are absent and cleanup is not disabled via environment.
Result: Exact cache queries confirm mongo:7.0.45 is PRESENT; testcontainers/ryuk:0.14.0 and alpine:3.17 are ABSENT. Missing images are an acquisition prerequisite for later runtime work, not a failed cache-inventory check.
Result: Read-only checks only: no image pulls, container starts/stops, application requests, database writes, production/test-source edits or Git mutations. Secret environment files and actual credentials were not read or printed. Full I2 remains pending live isolation, cleanup, unavailable-Docker and fresh-clone evidence; I3 has not started.
Next approval: Run I2 stage 3, downloading only testcontainers/ryuk:0.14.0 and alpine:3.17 from the Docker registry with a four-minute total bound? This updates local image storage and needs network; it does not start containers or run tests. Owned-container startup, temporary ports, cleanup-helper Docker-socket access/privilege settings and full verification require a separate subsequent approval.

[I2-STAGE3] Download required helper/startup-check images - PASSED
What I ran: An approved outside-sandbox one-shot download with a 240-second outer timeout. Validated Docker endpoint locality, then ran docker pull and local docker image inspect for only testcontainers/ryuk:0.14.0 and alpine:3.17. Raw registry/CLI diagnostics were not printed.
Result: Both approved images were downloaded and confirmed in the local image cache; elapsed time 10.4 seconds. Ryuk registry digest: sha256:7c1a8a9a47c780ed0f983770a662f80deb115d95cce3e2daa3d12115b8cd28f0. Alpine registry digest: sha256:8fc3dacfb6d69da8d44e42390de777e48577085db99aa4e4af35f483eb08b989.
Result: Side effects were network requests to the Docker registry and local image-cache storage only. No containers, tests or application services started/stopped; no database writes, source/config changes or Git mutations occurred. Secret environment files and credential values were not inspected or printed. Full I2 remains pending runtime and fresh-clone evidence.
Next approval: Run I2 stage 4, a four-minute-bounded full Maven clean verify with database environment variables removed, allowing any required Maven Central dependencies and only test-owned Mongo/cleanup containers? This includes temporary container storage/ports, qa-owned isolated fixtures, cleanup-helper Docker-socket access and its default privileged mode, plus owned resource cleanup verification. Existing development services/volumes must remain untouched. Actual unavailable-Docker failure and user-committed fresh-clone checks remain later gates.

[I2-STAGE4] Full backend verification without database environment variables - FAILED
What I ran: A 240-second-bounded one-shot runner invoked Maven clean verify (210-second Maven limit), with -B -ntp, temporary Maven Central-only global/user settings, and -Dspring.test.mockmvc.print=NONE. Removed database-related environment variables plus development password/JWT variables from the child without printing their values. Snapshotted safe project Mongo/Testcontainers metadata before/after, inspected sanitized Surefire summaries and read cached Spring 7.0.10 bean-factory source to diagnose the failure. No source fixes or test reruns occurred.
Result: Maven BUILD FAILURE / exit 1 after 28.197 seconds; runner elapsed 35.3 seconds. Tests run: 289, failures: 0, errors: 25, skipped: 0 (264 successful). Errors by class: AuthSecurityIntegrationTest 19, SpringreactdemoApplicationTests 2, MongoContainerIsolationIntegrationTest 2, MongoProductPersistenceIntegrationTest 1, DevApiDocsNotFoundIntegrationTest 1. Context-failure caching accounts for repeated errors; the live ping/persistence assertions did not execute successfully. Packaging/final JaCoCo report generation were not reached.
Result: The root diagnostic is "Owned Mongo connection guard must be the last settings customizer." Source locations are MongoContainerTestConfiguration.java:53/59/69. Spring's injected DependencyObjectProvider retains the requesting bean name and excludes self references during ordered stream candidate selection. The guard therefore is absent from the stream against which it compares itself. This is a defect in the new test-only wiring, not evidence that Docker/Mongo or existing security assertions are defective. Pure manual-list guard tests still pass but missed this Spring-injection behavior.
Result: Child database environment-variable count was 0. Five test containers were observed starting. One Testcontainers resource remained after the initial bounded cleanup window; the read-only follow-up found 0, without manual removal. The existing project Mongo container's identity/state/start time/health were unchanged. No development database requests or writes were made by this runner; no development services were restarted. Runtime fixtures remain unverified because their Boot context failed before test execution.
Result: Raw Maven output was filtered in memory by the runner; no raw credential/cookie response dumps were printed or saved by it. Real local secret files/credential values were not inspected or printed. Updated the already-approved README/SECURITY/roadmap status notes and this report; production/test source, assertions and Git were not modified. Full I2 remains incomplete; actual unavailable-Docker and user-committed fresh-clone proof remain pending. I3 has not started.
If FAILED: Propose replacing the self-referencing injected ObjectProvider with a bean-factory-created provider that includes the guard, while retaining the last-position and owned-endpoint checks. Add a Docker-free real Spring-context regression for self inclusion/order, preserve negative trailing-customizer/endpoint/missing-wiring assertions, and update documentation. Seek separate approval before applying that test-only fix; show the diff before requesting focused/full rerun approval.

[I2-REMEDIATION] Approved provider correction and wiring regressions - BLOCKED (verification pending)
What I ran: Applied only the approved test-helper/test additions and README/SECURITY/roadmap/report updates. Reviewed Git status/diff and whitespace, and requested editor diagnostics. No compilation, Maven/test run, dependency/image acquisition, Docker access, service operation or Git mutation occurred.
Result: MongoContainerTestConfiguration now receives ConfigurableListableBeanFactory instead of a self-referencing injected ObjectProvider. During customization it obtains the full ordered customizer provider from the factory, including the guard itself. The last-position assertion, owned service/final-settings endpoint validation and all other isolation/startup checks remain intact.
Result: Added three unexecuted regressions in MongoContainerConfigurationTest using AnnotationConfigApplicationContext and the actual guard factory: springWiringIncludesTheGuardAndAcceptsOnlyTheOwnedConnection, springWiringStillRejectsATrailingCustomizer, and springWiringStillRejectsNonOwnedFinalClientSettings. They reproduce injected-provider self exclusion, assert factory-provider inclusion/order, exercise the actual callback, retain negative rejections and verify container.start is never called. Fixtures use mocked container metadata, no Mongo client, and @TestConfiguration to avoid application component scanning. Every existing assertion is retained.
Result: Documentation now distinguishes the earlier 21-test pass and failed 289-test run from this uncompiled/unexecuted correction. Git diff whitespace checks passed and editor diagnostics reported no errors on the changed Java/documentation paths; neither is compilation or test proof. No production Java, runtime YAML, dependency versions, frontend code, credentials or development services were changed. No backend restart is required. Actual secret files were not read or modified.
If BLOCKED: The diff is ready for review. Seek approval for a four-minute-bounded focused Maven guard-suite rerun, including test compilation and any needed Maven Central dependencies, with no Docker/service operations. Request full owned-container verification separately after that result. Full I2 remains incomplete; missing-Docker/fresh-clone checks and I3 remain unstarted.

[I2-FOCUSED-RERUN] Corrected Docker-free guard suite - PASSED
What I ran: A four-minute-bounded one-shot runner invoked ./mvnw -B -ntp -gs target/qa-i2-rerun.bpxXhp/settings.xml -s target/qa-i2-rerun.bpxXhp/settings.xml -Dtest=MongoContainerConfigurationTest test (225-second Maven timeout). Temporary ignored settings restrict repository access to Maven Central. Removed database and development password/JWT environment variables from the child without printing values; filtered Maven output in memory and confirmed the three named regression outcomes from the Surefire XML without printing report contents.
Result: BUILD SUCCESS / exit 0; Maven duration 7.688 seconds, runner elapsed 9.6 seconds. Tests run: 24, failures: 0, errors: 0, skipped: 0; test duration 3.443 seconds. Maven completed the test-compilation and focused test phases.
Result: Confirmed PASSED individually: springWiringIncludesTheGuardAndAcceptsOnlyTheOwnedConnection, springWiringStillRejectsATrailingCustomizer, and springWiringStillRejectsNonOwnedFinalClientSettings. All original guard tests also remain green. This proves the correction in the real Spring-wiring regression fixture, not the full Boot/live-Mongo path.
Result: No Docker access, image pulls, container/service operations, application requests, database writes or Git mutations. Only temporary ignored settings, Maven/build/test outputs and approved documentation/report status updates were written. Secret files and credential values were not inspected or printed; production/test source was not modified during verification. No backend restart is required.
Result: Updated README/SECURITY/roadmap status while retaining the earlier full-build failure. Full I2 remains incomplete pending the corrected full no-database-environment runtime build, actual unavailable-Docker evidence and genuine user-committed fresh-clone proof. I3 has not started.
Next approval: Run the corrected full I2 verification with a four-minute total limit, database environment variables removed, Maven Central dependencies if needed, and only owned Mongo/Ryuk test resources using cached images, temporary ports/storage, cleanup-helper Docker-socket access/default privileged mode and cleanup checks? Existing development services/volumes remain untouched; unavailable-Docker/fresh-clone checks remain separate gates.

[I2-FULL-RERUN] Corrected full backend verification - FAILED
What I ran: A four-minute-bounded one-shot runner invoked ./mvnw -B -ntp with temporary Central-only global/user settings, -Dspring.test.mockmvc.print=NONE, clean verify (205-second Maven limit). Required images were confirmed cached; Docker endpoint locality, project Mongo metadata and Testcontainers resources were checked before/after. Database-related environment variables plus development password/JWT variables were removed from the child without printing values. Inspected sanitized Surefire summaries and cached Boot Mongo/Actuator bytecode metadata read-only. No source fixes or further reruns were applied.
Result: Maven BUILD FAILURE / exit 1 after 27.467 seconds; runner elapsed 39.9 seconds. Tests run: 292, failures: 0, errors: 25, skipped: 0 (267 successful). All 24 focused guard tests passed inside this run. Errors remain AuthSecurityIntegrationTest 19, SpringreactdemoApplicationTests 2, MongoContainerIsolationIntegrationTest 2, MongoProductPersistenceIntegrationTest 1 and DevApiDocsNotFoundIntegrationTest 1. Live isolation/persistence assertions did not execute successfully; packaging/final JaCoCo report were not reached.
Result: Full Boot contexts still reject "Owned Mongo connection guard must be the last settings customizer." Cached Boot 4.1.2 metadata confirms the Mongo command-metrics and connection-pool-metrics settings customizers are lambda beans without Order annotations; they tie with the guard at LOWEST_PRECEDENCE. The provider correction fixed self exclusion, but focused fixtures lacked the actual Actuator auto-configuration and did not exercise this remaining registration-order tie. No guard or native metrics customizer was disabled, and no assertion was weakened.
Result: Maven child database-variable count was 0. Five test containers were observed starting; post-JVM cleanup confirmed 0 new Testcontainers resources remaining. Existing project Mongo identity/state/start time/health were unchanged. No development-service restart, volume operation, application requests or development database writes occurred. No new image-pull command was issued; Maven/build outputs and approved documentation/report status were updated. Real secret files/credential values were not inspected or printed, and raw request/cookie dumps were suppressed.
If FAILED: Propose test-only deterministic late registration of the guard after auto-config definitions, preserving the relative native-customizer behavior and all final-order/owned-endpoint checks. Add a Docker-free regression using the actual Actuator Mongo metrics chain plus a late-customizer negative case; keep all existing tests. Seek approval for that implementation/documentation scope and show its diff before another focused/full rerun. Full I2, actual unavailable-Docker and genuine user-committed fresh-clone proof remain incomplete; I3 has not started.

[I2-ORDERING-REMEDIATION] Approved late registration and Actuator-chain regressions - BLOCKED (verification pending)
What I ran: Applied the approved test-only registration/test additions and README/SECURITY/roadmap/report status updates. Read cached Boot metrics bean signatures/conditions using static bytecode metadata inspection; checked Git status, diff whitespace and editor diagnostics. No compilation, test run, network download, Docker access, service operation or Git mutation occurred.
Result: Added a static BeanFactoryPostProcessor to MongoContainerTestConfiguration. After ordinary/auto-config definitions exist and before singleton creation, it removes/re-registers only the same owned guard definition at the end. It rejects missing/already-instantiated guards without instantiating beans. The guard's bean name is now explicit but unchanged; native customizers retain their definitions/relative order, and existing last-position/owned-endpoint/startup/isolation checks remain unchanged.
Result: Added four unexecuted regressions in MongoContainerConfigurationTest: actuatorMetricsChainRetainsNativeCustomizersAndRunsGuardLast, actuatorMetricsChainStillRejectsACustomizerAddedAfterGuardRegistration, lateRegistrationMovesOnlyTheOwnedDefinitionWithoutCreatingBeans, and lateRegistrationRejectsMissingOrAlreadyInstantiatedGuard. The metrics fixture imports the actual Boot MongoMetricsAutoConfiguration with a local SimpleMeterRegistry, mocked container metadata and no Mongo client/startup. Assertions retain both native customizers/listeners, owned settings and later-customizer rejection. All prior tests/assertions are retained; fixtures remain @TestConfiguration-only.
Result: Static whitespace checks passed and editor diagnostics reported no errors on the edited Java paths. These do not establish compilation or runtime success. Documentation explicitly preserves the prior 21/24 focused results and both failed full builds as history, not verification of this latest registration candidate. Production Java, runtime YAML, dependencies, frontend code, real secret files and development services are unchanged. No application restart is required.
If BLOCKED: Show the registration/test diff and seek approval for a four-minute-bounded focused Maven guard-suite rerun including compilation and Maven Central dependencies if needed, with no Docker/service operations. Request a full owned-container rerun separately after that result. Full I2, actual unavailable-Docker verification and user-committed fresh-clone proof remain incomplete; I3 has not started.

[I2-ORDERING-FOCUSED-RERUN] Registration correction and actual Actuator-chain guard suite - PASSED
What I ran: A four-minute-bounded one-shot runner invoked ./mvnw -B -ntp -gs target/qa-i2-order-rerun.5OmaWb/settings.xml -s target/qa-i2-order-rerun.5OmaWb/settings.xml -Dtest=MongoContainerConfigurationTest test (225-second Maven timeout). Temporary ignored settings restrict repositories to Maven Central. Database/development password/JWT environment variables were removed from the child without printing values; Maven output was filtered in memory. Confirmed the four new named regression outcomes from Surefire XML without printing report contents.
Result: BUILD SUCCESS / exit 0. Tests run: 28, failures: 0, errors: 0, skipped: 0; test duration 5.378 seconds, Maven duration 9.806 seconds, runner elapsed 12.0 seconds. Maven completed test compilation and the focused test phase.
Result: Confirmed PASSED individually: actuatorMetricsChainRetainsNativeCustomizersAndRunsGuardLast, actuatorMetricsChainStillRejectsACustomizerAddedAfterGuardRegistration, lateRegistrationMovesOnlyTheOwnedDefinitionWithoutCreatingBeans, and lateRegistrationRejectsMissingOrAlreadyInstantiatedGuard. Native command/pool listeners remain installed, later customizers are still rejected, metadata movement preserves other definitions/order without instantiation, and missing/already-created guards fail. All previous guard assertions remain green.
Result: No Docker access, image pulls, container/service operations, application requests, database writes, production/test-source edits or Git mutations occurred. Temporary ignored settings and Maven/build/test outputs were written; approved README/SECURITY/roadmap/report statuses were updated. Secret files/credential values were not inspected or printed. No application restart is required.
Result: This passes the latest candidate's Docker-free suite, not the full Boot/live-Mongo path. Both full-build failures remain in history. Full I2 remains incomplete pending the latest full no-database-environment runtime verification, actual unavailable-Docker evidence and genuine user-committed fresh-clone proof. I3 has not started.
Next approval: Run the latest full I2 clean verify with a four-minute total bound, database environment variables removed, Maven Central dependencies if needed and only cached owned Mongo/Ryuk test resources? This includes temporary ports/storage, cleanup-helper Docker-socket access/default privileged mode and cleanup verification; existing development services/volumes remain untouched. Actual unavailable-Docker and fresh-clone checks remain separate gates.

[I2-ORDERING-FULL-RERUN] Latest full backend verification without database environment variables - PASSED
What I ran: A four-minute-bounded one-shot runner invoked ./mvnw -B -ntp with temporary Central-only global/user settings, -Dspring.test.mockmvc.print=NONE, clean verify (205-second Maven limit). Confirmed required images cached and local Docker endpoint, recorded safe project Mongo/Testcontainers metadata before/after, removed database and development password/JWT variables from the child without printing values, filtered output in memory and checked selected Surefire outcomes/artifact existence without exposing report bodies. No source fixes or extra test reruns occurred.
Result: BUILD SUCCESS / exit 0. Tests run: 296, failures: 0, errors: 0, skipped: 0; Maven duration 41.129 seconds, runner elapsed 48.3 seconds. Packaging/repackaging and JaCoCo report generation completed (35 application classes); nonempty application JAR and JaCoCo HTML/XML were confirmed. Coverage thresholds/analysis remain I3 scope, not performed here.
Result: Confirmed PASSED individually: ownedContainerConnectionRespondsToPing, containerConnectionOverridesExternalMongoSettings and qaOwnedProductRoundTripPreservesAuditingAndVersion. Thus live owned Mongo connectivity, isolated database/loopback ephemeral port binding, external-URI sentinel non-override, Decimal128/collections/auditing/version behavior, stale-write rejection and qa-owned fixture cleanup ran successfully. All 28 guard tests plus existing security/API/service/validation/docs tests passed; no assertions were removed or skipped.
Result: Child database-variable count was 0; baseline Testcontainers resource count 0, five test containers observed starting, post-JVM new resource count 0. Existing project Mongo identity/state/start time/health were unchanged. No development-service restarts, named-volume operations, application requests or development database writes occurred. Real secret files and credential values were not inspected or printed; raw request/cookie dumps were suppressed. Only owned test resources, Maven/build artifacts and approved documentation/report updates changed. No Git mutations or production/test-source edits occurred during this verification.
Result: Updated AGENTS/README/SECURITY/roadmap/report to record this working-tree pass while retaining both earlier full failures. Full I2 remains incomplete: actual unavailable-Docker failure evidence and genuine fresh-clone proof using the user's manually committed candidate are still pending. I3 has not started.
Next approval: Run a read-only unavailable-Docker isolation preflight to inspect existing sandbox/namespace tooling and propose an exact bounded child-process check? No installs, namespace launch, daemon/container stops or application-service changes are included. Never stop the user's Docker daemon/Mongo to simulate the failure; approve actual isolated failure-path execution separately after the plan.

[I2-ISOLATION-PREFLIGHT] Read-only unavailable-Docker tooling/policy inventory - PASSED
What I ran: Read the QA/project/security rules and Git status; inspected executable presence, bwrap/unshare/timeout versions and bwrap help, numeric namespace/AppArmor/process-policy flags, standard Bubblewrap AppArmor profile-file presence, Maven/JDK/cache/runtime-path presence, and the tracked wrapper's cache/environment logic. Host-only reads used approved outside-sandbox access. No namespace, Docker command, Java application, Maven build, test, install or download ran.
Result: Bubblewrap 0.11.1 and unshare 2.41.3 are installed. Required user/PID/network namespace, read-only/writable bind, temporary-filesystem, clear-environment, capability-drop, parent-exit/session and proc/dev options are supported. Maven 3.10.0 has one cached executable distribution; repository/Testcontainers cache and Java 25 runtime paths exist. Firejail is absent but is not required for the proposed Bubblewrap route.
Result: unprivileged_userns_clone=1 and max_user_namespaces=47632; AppArmor unprivileged-userns restriction=1. Standard bwrap/bubblewrap profile files are absent. The inspected host process had NoNewPrivs=0 and Seccomp=0. These observations do not prove or disprove actual Bubblewrap permission; no namespace launch was attempted. Actual missing-Docker failure is still unverified.
Result: No services, namespaces, containers, network requests, secrets or source/configuration changes. Only the pre-approved QA report and roadmap status/plan were updated. The 296-test working-tree pass is retained; genuine fresh-clone proof and actual unavailable-Docker evidence still prevent full I2 completion. I3 has not started.
Next approval: Run only a 15-second capability probe: timeout 15s bwrap --unshare-user --unshare-pid --unshare-net --die-with-parent --new-session --cap-drop ALL --clearenv --ro-bind /usr /usr --symlink usr/bin /bin --symlink usr/lib /lib --symlink usr/lib64 /lib64 --proc /proc --dev /dev --tmpfs /tmp -- /usr/bin/true. This creates temporary child namespaces/mounts only, binds no project/home/Docker sockets and invokes no Maven/Docker commands or services. If denied, stop without changing host AppArmor/sysctls or weakening isolation; propose an alternative separately. Actual offline Maven failure-path execution requires a later approval and an exact mount/output/command plan.

[I2-CAPABILITY-PROBE] Private namespace capability - PASSED
What I ran: timeout 15s bwrap --unshare-user --unshare-pid --unshare-net --die-with-parent --new-session --cap-drop ALL --clearenv --ro-bind /usr /usr --symlink usr/bin /bin --symlink usr/lib /lib --symlink usr/lib64 /lib64 --proc /proc --dev /dev --tmpfs /tmp -- /usr/bin/true, using approved outside-editor-sandbox access. Read project/QA/security rules and checked Git status; updated only this pre-approved report and the roadmap.
Result: Process exited 0 immediately, with no stdout/stderr. User/PID/network namespace creation and the specified minimal mounts succeeded under the current host policy; no policy changes were needed.
Result: No Maven/Docker commands, downloads, container/service operations, application requests or database writes occurred. No project/home/Docker socket was bound into the probe; no secret files or credential values were inspected. Temporary namespaces ended with the process. Existing working-tree changes were preserved; no Git mutations occurred.
Result: This is a capability result only. The 296-test working-tree pass remains valid; actual unavailable-Docker build-failure evidence and user-committed fresh-clone verification are the two remaining I2 acceptance checks. I3 has not started.
Next approval: Run I2-DOCKER-UNAVAILABLE, a maximum three-minute offline scoped Maven test of MongoContainerIsolationIntegrationTest inside private namespaces, using only read-only source/runtime/cached Maven inputs, temporary writable build/home paths and secret-free settings? Clear the child environment and verify sockets/host networking are absent before Maven. Command: ./mvnw -o -B -ntp -gs /qa/settings.xml -s /qa/settings.xml -Dmaven.repo.local=/qa-cache/repository -Dspring.test.mockmvc.print=NONE -Dtest=MongoContainerIsolationIntegrationTest test. An expected nonzero exit counts as PASSED only if caused by the clear missing-Docker prerequisite, never a bootstrap/cache/compilation problem or skipped tests. No network, downloads, Docker commands, container starts or existing-service changes; writes limited to temporary verification files and approved QA documentation. Fresh-clone verification remains a later gate after the user's manual candidate commit.

[I2-DOCKER-UNAVAILABLE] Isolated offline missing-Docker check - BLOCKED
What I ran: timeout -k 5s 180s node backend/springreactdemo/target/qa-i2-negative-runner.mjs. The runner launched private Bubblewrap namespaces with a 165-second bound, explicit runtime/read-only source/cache inputs, cleared environment, temporary writable target/home and pre-Maven isolation checks. A read-only follow-up counted temporary output entries. No automatic retry occurred.
Result: Child/runner exit 2 in approximately 0.13 seconds; reported an isolation/bootstrap prerequisite failure before Maven started. The temporary Maven output directory contains 0 entries and no Surefire reports. No tests executed; the expected Docker-required build failure is not established.
Result: Exact failing guard is unknown because the wrapper intentionally suppressed raw diagnostics. This does not invalidate the earlier capability probe or the 296-test working-tree pass. Actual unavailable-Docker evidence and user-committed fresh-clone verification remain the two pending I2 acceptance checks; I3 has not started.
Result: No Maven execution, Docker commands, downloads, container/service changes, application traffic or database writes occurred. Real secret files and credential values were not read or printed. Created only temporary verification scripts/settings/output directory and updated the approved QA report/roadmap; no production/test source or Git mutations. Existing working-tree edits were preserved.
If BLOCKED: Likely cause is a namespace/filesystem/environment prerequisite check in the temporary harness, not an application defect; the exact condition is unconfirmed. Propose adding fixed-label-only guard diagnostics, preserving every isolation check and printing no values or raw diagnostics, then one three-minute-bounded retry. Do not loosen an allowlist, expose sockets/network, change host policy or modify application code without evidence and separate approval.
Next approval: Run I2-DOCKER-UNAVAILABLE diagnostic retry (yes / skip / stop)? Scope is temporary-harness fixed-label diagnostics plus one isolated offline retry; if the preflight succeeds, proceed with the already-specified scoped Maven test. No installs/network/Docker commands/service changes. If a guard still fails, stop and report its safe label rather than weakening it.

[I2-DOCKER-UNAVAILABLE-DIAGNOSTIC] Fixed-label diagnostic retry - BLOCKED
What I ran: Added only a fixed-message allowlist to the temporary harness exception handler, then ran timeout -k 5s 180s node backend/springreactdemo/target/qa-i2-negative-runner.mjs once. Read the installed bwrap manual afterward; no further namespace/test retry occurred.
Result: Exit 2 in approximately 0.13 seconds, before Maven. Fixed diagnostic: "unexpected inherited environment". Namespace separation, absent host paths/sockets and loopback-only interface checks occur earlier and did not fail. No Maven/test execution occurred; missing-Docker acceptance remains unverified.
Result: The installed bwrap manual states that --clearenv unsets all environment variables except PWD and subsequent --setenv entries. The harness allows only its five explicit variables, not PWD, explaining a launcher/environment-contract mismatch. No environment values, secret files or credentials were inspected or printed; the full unexpected-key set was not dumped.
Result: All guards/allowlists/mounts remain unchanged; only fixed-label diagnostic handling and approved roadmap/report updates changed. No network, downloads, Docker commands, containers, services, application traffic, database writes, production/test-source edits or Git mutations. The earlier 296-test pass remains unchanged; actual unavailable-Docker and user-committed fresh-clone proof are still pending.
If BLOCKED: Propose /usr/bin/env -i at child entry with only the existing five fixed PATH/JAVA_HOME/MAVEN_USER_HOME/MAVEN_OPTS/LANG assignments. This removes the launcher-added working-directory variable without widening the allowlist or weakening any isolation check. Do not apply or rerun without approval.
Next approval: Apply that temporary-launcher-only environment correction and run one three-minute-bounded isolated offline retry (yes / skip / stop)? No installs/downloads, Docker access, host policy changes or service operations. If preflight succeeds, run the already-specified scoped integration test; a valid pass still requires the exact actionable missing-Docker failure, not a bootstrap/cache problem or skipped tests.

[I2-DOCKER-UNAVAILABLE-ENV-RERUN] Explicit environment correction and offline retry - BLOCKED
What I ran: Applied only the approved /usr/bin/env -i entry-point correction to the temporary runner, retaining its five fixed variables and every existing guard. Ran timeout -k 5s 180s node backend/springreactdemo/target/qa-i2-negative-runner.mjs once. Counted temporary output entries afterward without reading raw reports/logs or rerunning Maven.
Result: All pre-Maven isolation checks passed: distinct private network/PID namespaces, loopback-only interfaces, absent host sockets/home, strict environment allowlist and zero database/credential variables. Thus the earlier launcher/PWD mismatch is resolved without widening the allowlist or changing mounts/host policy.
Result: Maven exited 1 after 1.6 seconds, before compilation or Surefire. Safe cause-class evidence: java.lang.IllegalStateException. Expected actionable Docker-required message was absent. Temporary output entries: 0; Surefire reports present: false. Offline-cache-miss, compilation-error and timeout diagnostic flags were false, but the flags do not establish a root cause. Runner exit 2 correctly classifies this as BLOCKED rather than passing the negative test.
Result: No tests, downloads, Docker commands, containers, service changes, application requests or database writes occurred. Real secret files/credential values were not read or printed; raw Maven output was filtered in memory, not saved. Changes were limited to the temporary launcher and approved roadmap/report updates. Existing source/user edits/Git state were preserved; the 296-test working-tree pass remains unchanged.
If BLOCKED: An isolated Maven bootstrap prerequisite failed; the exact cause is not yet established and must not be reported as a Docker-required rejection. Propose safe fixed error-category diagnostics and evidence-based correction confined to temporary harness paths/cache handling, followed by this same scoped check. Preserve all isolation guards, read-only source/host caches and existing service/policy boundaries. No application changes are proposed.
Next approval: Run I2 temporary-harness bootstrap diagnosis/correction and rerun the same offline check within the existing safety limits (yes / skip / stop)? Each execution remains capped at three minutes, with no raw diagnostic values, downloads, host networking/Docker access, service changes, host-policy changes or production/test-source changes. Actual unavailable-Docker evidence and user-committed fresh-clone verification are still the two remaining I2 acceptance checks.

[I2-DOCKER-UNAVAILABLE] Bootstrap correction and actual missing-Docker verification - PASSED
What I ran: Added fixed error-category and class/method-symbol diagnostics to the temporary harness; ran one bounded diagnostic attempt, which confirmed permission-denied/file-lock categories. Copied the existing 411 MB Maven artifact repository to a task-owned temporary directory (90-second copy limit), mounted only that copy writable, kept the original cache/runtime/source read-only and every isolation guard unchanged, then ran timeout -k 5s 180s node backend/springreactdemo/target/qa-i2-negative-runner.mjs. Scoped Maven command: ./mvnw -o -B -ntp -e -gs /qa/settings.xml -s /qa/settings.xml -Dmaven.repo.local=/qa-cache/repository -Duser.home=/qa/home -Dspring.test.mockmvc.print=NONE -Dtest=MongoContainerIsolationIntegrationTest test (140-second Maven limit). Raw output stayed in memory; a read-only follow-up confirmed only safe Surefire counters/message presence and temporary-directory ownership metadata.
Result: All isolation checks passed: private network/PID namespaces, only loopback, no host Docker/containerd sockets or home, strict five-variable environment and zero database/credential variables. With the writable copied cache, Maven reached integration-test execution and exited 1 after 13.4 seconds with the exact actionable Docker-required message present in output and Surefire error evidence. The negative-check runner exited 0. This is the expected failure and a PASSED negative check, not an ordinary successful Maven build.
Result: Surefire: 2 tests, 0 assertion failures, 2 expected context-startup errors, 0 skipped. Named tests: containerConnectionOverridesExternalMongoSettings and ownedContainerConnectionRespondsToPing. Both reject context startup rather than skipping or selecting an external database. The preceding bootstrap diagnostic still failed before tests (1.7 seconds) and is retained as harness history, not relabeled as acceptance evidence.
Result: Temporary-harness root causes were Bubblewrap retaining PWD despite --clearenv, and Maven's file-lock permission failure with a read-only artifact cache. env -i plus a writable scratch artifact copy resolved them without weakening any check or modifying the original cache. No downloads, Docker commands, containers, development-service operations, application requests, database writes, production/test-source changes or Git mutations occurred. Actual secret files/credential values were not read or printed. Approved AGENTS/README/SECURITY/roadmap/report status notes were updated.
Result: The earlier 296-test full working-tree pass remains unchanged. Actual unavailable-Docker acceptance is complete; only genuine fresh-clone verification of the user's manually committed candidate remains for I2. I3 has not started. Removed only the disposable cache copy after validating its exact path, directory type and ownership; it can be recreated from the unchanged original cache. Negative-test reports remain in the separate temporary output directory.
Next approval: Prepare the manual candidate-commit handoff and fresh-clone verification plan (yes / skip / stop)? The user controls commits; fresh-clone execution requires a separately approved full verify with local Docker/owned test containers and no database environment variables. No fresh clone, commit or additional build was performed here.

[I2-HANDOFF] Manual candidate-commit commands and fresh-clone plan - PASSED
What I ran: Read-only git status, staged-path list, diff statistics, the independent .gitignore diff, current commit, exact new support/resource filenames and git diff --check. Prepared explicit manual staging/commit commands and the remaining fresh-clone verification plan; appended only this pre-approved QA summary. No stage/commit/push/clone/build/container/service operation ran.
Result: Branch showcase-app; current HEAD 0cf1894. Staging area is empty and whitespace checks pass. The intended I2 candidate comprises the approved backend dependency/test-profile changes, existing/new test wiring and regressions, environment template and root documentation/roadmap. Temporary scripts, generated output, actual environment files and ignored QA reports are excluded.
Result: Preserved and excluded the independent .gitignore edit. Its !docs/qa/*.md exception does not re-include files under the ignored docs parent; this report remains intentionally local. No ignore-rule correction was applied or silently included in the candidate.
Result: Only genuine fresh-clone verification remains for I2. After the user's manual commit, record the exact candidate SHA, create an isolated local clone of that committed branch without copying ignored files, then separately approve a full clean verify with Java 25/local Docker and database/development-credential variables removed from the child. Use cached tooling/images with no unapproved downloads; verify tests/package/JaCoCo and owned-container cleanup while preserving development Mongo/services. The earlier working-tree and negative-path results are not substitutes for that proof.
Next approval: User manually commits the listed candidate and supplies the commit SHA, then approves I2-FRESH-CLONE (yes / skip / stop). This plan is not execution approval; no push/PR/merge is needed to test the local committed candidate. I3 has not started.

[I2-FRESH-CLONE] Full backend verification of the committed candidate - PASSED
What I ran: Verified user commit 9e38c620675465b4e6df3f9217ced6152a31ec9e on showcase-app and the source checkout's sole independent .gitignore edit. Read configured container CLI and checked default local Unix Docker, cached Mongo/Ryuk/Alpine images and safe resource metadata. Created a genuine local clone using git clone --no-local --no-hardlinks --single-branch --branch showcase-app, verified its exact SHA/initial clean state and absence of copied runtime environment/build/QA files. Ran a four-minute-bounded one-shot runner with database/development-credential/configuration overrides absent from the child: ./mvnw -o -B -ntp -gs <explicit secret-free settings> -s <same settings> -Dspring.test.mockmvc.print=NONE clean verify (185-second Maven timeout). Filtered raw output in memory, aggregated safe Surefire counters/named outcomes and checked artifacts/cleanup/preservation without exposing raw reports, values or logs.
Result: BUILD SUCCESS / Maven exit 0; 296 tests, 0 failures, 0 errors, 0 skipped. Maven duration 36.859 seconds; overall runner 47.9 seconds. Fresh clone: /tmp/qa-i2-fresh-clone-N2fIW0/repository. Exact candidate SHA matched; clone started clean, no prior target/runtime environment/local QA files were copied, and tracked/untracked status remained clean after the build apart from ignored outputs. Java 25 selected; child database-variable count 0 and development-credential/JWT/configuration override count 0.
Result: Confirmed PASSED individually: ownedContainerConnectionRespondsToPing, containerConnectionOverridesExternalMongoSettings and qaOwnedProductRoundTripPreservesAuditingAndVersion. All 28 guard regressions and existing service/security/API/docs tests passed. Application JAR/repackaging plus nonempty JaCoCo HTML/XML reports completed (35 application classes); coverage percentages/thresholds were not analyzed or enforced here.
Result: Baseline Testcontainers resources 0; five containers observed starting; post-JVM new resources 0. Existing development Mongo container identity/state/start time/health were unchanged. No dependency/image downloads, application-service restarts, development-database requests/writes or named-volume operations occurred. Test fixtures were confined to owned Mongo instances and cleaned up. Actual secret files/credential values were not read or printed; no source/test code changes, original-repository Git mutations, pushes or agent commits occurred. Temporary clone/build artifacts remain available for coverage review; approved status-documentation updates are separate uncommitted changes in the source checkout.
Result: An initial preflight stopped before cloning because the user Testcontainers discovery-cache file existed. A read-only classification confirmed exactly one standard local Unix-socket strategy entry; only that exact known cache entry was accepted by the temporary harness, while other overrides still block. No configuration values were printed and no user configuration was edited. This resolved a preflight prerequisite without weakening Mongo/endpoint/order guards. All I2 acceptance checks are now complete; I2 status PASSED. I3 has not started.
Next approval: Run I3 read-only analysis of the generated JaCoCo report for service/controller/security coverage and propose realistic thresholds (yes / skip / stop)? No build, downloads, containers, code changes or threshold enforcement are included. Any threshold enforcement requires separate approval after reviewing the measured baseline.

[I3] Backend coverage baseline and proposed gates - PASSED
What I ran: Read the existing JaCoCo 0.8.16 XML from /tmp/qa-i2-fresh-clone-N2fIW0/repository/backend/springreactdemo/target/site/jacoco/jacoco.xml, confirmed clone HEAD 9e38c620675465b4e6df3f9217ced6152a31ec9e and clean tracked/untracked status, inspected the existing Maven coverage executions and source annotations/selected uncovered methods. Parsed XML locally without fetching its external DTD, used direct class/package/report counters (not nested method/source counters), summed covered/missed counts and reconciled all class counters against report totals. No build, tests, network, installation or service/container operation ran; only this pre-approved local QA summary was written.
Result: JaCoCo is already configured with prepare-agent/report and HTML/XML output; no new dependency/plugin setup is needed and no JaCoCo coverage check goal is currently configured. Whole reported backend: instructions 3099/3310 (93.63%), lines 634/672 (94.35%), branches 222/266 (83.46%), methods 179/187 (95.72%). Existing full-build evidence is 296 passing tests; coverage is execution evidence, not proof of assertion quality or complete security requirements.
Result: Logical service group (ProductService, AuthService, DatabaseUserDetailsService): instructions 455/548 (83.03%), lines 98/112 (87.50%), branches 45/58 (77.59%). Logical controller group (ProductController, AuthController, AppTestController): instructions 246/247 (99.60%), lines 57/57 (100.00%), branches 11/12 (91.67%). Actual security package: instructions 1112/1212 (91.75%), lines 244/261 (93.49%), branches 68/90 (75.56%). The repository is feature-packaged, not split into service/controller packages; these annotation-based role groups overlap the security package and must not be added together. No classes or counters were excluded to improve these numbers; no-branch code is N/A rather than 100% branch coverage.
Result: ProductService is the weakest service: instructions 308/396 (77.78%), lines 58/72 (80.56%), branches 41/54 (75.93%). Its getById and getStats methods are wholly uncovered, and search/filter edge branches remain missing. LoginRateLimiter: lines 28/38 (73.68%), branches 15/22 (68.18%); removeExpiredClients and its predicate are uncovered. SecurityConfiguration: lines 83/89 (93.26%), branches 10/18 (55.56%), with missing signing-key startup rejection and CORS configuration branches. AuthService is 100% for instructions/lines/branches; DatabaseUserDetailsService lines are 100% but its missing-user supplier is unexecuted. AuthController has 100% lines but only 75% branches; therefore an 80%-per-controller branch gate would not currently pass. These are proposed follow-up test priorities, not authorization to add tests now.
Result: Proposed enforceable Maven gates, not applied: entire backend BUNDLE LINE >= 0.80 and BRANCH >= 0.80; each of the three named services and three named controllers CLASS LINE >= 0.80; security PACKAGE LINE >= 0.80 and BRANCH >= 0.75. The security branch threshold is its current 75.56% rounded down, not an asserted 80% baseline. All proposed gates pass the measured report without exclusions. Do not interpret package-level security gating as 80% line coverage for every security class: LoginRateLimiter is below that. Keep this distinction explicit and improve its tests before proposing a stricter class-level rule. No thresholds, API behavior, tests, source, Git staging/commits or existing user changes were modified.

Coverage package details (instruction / line / branch percentages; N/A means no reported branch counter):

| Package under com.vaibhav.springreactdemo | Instruction | Line | Branch |
| --- | ---: | ---: | ---: |
| product | 92.58% | 94.21% | 84.09% |
| product.dto | 100.00% | 100.00% | N/A |
| product.validation | 96.82% | 92.31% | 82.50% |
| security | 91.75% | 93.49% | 75.56% |
| api | 98.44% | 97.96% | 96.67% |
| common | 100.00% | 100.00% | 100.00% |
| config | 100.00% | 100.00% | N/A |
| user | 89.66% | 90.91% | N/A |
| base package | 77.27% | 75.00% | N/A |

Next approval: Implement only those proposed JaCoCo check rules in backend/springreactdemo/pom.xml and document the exact metrics/scopes/baseline in README.md and TEST-CODIFICATION-PLAN.md (yes / skip / stop)? Show the diff before asking separately for full verification/owned-container execution. No threshold implementation, new tests, build or I4 execution has started. Declining enforcement does not change the reported baseline/proposal result.

[I3-GATE-CONFIG] Approved coverage-gate configuration and documentation - PASSED (static checks only)
What I ran: Added the approved jacoco-check execution to backend/springreactdemo/pom.xml and updated README.md plus TEST-CODIFICATION-PLAN.md. Inspected cached JaCoCo 0.8.16 plugin/checker naming and failure metadata with unzip/javap, reviewed the exact POM/documentation diffs, ran git diff --check, requested POM editor diagnostics and performed an offline Node structural/rule-selection/baseline comparison against the existing fresh-clone JaCoCo XML. No Maven/plugin goal, compilation, tests, downloads, Docker/container/service operations or Git mutations ran.
Result: POM adds 64 lines: check runs after report in verify, with haltOnFailure=true. Three rules implement exactly the approved minima: entire backend BUNDLE LINE/BRANCH >=0.80; CLASS LINE >=0.80 individually for ProductService, AuthService, DatabaseUserDetailsService, ProductController, AuthController and AppTestController; exact security PACKAGE LINE >=0.80 and BRANCH >=0.75. Rule-level class/package includes only select those additional checks; the bundle/report retains all analyzed code, with no exclusions or suppressions.
Result: Static checks passed: matched XML tag structure, unchanged JaCoCo version, execution order/phase/goal, explicit failure setting, three exact rules and thresholds, all six current annotated service/controller classes, one exact security package and ten individual counter comparisons. Every configured minimum is satisfied by the existing 9e38c62 baseline report. POM editor diagnostics reported no errors and git diff --check passed. These checks do not prove Maven has executed the new goal; the prior 296-test build predates this configuration.
Result: README documents baseline metrics, exact gate scopes, role/package overlap, the need to add future service/controller classes to the explicit rule list, existing uncovered paths and pending runtime verification. Roadmap records baseline/approval/implementation separately from execution. Only the approved POM/docs and this pre-approved local QA report changed; existing I2 documentation changes and the unrelated .gitignore edit were preserved. No production/test source, dependencies, assertions or runtime configuration changed; no backend restart is required.
Result: Full verification of the new coverage-check execution remains pending approval. I4 has not started. Do not mark the Maven gate runtime-verified or claim a new passing test run from this static comparison.
Next approval: Run I3 full offline ./mvnw clean verify with a four-minute total bound, database/development-credential/configuration overrides removed from the child, and only cached owned Mongo/Ryuk test resources (yes / skip / stop)? Allow ephemeral owned ports/storage, the cleanup helper's default Docker-socket access/privileged mode and owned cleanup checks. Confirm the new jacoco-check goal actually executes and passes, existing tests remain green and development Mongo identity/state/start time/health stay unchanged. No downloads or existing-service restarts/stops; stop and report any missing prerequisite instead of acquiring it. Show the diff before execution; no additional threshold/test/source changes are included.

[I3-FULL-VERIFY] Full backend verification with approved coverage gates - PASSED
What I ran: A four-minute-bounded one-shot runner invoked ./mvnw -o -B -ntp -gs <explicit secret-free settings> -s <same settings> -Dspring.test.mockmvc.print=NONE clean verify from backend/springreactdemo (185-second Maven timeout). Checked local Unix Docker/default discovery and exact cached Mongo/Ryuk/Alpine images, excluded database/development-credential/JWT/configuration environment overrides from the child, filtered Maven output in memory, aggregated safe Surefire counters/named outcomes, checked JAR/JaCoCo artifacts and actual gate log markers, and compared safe Docker metadata plus source status/modified-file hashes before/after. Read only new report coverage counters afterward; no code/threshold corrections or extra test reruns occurred.
Result: BUILD SUCCESS / Maven exit 0. Tests: 296, failures 0, errors 0, skipped 0. Maven time 36.694 seconds; runner time 47.6 seconds. Confirmed actual jacoco:0.8.16:check (jacoco-check) execution and the fixed success message "All coverage checks have been met." All three approved scope rules passed without exclusions, weakened tests or lower thresholds. This is new working-tree execution evidence, not a re-use of the older 9e38c62 fresh-clone baseline.
Result: Live owned Mongo ping/endpoint isolation and product persistence/auditing/version/conflict/fixture-cleanup regressions passed individually. Application JAR/repackaging and nonempty JaCoCo HTML/XML completed (35 application classes). New report: backend instructions 3099/3310 (93.63%), lines 634/672 (94.35%), branches 222/266 (83.46%); security instructions 1112/1212 (91.75%), lines 244/261 (93.49%), branches 68/90 (75.56%). Percentages are unchanged from the measured baseline; the important new proof is actual gate execution.
Result: Child database-variable count 0 and development-credential/JWT/configuration override count 0. Baseline Testcontainers resources 0; five containers observed starting, post-JVM new resources 0. Development Mongo identity/state/start time/health were unchanged. Original branch HEAD/status and hashes of existing modified files, including the unrelated .gitignore edit, were unchanged by the build. No downloads, development-service restarts/stops, development-database requests/writes, named-volume operations, real secret-file reads, credential output or Git mutations occurred. Writes were limited to build/cache/test artifacts, ignored sanitized QA helpers/settings and approved documentation/report status updates.
Result: I3 is complete with PASSED status: JaCoCo was already present, baseline/real gaps were reported, thresholds were separately approved, the exact build configuration/docs were implemented and full verification passed. README/roadmap now record runtime success; existing I2 documentation edits remain uncommitted and preserved. No application restart is required. I4 has not started.
Next approval: Run I4 read-only gap assessment and exact proposed security-regression test list for uncovered C1-C8 requirements (yes / skip / stop)? Inspect committed tests/source and available coverage, then present the test list and obtain separate approval before adding tests. No test implementation, build, network, Docker/service operations or production changes are included in that assessment.

[I4-ASSESSMENT] Committed security-regression gaps and implementation proposal - PASSED
What I ran: Read the project/QA/security rules, committed backend security/API/product tests and implementation, selected tracked YAML property names/values excluding credential configuration, and safe counters from the existing I3 Surefire reports. Confirmed relevant tests are tracked and there are no uncommitted production/test Java edits. Compared assertions and mock boundaries with C1-C8; no tests, builds, application requests, network calls, Docker commands or service operations ran. Only this pre-approved QA report was updated.
Result: The last I3 run has 171 passing cases across the six security test classes: AuthSecurityIntegrationTest 19, CookieSecurityContractTest 46, SecurityAccessMatrixTest 91, LoginRateLimiterTest 3, SecurityComponentConstructionTest 11 and SecurityConfigurationTest 1. These are inspected prior-run results, not a new run. Preserve all existing 296 cases, including the complete 64-combination route/identity matrix, typed ProblemDetail contracts and strict product unknown-field checks.
Result: Existing coverage is substantial for C1, C2, signed-token parts of C3 and request-rejection parts of C6. Specific remaining gaps are unsigned alg=none, full login-path throttling and credential-error equivalence, login-body operator injection, typed/literal query boundaries, exact CORS preflights, application response headers/health details and an HTTP-to-real-owned-Mongo write contract. Mocking ProductService/UserRepository in current MVC tests is appropriate for authorization but does not prove persistence remains unchanged after rejection.
Result: Proposed work is tests only, in the three separately gated batches below, plus explicitly approved documentation. New synthetic credentials/JWTs/CSRF material must be generated at runtime, never copied from development variables or literal credential files, printed, included in assertion failure values, captured by MockMvc printing or saved in reports. All new full Boot contexts must retain the I2 initializer and owned Mongo import. Real product fixtures must be qa-prefixed, confined to the owned test database and cleaned in finally blocks; no development database requests or count resets are proposed.
Result: Important boundaries: numeric query-conversion sanitization is currently not asserted; the generic exception handler makes a 500 fall-through a risk to test, not an observed failure in this read-only review. New cases must require a sanitized 400, never bless a 500. If tests expose a production defect, stop, report it and seek separate fix approval. MockMvc checks cannot prove actual Tomcat/ingress version-header behavior or browser cookie enforcement; those wire/browser checks remain separate. Do not force Secure cookies in dev or lower coverage gates to make tests pass.
Result: Coverage clarification: ProductServiceTest.getByIdThrowsWhenProductDoesNotExist already invokes getById's exceptional path. The I3 zero line/method coverage must not be interpreted as no invocation at all; its successful-return path remains untested. getStats has no direct real-service test in this suite. Propose clarifying that wording in README/roadmap only after documentation approval. I4 assessment is complete; I4 implementation/verification is not complete and no tests were written.

### I4 current traceability and gaps

Paths below are under backend/springreactdemo/src/test/java/com/vaibhav/springreactdemo/.

| Runner item | Existing committed evidence | Missing or stronger regression proposed |
| --- | --- | --- |
| C1 Access matrix | security/SecurityAccessMatrixTest.java:133 realRequestChainEnforcesTheAccessMatrix covers 16 routes x ANONYMOUS/USER/ADMIN/ROLELESS; :269 devDocsChainIsPublicWithoutOpeningProductsOrLegacyEndpoint. security/AuthSecurityIntegrationTest.java:176 actuatorEnvIsUnauthorizedAnonymouslyAndDeniedForAdmin; :188 apiDocumentationIsUnauthorizedInTestProfile. api/DevApiDocsNotFoundIntegrationTest.java:38 canonicalOpenApiPathWorksAndTrailingSlashGetsSanitizedNotFound uses actual dev docs. | Preserve the matrix; add actual Boot public-health/status-only assertions and management/springdoc property contracts in Batch B, not a duplicate matrix. |
| C2 CSRF | security/CookieSecurityContractTest.java:77 covers all POST/PUT/DELETE missing/mismatched/duplicate/blank variants directly; :84 positive matching material. security/AuthSecurityIntegrationTest.java:379 exercises real POST/DELETE mismatch rejection and matching DELETE success; security/SecurityAccessMatrixTest.java:188/:199 covers empty/whitespace real-chain rejection. | Batch B: missing/incorrect/duplicate material through the real chain including PUT, login and logout, plus matching-material positive controls and no downstream product/auth interaction on rejection. |
| C3 Token abuse/recovery | security/SecurityAccessMatrixTest.java:229 invalidAccessCookiesAreRejectedByTheRealDecoderBeforeProducts covers opaque/tampered/expired/wrong-issuer; :133 includes roleless tokens. security/AuthSecurityIntegrationTest.java:136 validJwtWithoutRolesClaimIsForbiddenInsteadOfServerError; :196 staleAccessCookieDoesNotBlockCsrfOrLogin uses an opaque stale cookie. | Batch A: runtime-built alg=none JWT rejection and actually signed expired/tampered stale-cookie recovery, without bypassing CSRF. |
| C4 Brute force | security/LoginRateLimiterTest.java:17 blocksTheSixthAttemptFromTheSameClientWithinTheWindow; :28 deterministic window expiry. api/ApiExceptionHandlerContractTest.java:75 fixes the 429 type/body contract. | Batch A: actual login endpoint 5x401 then 429 using one peer; varied forwarding headers cannot bypass it, another peer is not globally blocked; unknown user and wrong password produce the same generic 401. No sleeps/window resets. |
| C5 Injection | security/AuthSecurityIntegrationTest.java:440 rejects category[$ne] before the mocked service. security/SecurityAccessMatrixTest.java:250 rejects unknown/repeated non-sort keys; :259 preserves multiple allowlisted sorts. product/ProductServiceTest.java:130 captures normal filter/query/sort values; :149 rejects excessive offset/unknown sort. | Batch A: operator objects in username/password. Batch C: more operator keys, malformed typed numeric/page inputs must be 400, JSON-like category values remain scalar bound values and regex-like q becomes only $text/$search, never executable operators/$regex. |
| C6 Mass assignment | security/AuthSecurityIntegrationTest.java:289/:315 rejects each product unknown/server-controlled field and POST version, with no mocked service writes; product/MongoProductPersistenceIntegrationTest.java proves document auditing/version/conflict/cleanup with real owned Mongo. | Batch C: real HTTP/controller/service/repository evidence that rejected POST/PUT cannot persist/change records; valid POST gets server-owned fields and a stale PUT returns 409 without altering the initial GET-based snapshot. |
| C7 CORS | security/SecurityConfigurationTest.java:11 corsRejectsWildcardOriginWhenCredentialsAreEnabled covers a single wildcard source. Tracked test YAML lists both exact dev origins; the isolated access-matrix fixture intentionally supplies only localhost and is not a YAML/CORS integration test. | Batch B: actual Boot preflights for both exact configured origins, credentialed headers and no wildcard; reject evil origin, disallowed method and disallowed header. Also mixed-wildcard/production-origin fail-closed configuration units. Origin strings are in-process header inputs, not network requests to those hosts. |
| C8 Headers/leakage | security/AuthSecurityIntegrationTest.java:86 checks non-dev login flags/max-age/no token in JSON; security/SecurityAccessMatrixTest.java:169 checks logout clearing flags; api/ApiExceptionHandlerContractTest.java:75 fixes error fields/types; LogSanitizerTest covers direct unexpected-error/log sanitation. | Batch B: real-chain nosniff, frame deny, authenticated no-store, HTTPS-only HSTS, public health status-only payload, disabled management/docs properties and a deliberately triggered sanitized HTTP 500. Check absence of version headers at the application-response level only. Add focused dev/non-dev cookie policy and JWT-lifetime checks without claiming browser/wire enforcement. |

### I4 implementation batches: proposed, not approved or created

**Batch A — JWT/login abuse (recommended first).** New security/AuthAbuseSecurityIntegrationTest.java, with real Boot MVC/security/DAO authentication/JWT/limiter and mocked UserRepository/ProductService boundaries, @ActiveProfiles("test"), explicit owned-container import and disabled request/response printing. No dependency or production changes.

1. unsignedJwtIsRejectedBeforeProductService — runtime-built alg=none cookie returns exact 401 ProblemDetail and never invokes products; valid signed-token positive control.
2. staleSignedCookieAllowsCsrfAndLoginButStillRequiresCsrf — expired and signature-tampered signed variants permit CSRF bootstrap and valid login, while missing/wrong CSRF still yields 403; obtain a usable fresh access cookie without printing it.
3. loginThrottlesTheSixthAttemptForOnePeer — first five wrong attempts are 401, sixth is exact 429 ProblemDetail; parameterize spoofed forwarding-header variation, keep socket peer fixed and prove an independent peer still reaches authentication. No real network, sleeping or shared runtime limiter changes.
4. unknownUserAndWrongPasswordReturnIdenticalProblems — same generic 401 type/title/status/detail/field set, no submitted values or internals; assert securely without echoing sensitive actual values.
5. operatorObjectsAndUnknownFieldsInLoginAreRejectedBeforeAuthentication — object-valued username/password operator payloads and extra roles/id fields return sanitized 400, never 500, mint no access cookie and do not consult the user repository.

**Batch B — CORS/HTTP contracts.** New security/WebSecurityContractIntegrationTest.java for real Boot configuration and filter-chain assertions; new security/AuthCookiePolicyTest.java for dev/non-dev cookie-construction units; extend existing security/SecurityConfigurationTest.java only with configuration guard units. Keep full Boot owned-container isolation; no mocked security bypasses or YAML overrides that would hide configured origin regressions.

1. unsafeEndpointsRequireMatchingCsrfMaterial — real POST/PUT/DELETE and login/logout missing/wrong/duplicate rejection plus matching positive controls; retain existing standalone tests.
2. configuredDevelopmentOriginsHaveExactCredentialedPreflights — localhost:5173 and 127.0.0.1:5173 allowed exactly, no wildcard, configured methods/headers reflected appropriately.
3. disallowedOriginMethodOrHeaderFailsCors — evil.example origin, PATCH method and unapproved header are rejected with 403/no permissive origin headers; preserve current CORS-filter response contract rather than inventing a new one.
4. securityHeadersProtectAuthenticatedAndErrorResponses — nosniff, DENY, authenticated no-store, application-level absent Server/X-Powered-By; HSTS on secure requests, not required on plain local HTTP.
5. healthIsPublicAndShowsOnlyStatus — real Boot health from owned Mongo; response contains only status, not details/components; no production outage operation.
6. managementAndDocsPropertiesRemainRestricted — only health exposure, show-details never and test-profile springdoc disabled; retain existing anonymous/admin access denials.
7. unexpectedServiceFailureHasSanitizedHttpProblem — runtime-generated internal marker is absent from exact 500 ProblemDetail fields/body; no exception names/traces/credentials echoed.
8. issuedCookieLifetimeMatchesJwtAndProfilePolicy — verify actual issued JWT exp-iat matches Max-Age in memory, plus direct dev/non-dev cookie policy (HttpOnly, SameSite, Path, secure outside dev, clearing on logout) using runtime opaque fixtures; no expected Secure flag in dev.
9. corsConfigurationRejectsMixedWildcardsAndMissingNonDevOrigins — add fail-closed configuration cases without broadening allowed origins. Signing-key startup guard and limiter capacity/cleanup branch tests are useful follow-ups, but require their own explicit addition to this list rather than silent scope expansion.

**Batch C — product input/persistence boundaries.** Extend existing product/ProductServiceTest.java for typed query construction; new product/ProductWriteSecurityIntegrationTest.java uses real ProductService/mapper/repository and owned Mongo, with runtime signed ADMIN cookies and no development-user or collection access.

1. operatorParameterNamesAndInvalidTypedFiltersAreRejected — parameterized HTTP operator keys and malformed price/page values must return 400/no internals, never 500. Do not fix production error handling unless separately approved after a failing test.
2. operatorLikeCategoryAndRegexLikeTextStayBoundValues — capture count/find Query objects; JSON-like category remains a scalar String, q remains the exact trimmed $text/$search value, no raw document merge or $regex/executable operator construction.
3. unknownProductFieldsCannotMutateOwnedMongo — independently reject each server-controlled/unknown field on POST/PUT, including POST version; assert owned collection count unchanged and a GET snapshot unchanged after invalid PUT, not merely absence of mocked calls.
4. validProductHasServerOwnedFieldsAndStalePutCannotOverwrite — valid POST/GET yields generated id/version/auditing fields; update with current version succeeds, reuse old version yields exact 409 and latest GET remains unchanged. Compare createdAt/updatedAt to GET snapshots to respect Mongo millisecond precision. Clean only exact qa-owned fixtures in finally and restore the owned test database baseline count.

Only the QA report was changed for this assessment. New file names above are proposals, not existing deliverables. README/root-roadmap test inventory and the successful-getById coverage clarification need separate documentation approval before editing. No I4 batch is approved yet; no test execution/implementation or I5 work has started.

Next approval: Implement only I4 Batch A's five proposed cases in the new AuthAbuseSecurityIntegrationTest.java, with README coverage-wording clarification and TEST-CODIFICATION-PLAN.md inventory/progress updates (yes / skip / stop)? Preserve all existing tests and gates, add no dependencies and change no production code. Show the diff before requesting focused/full build and owned-container execution approval. Batches B/C and any production fixes remain separate gates.

## I4 Batch A implementation — 2026-12-07

[I4-A-IMPLEMENTATION] JWT/login-abuse regression implementation - PASSED

What I ran: Read the repository/security/QA instructions and relevant source;
confirmed a clean showcase-app branch before editing; added the approved test
class, corrected README coverage wording, updated the root roadmap and checked
diff whitespace and editor diagnostics. No Maven, tests or containers ran.

Result: Added AuthAbuseSecurityIntegrationTest with five scenario groups (ten
planned JUnit invocations): alg=none rejection with signed positive control;
expired/tampered-cookie recovery with CSRF enforcement; real login throttling
including forwarding-header non-bypass and independent-peer control; identical
unknown-user/wrong-password problems; operator-object/unknown-login-field 400s.
The real MVC/security/DAO/BCrypt/JWT/limiter path is retained with mocked
UserRepository/ProductService and the owned Mongo import/isolation initializer.
All sensitive fixture values are runtime-generated and kept in memory; MockMvc
printing is disabled and assertions/parser failures do not dump response values.
README now distinguishes the existing getById not-found test from its missing
successful-return coverage. Production source, dependencies, existing tests,
coverage gates and development services were unchanged.

This is implementation-only status, not an I4 execution pass. Compilation and
all ten test outcomes remain UNRUN. Batches B/C remain separately gated.

Next approval: Run I4-A-FOCUSED with offline Maven and owned Mongo Testcontainers
using cached images only (no downloads), bounded to four minutes? Proposed
module command: ./mvnw -o -B -ntp -Dtest=AuthAbuseSecurityIntegrationTest
-Dspring.test.mockmvc.print=NONE test. Build outputs and ephemeral owned test
containers may be created; no development-service restart/data changes or Git
operations. Report any missing cache/Docker prerequisite instead of downloading
or weakening isolation. Full clean verify requires separate approval.

## I4 Batch A focused verification — 2026-12-07

[I4-A-FOCUSED] JWT/login-abuse regression verification - PASSED

What I ran: Offline Maven test for AuthAbuseSecurityIntegrationTest only,
with explicit secret-free Maven settings, MockMvc printing NONE, a 185-second
Maven process bound and a database/credential/configuration-free child
environment. Checked cached images, local Docker, owned-container cleanup,
development Mongo state and source preservation. No real credentials were used.

Result: Ten tests passed; zero failures, errors or skips; BUILD SUCCESS.
Maven time was 22.524 seconds, test-class time 15.84 seconds and overall runner
time 35.0 seconds. Compilation and all five scenario groups completed.
Two owned containers started; zero new Testcontainers resources remained.
Development Mongo identity/state/start time/health and source HEAD/status/
contents were unchanged. No downloads or existing-service restarts occurred.

Harness note: The first one-shot Node wrapper failed on ambiguous module
format before Maven or container startup. The corrected explicit ES-module
invocation ran the approved test successfully; no repository code changed to
resolve that tooling issue. Sandbox restrictions required approved outside-
sandbox access to the existing Maven cache and local Docker socket.

The root roadmap now records this focused result. No production, dependency,
existing-test or coverage-gate changes were made. Full clean verify and I4
Batches B/C remain unrun and require separate approval.

Next approval: Run I4-A-FULL-VERIFY offline, bounded to four minutes, including
all backend regressions, packaging and existing JaCoCo gates, with cached images
and owned Mongo Testcontainers only? It may create build outputs and temporary
owned containers; no downloads, development-service changes or Git operations.

## I4 Batch A full verification — 2026-12-07

[I4-A-FULL-VERIFY] Full backend regression verification - PASSED

What I ran: Offline ./mvnw clean verify with explicit secret-free Maven settings,
MockMvc printing NONE and a 185-second Maven process bound. Reused the reviewed
I3 verification safeguards in memory with the expected total updated to 306
(296 existing plus ten Batch A), an explicit ten-case Batch A result check and
source fingerprints extended to the new test and QA report. No runner file or
test assertion was modified. Maven's child environment excluded database,
development credentials, JWT, Spring and JVM configuration overrides.

Result: 306 tests passed; zero failures, errors or skips; BUILD SUCCESS.
All ten Batch A cases and owned Mongo ping/isolation/product persistence,
auditing/version/cleanup regressions passed. Packaging and JaCoCo HTML/XML
completed; jacoco-check executed and all existing coverage gates were met.
Maven time was 42.417 seconds; overall runner time was 53.4 seconds.
Six owned containers started and zero new Testcontainers resources remained;
development Mongo identity/state/start time/health and source HEAD/status/
contents were unchanged. No downloads or existing-service changes occurred.

Recorded the result and next Batch B inventory in the root roadmap. This is a
working-tree Batch A pass, not a fresh-clone result or completion of all I4.
No production code, dependencies, existing tests or coverage gates changed.

Next approval: Implement I4 Batch B's previously proposed nine CORS/CSRF/HTTP/
cookie/configuration contract groups and update the roadmap/QA documentation?
New WebSecurityContractIntegrationTest and AuthCookiePolicyTest plus additive
SecurityConfigurationTest cases only; retain every existing assertion. No
production/dependency/gate changes; show the diff before seeking separate
runtime/container approval. Batch C remains separately gated.

## I4 Batch B implementation — 2026-12-07

[I4-B-IMPLEMENTATION] HTTP/configuration regression implementation - PASSED

What I ran: Read repository/security/QA instructions and relevant source;
confirmed showcase-app and preserved the existing Batch A working-tree edits;
added WebSecurityContractIntegrationTest and AuthCookiePolicyTest, extended
SecurityConfigurationTest additively, updated the root roadmap and performed
static diff/editor checks. No Maven, tests or containers ran.

Result: Nine approved contract groups are represented by 54 additional planned
invocations: 36 real-chain integration cases, eight profile-cookie units and
ten additive CORS configuration units. The focused three-class selection also
includes the original wildcard test (55 planned results). Existing assertions,
production code, dependencies and coverage gates are unchanged.
Runtime-generated fixtures remain in memory; printing and sensitive-value
failure dumps are avoided. The Boot test retains owned Mongo isolation and
does not override CORS/management/docs YAML or use development credentials/data.
MockMvc header/cookie checks do not establish browser/ingress wire behavior.

This is implementation-only status. Compilation and runtime outcomes remain
UNRUN; no Batch B pass or 360-test full-build result is claimed.

Next approval: Run I4-B-FOCUSED offline for WebSecurityContractIntegrationTest,
AuthCookiePolicyTest and SecurityConfigurationTest (55 planned invocations),
bounded to four minutes, with cached images and owned Mongo Testcontainers
only? It may create build outputs and temporary containers. No downloads,
existing-service restarts, development-data changes or Git operations. Show
failures without weakening expectations; any production fix requires separate
approval. Full verification and Batch C remain separately gated.

## I4 Batch B focused verification — 2026-12-07

[I4-B-FOCUSED] HTTP/configuration regression verification - FAILED

What I ran: Offline Maven test for WebSecurityContractIntegrationTest,
AuthCookiePolicyTest and SecurityConfigurationTest, with explicit secret-free
settings, MockMvc printing NONE, a 185-second Maven process bound and no
database/development-credential/configuration environment overrides. Read-only
cached Spring metadata was inspected afterward; no additional tests ran.

Result: 55 tests completed: 50 passed, five assertion failures, zero errors or
skips; Maven time 23.471 seconds, overall runner time 35.9 seconds.
WebSecurityContractIntegrationTest: 36 tests/one failure; AuthCookiePolicyTest:
eight tests/four failures; SecurityConfigurationTest: 11 tests/no failures.
Compilation succeeded. Two owned containers started, zero new resources
remained, and development Mongo identity/state/start time/health and source
HEAD/status/contents were unchanged. No downloads or existing-service changes.

Failures, likely causes and proposed corrections (NOT applied):

- AuthCookiePolicyTest.csrfCookieRemainsReadableWithProfileAppropriateSecureFlag,
  line 70, all four profiles: combined root-path/SameSite assertion failed.
  Cached dependency metadata confirms the standard servlet cookie retains its
  SameSite attribute but the mock header renderer includes SameSite specially
  only for MockCookie. Inspect the saved cookie object/attribute in this unit,
  retaining every original flag/scope/value check and the access/logout header
  checks. This is a proposed test-harness correction, not weakened policy.
- WebSecurityContractIntegrationTest.healthIsPublicAndShowsOnlyStatus, line 277:
  HTTP 200 passed but exact status-only payload equality failed. Actual payload
  was not captured by the secret-safe harness; its discrepancy is unconfirmed.
  Add a sanitized top-level-key/allowlisted-status diagnostic while retaining
  the exact assertion, then decide whether any separately approved production
  fix is needed. Do not assume a cause or accept extra fields without evidence.

Recorded this failure and proposals in the root roadmap. No test assertions or
production code were modified after failure. Packaging/JaCoCo gates and full
Batch B verification remain unrun; no passing I4 result is claimed.

Next approval: Apply only the cookie-unit harness correction and sanitized
health diagnostic, retaining all original contracts? Show the diff before
requesting separate permission to rerun I4-B-FOCUSED. Production corrections,
full verification and Batch C require separate approval.

## I4 Batch B approved test-only correction/diagnostic — 2026-12-07

[I4-B-TEST-HARNESS] Cookie inspection correction and health diagnostic - PASSED
(implementation only)

What I ran: Confirmed showcase-app and preserved existing changes; applied the
approved edits to AuthCookiePolicyTest and WebSecurityContractIntegrationTest,
updated the root roadmap and performed static diff/editor checks. No Maven,
runtime tests, containers, downloads or services ran.

Result: CSRF cookie units now inspect the saved servlet Cookie and its exact
SameSite=Lax attribute, retaining single-cookie/header presence, name, root
path, readable, profile-Secure and generated-value assertions. The access and
logout raw-header tests are unchanged. The health assertion remains exact
status-only/UP, with a lazy failure diagnostic limited to allowlisted top-level
key names/statuses, a bounded unknown-key count and fixed shape labels.
No arbitrary keys, nested values, response body, class names, credentials,
tokens or cookie values enter the diagnostic. Production code, dependencies,
coverage gates and other tests are unchanged.

Latest runtime evidence remains 50 passes/five failures; the revised tests are
UNRUN. Health root cause is still unconfirmed and no production fix is applied.

Next approval: Rerun I4-B-FOCUSED offline for the same three classes (55 expected
results), bounded to four minutes, using cached images and owned Mongo only?
Build outputs and temporary owned containers are expected; no downloads,
existing-service restarts, development-data changes or Git operations. Report
sanitized health diagnostics if it still fails, without relaxing the contract.

## I4 Batch B focused rerun — 2026-12-07

[I4-B-FOCUSED-RERUN] HTTP/configuration regression verification - FAILED

What I ran: Offline Maven test for the same three classes, with explicit
secret-free settings, MockMvc printing NONE, a 185-second Maven process bound,
owned Mongo and no database/development-credential/configuration environment
overrides. Extracted only the allowlisted health diagnostic. Read cached Boot
4.1.2 health metadata afterward; no additional test/service operations ran.

Result: 55 tests: 54 passes, one failure, zero errors/skips. Maven time 20.218
seconds; overall runner time 32.6 seconds. Cookie-policy tests passed 8/8,
configuration tests 11/11, and web-security integration tests 35/36.
Two owned containers started; zero new Testcontainers resources remained;
development Mongo identity/state/start time/health and source HEAD/status/
contents were unchanged. No downloads or existing-service changes occurred.

Remaining failure: WebSecurityContractIntegrationTest.healthIsPublicAndShowsOnlyStatus,
line 278. Safe diagnostic: knownKeys=[status, groups]; otherKeyCount=0;
status=UP; statusShape=string. No nested data/group names/raw response printed.
The four cookie failures are resolved by the approved test-only inspection
correction. The remaining failure is the strict public-health representation,
not Mongo connectivity: status is UP but an additional groups field is exposed.

Cached Boot metadata confirms probes default to enabled and there is no
management.endpoint.health.show-groups property. The root health descriptor
exposes groups independently of hidden details/components. Proposed correction,
NOT applied: narrowly scope response advice to GET /actuator/health and return
only its status, preserving HTTP status/headers, enabled probes and other
responses. Add scope/status-preservation regressions and the related public-
health documentation. Keep the exact status-only assertion; do not disable
probes or add an unsupported configuration property to make the test pass.

Next approval: Implement this minimal production health-response correction,
targeted tests and README/SECURITY/roadmap/QA documentation? Show the diff before
separately requesting rerun/container approval. Full verification and Batch C
remain unrun and separately gated. No production fix or assertion relaxation
has been applied.

## I4 Batch B approved health-response implementation — 2026-12-07

[I4-B-HEALTH-IMPLEMENTATION] Status-only public health response - PASSED
(implementation only)

What I ran: Confirmed showcase-app and preserved existing changes; inspected
the cached Boot health API without downloads; added PublicHealthResponseAdvice
and 21 Docker-free regression cases in PublicHealthResponseAdviceTest. Updated
README/SECURITY/root-roadmap guidance and performed static diff/editor checks.
No Maven, runtime tests, containers or existing services ran.

Result: Only actual Boot health descriptor bodies for root GET /actuator/health
are projected to a status-only DTO, with servlet context prefixes supported.
Actuator's response marker is retained; original HTTP codes/headers, probes,
security rules, subpaths, other methods and non-health/ProblemDetail bodies
are untouched. Unit cases assert exact serialized fields, four status/code
combinations, independent header snapshots and the scope boundaries. The
strict Boot integration assertion is unchanged; no dependency/gate changes.
Documentation explicitly marks runtime verification pending and notes that a
manual backend restart is needed after verification, not for isolated tests.

Latest runtime evidence remains 54 passes/one failure; this implementation and
all 21 added cases are UNRUN. No production health pass is claimed yet.

Next approval: Run I4-B-FOCUSED-HEALTH offline for the same three Batch B classes
plus PublicHealthResponseAdviceTest (76 expected results), bounded to four
minutes, using cached images and owned Mongo only? Expected side effects:
build outputs and temporary owned containers; no downloads, development-data
changes, existing-service restarts or Git operations. Full verification and
Batch C remain separately gated.

## I4 Batch B focused health verification — 2026-12-07

[I4-B-FOCUSED-HEALTH] Status-only health and security verification - FAILED

What I ran: Offline Maven focused test for WebSecurityContractIntegrationTest,
AuthCookiePolicyTest, SecurityConfigurationTest and PublicHealthResponseAdviceTest;
explicit secret-free settings, MockMvc printing NONE, owned Mongo, a 185-second
Maven process bound and no database/credential/configuration environment
overrides. Inspected safe error-type/fixture diagnostics without printing raw
reports or response bodies. No additional test run occurred.

Result: 76 tests: 60 passes, zero assertion failures, 16 errors, zero skips.
Compilation succeeded; Maven time 24.207 seconds, overall runner time 36.7
seconds. All 55 Batch B cases passed: web integration 36/36 (including the
unchanged real Boot exact status-only health test), cookie policy 8/8,
configuration 11/11. Advice units passed 5/21, with 16 fixture-setup errors.
Two owned containers started, zero new resources remained; development Mongo
identity/state/start time/health and source HEAD/status/contents were unchanged.
No downloads or existing-service changes occurred.

Root cause: Mockito rejects directly mocking Boot's sealed abstract
HealthDescriptor. The failing unit fixtures cannot be constructed; this is
not a failed HTTP status-only health result. Proposed correction (NOT applied):
replace the four mock(HealthDescriptor.class) fixture sites with mocks of the
concrete final SystemHealthDescriptor root subtype, retaining the base-typed
variables and every existing scope/status/header/serialization assertion.
No production, dependency, global Mockito or coverage changes are needed.

The root roadmap records this result. Full verification remains unrun; do not
treat real Boot health success as a complete unit or full-build pass. The
running backend is unchanged and still awaits manual restart after verification.

Next approval: Apply only the four unit-fixture replacements and matching
roadmap/QA documentation, then show the diff before requesting permission for
another focused run? No fixes have been applied after this result.

## I4 Batch B approved unit-fixture correction — 2026-12-07

[I4-B-UNIT-FIXTURE-IMPLEMENTATION] Concrete health descriptor fixtures - PASSED
(implementation only)

What I ran: Confirmed showcase-app and preserved existing edits; replaced the
four sealed-base mock targets in PublicHealthResponseAdviceTest with the
concrete final SystemHealthDescriptor subtype. Added its import and a short
explanatory comment. Updated the root roadmap and performed static editor,
whitespace and assertion/production-source preservation checks.

Result: All four fixture variables retain the HealthDescriptor base type;
all assertions and the 21 unit invocations are unchanged. The sealed-base mock
sites are gone. Production advice, dependencies, global Mockito configuration
and coverage gates are unchanged. No Maven, tests, containers, downloads or
existing-service operations ran. Latest runtime evidence remains 60 passes/
16 setup errors; no corrected-fixture or full-build pass is claimed.

Next approval: Rerun I4-B-FOCUSED-HEALTH offline across the same four classes
(76 expected results), bounded to four minutes, with cached images and owned
Mongo only? Build outputs and temporary owned containers are expected; no
downloads, development-data changes, existing-service restarts or Git actions.
Full verification and Batch C remain separately gated.

## I4 Batch B corrected focused health rerun — 2026-12-07

[I4-B-FOCUSED-HEALTH-RERUN] Health/security regression verification - PASSED

What I ran: Offline Maven focused test across the same four classes, with
explicit secret-free settings, MockMvc printing NONE, a 185-second Maven
process bound and database/development-credential/configuration environment
overrides absent. Retained local Docker/cache/source-preservation/cleanup
safeguards and verified fresh per-class Surefire reports.

Result: 76 tests passed; zero failures, errors or skips; BUILD SUCCESS.
WebSecurityContractIntegrationTest passed 36/36, AuthCookiePolicyTest 8/8,
SecurityConfigurationTest 11/11 and PublicHealthResponseAdviceTest 21/21.
The strict real Boot status-only health and unit scope/status/header/
serialization assertions passed without relaxation. Maven time was 20.269
seconds; overall runner time 32.6 seconds. Two owned containers started,
zero new resources remained; development Mongo identity/state/start time/
health and source HEAD/status/contents were unchanged. No downloads or
existing-service changes occurred.

Updated README/SECURITY/roadmap to distinguish focused success from still-
pending full verification and running-backend activation. Existing failures
remain historical evidence. Packaging and JaCoCo gates did not run in this
focused selection; no full-build or complete-I4 pass is claimed.

Next approval: Run I4-B-FULL-VERIFY offline (381 expected results), including
packaging and all existing JaCoCo gates, bounded to four minutes, with cached
images and owned Mongo only? Build outputs and temporary owned containers are
expected; no downloads, development-data changes, existing-service restarts or
Git operations. Manual backend restart follows successful full verification;
Batch C remains separately gated.

## I4 Batch B full verification — 2026-12-07

[I4-B-FULL-VERIFY] Full backend regression verification - PASSED

What I ran: Offline ./mvnw clean verify with explicit secret-free settings,
MockMvc printing NONE, a 185-second Maven process bound, cached images and
owned Mongo. Retained all reviewed Docker/environment/source/cleanup checks;
required 381 aggregate results and the exact passing counts for the five
Batch A/B/health test classes. No database/development-credential/configuration
overrides entered the Maven child environment.

Result: 381 tests passed; zero failures, errors or skips; BUILD SUCCESS.
Packaging and JaCoCo HTML/XML completed; jacoco-check executed with all
unchanged coverage gates met. Owned Mongo ping/isolation and actual product
persistence/auditing/version/cleanup regressions passed. Maven time was 48.395
seconds; overall runner time 59.4 seconds. Seven owned containers started,
zero new resources remained; development Mongo identity/state/start time/
health and source HEAD/status/contents were unchanged. No downloads or
existing-service operations occurred.

Updated README/SECURITY/roadmap with the full result and activation boundary.
This is working-tree verification, not a new fresh-clone result or complete
I4 status. Prior failures remain recorded. No code/assertion/gate changes or
agent Git mutations were made during verification.

Backend restart handoff: full verification PASSED, so the user may now stop
and restart only the backend manually in its existing VS Code terminal with
the usual dev environment/command. No Mongo or frontend restart is required.
The agent has not restarted anything or claimed the running process includes
the correction. Await the user's restart/UP confirmation.

Next approval: after restart, run I4-B-RUNTIME-HEALTH, a read-only GET to
http://localhost:8080/actuator/health validating HTTP status and exact
status-only JSON, without printing credentials, cookies or internal details?
No writes, downloads or service operations. Batch C remains separately gated.

## I4 Batch B post-restart runtime health — 2026-12-07

[I4-B-RUNTIME-HEALTH] Anonymous local status-only health verification - PASSED

What I ran: One approved anonymous GET to http://localhost:8080/actuator/health
after the user confirmed the manual backend restart. Checked HTTP status,
JSON content type and exact status-only/UP shape in memory; no credentials
sent, redirects followed or raw response/header/cookie values printed.

Result: HTTP 200; JSON content type; exactly one status field with value UP;
no groups, components, details or unknown fields. Request elapsed 242 ms.
No data writes, downloads, containers or agent service operations occurred.
The sandbox initially denied socket access with EPERM; approved outside-
sandbox execution succeeded. This was a tooling restriction, not an API failure.

Updated README/SECURITY/root-roadmap with confirmed local activation. Batch B
is complete: 76 focused cases, 381 full-build tests, packaging/JaCoCo gates and
the post-restart local health contract passed. This is not completion of I4;
Batch C still needs separate implementation and runtime approvals.

Next approval: Implement Batch C's four previously proposed product query/
typed-input/strict-write/owned-persistence groups and matching documentation?
Additive ProductServiceTest cases plus ProductWriteSecurityIntegrationTest;
no production/dependency/gate changes, and preserve every existing assertion.
Show the diff before separately requesting builds or owned-container use.
If the new 400-contract tests uncover a current 500, report it and seek a
separate production fix rather than weakening the expected behavior.

## I4 Batch C implementation — 2026-12-07

[I4-C-IMPLEMENTATION] Product query and persistence security regressions - PASSED
(implementation only)

What I ran: Read project/security/QA rules and relevant product source/tests;
confirmed showcase-app and preserved existing edits. Added four parameterized
ProductServiceTest query cases and ProductWriteSecurityIntegrationTest; updated
README/root-roadmap and performed static editor/whitespace plus existing-test/
production-source preservation checks. No Maven, runtime tests or containers.

Result: 31 additional planned invocations cover all four approved groups.
The HTTP class has 27 cases: 15 malformed/operator/filter cases; six invalid
POST fields; five invalid PUT fields with full persisted snapshots unchanged;
one generated-field/current-update/stale-409 lifecycle. Query units capture
both count/find shapes, typed bounds, scalar strings and bounded/stable paging.
All eight previous service test bodies and production files are unchanged.
Real Boot/security/service/repository/auditing use owned Mongo only; exact
qa-name/category fixtures are cleaned in finally and restore the owned
baseline, not the development count. Runtime fixtures use no real credentials;
MockMvc printing/body/token/cookie dumps are avoided.

Compilation/runtime outcomes are UNRUN. Static counts: 39 focused results
expected (12 service + 27 integration), or 412 in a later full build. No
production/dependency/gate changes or assertions weakened; no backend restart
needed. Current typed-parameter gaps, if exposed, still require 400 and separate
approval for a production fix rather than relaxed expectations.

Next approval: Run I4-C-FOCUSED offline across those two classes, bounded to
four minutes, using cached images and owned Mongo only? Expected side effects:
build outputs and temporary owned containers/qa fixtures, with verified cleanup;
no downloads, development-data changes, existing-service restarts or Git
operations. Report failures before seeking fixes/full verification approval.

## I4 Batch C focused verification — 2026-12-07

[I4-C-FOCUSED] Product query and persistence security regressions - FAILED

What I ran: Offline Maven test for ProductServiceTest and
ProductWriteSecurityIntegrationTest, with explicit secret-free settings,
MockMvc printing NONE, a 185-second process bound and cached images only.
Required fresh reports for exactly these two classes (39 expected results);
retained reviewed local-Docker/environment/source/cleanup checks. No database,
development credentials or configuration overrides entered the child.

Result: 39 tests ran: 30 passed, nine failed, zero errors/skips. Compilation
succeeded. Service tests: 8/12 passed; HTTP/persistence tests: 22/27 passed.
Two malformed-price cases returned 500, and three malformed/overflowing
page/size cases returned 200, all instead of 400 (HTTP test line 117).
Four service cases failed at line 193: plain Document versus Spring Data
EmptyDocument, both empty. Exact count/find query-shape assertions before
that line passed; later find paging/sort assertions were not reached.

All eight existing service tests, ten other HTTP filter cases, six strict
POST rejections, five rejected-PUT snapshot checks and the real generated-
fields/current-update/stale-409 lifecycle passed. Fixture cleanup and owned
baseline-count checks passed. Maven time: 20.680 seconds; overall: 33.1 seconds.
Two owned containers started; zero new resources remained. Development Mongo
identity/state/start time/health and source HEAD/status/contents were unchanged.
No downloads, application restarts, development data changes or Git mutations.
Packaging and full JaCoCo gates were not run; this does not complete I4.

Likely cause and proposed fix: handle argument conversion exceptions as the
existing sanitized 400 ProblemDetail, and validate raw numeric page/size inputs
so resolver defaults cannot hide malformed/overflowing values. Preserve
existing valid pagination behavior, caps and error type/title/status/field
contracts. Correct the test's empty-sort representation comparison to a direct
emptiness assertion, retaining every other query/bounds/sort check. No code,
assertions, dependencies or coverage gates were changed during this run.
README/root-roadmap updated with the actual failure and outstanding scope.

Next approval: implement these minimal production/test corrections and matching
documentation, then show the diff before separately seeking permission to
rerun I4-C-FOCUSED? No backend restart is needed for documenting this result.

## I4 Batch C approved correction — 2026-12-07

[I4-C-CORRECTION] Minimal parameter handling and empty-sort assertion - PASSED
(implementation/static checks only; runtime UNRUN)

What I ran: Read project/security/QA rules, checked showcase-app and preserved
existing changes; applied the approved two production corrections, one
equivalent test assertion correction, additive boundary/compatibility cases
and README/SECURITY/root-roadmap updates. Reviewed the production diff and ran
editor diagnostics, whitespace and source-preservation checks. No Maven/tests.

Result: Conversion errors now select the existing sanitized 400 parameter
ProblemDetail instead of the generic 500 handler; no new error type/title/fields
or logging was added. Raw page/size validation rejects malformed, blank,
overflowing or out-of-range integers rather than accepting resolver defaults.
Omitted values keep defaults; service size/offset caps and sorts are unchanged.
The count-sort assertion now checks emptiness, not document implementation
equality. Every other assertion in that file and all five existing HTTP test/
cleanup method bodies are unchanged by source fingerprint checks.

Six rejection cases and four valid/default/cap cases were added. Static
inventory is now 49 focused invocations (12 service + 37 integration), or
422 for a later full build. Editor diagnostics and whitespace checks passed.
Unrelated production/service/security/health code, dependencies and coverage
gates were unchanged. No downloads, data changes, containers, service restarts
or Git mutations occurred. This is not a runtime pass; the preceding 39-case
run remains FAILED until a separately approved rerun supplies new evidence.

Next approval: Run I4-C-FOCUSED offline for the two product classes (49 expected
results), within four minutes, using cached images and owned Mongo only?
Side effects: build outputs, temporary owned containers and exact qa-fixtures
with cleanup/count restoration checks; no development database changes,
downloads or existing-service operations. Full verification and later manual
backend restart remain separately gated; do not restart yet.

## I4 Batch C corrected focused rerun — 2026-12-07

[I4-C-FOCUSED] Product query and persistence security regressions - PASSED

What I ran: Approved offline Maven test for ProductServiceTest and
ProductWriteSecurityIntegrationTest, explicit secret-free settings, MockMvc
printing NONE and a 185-second process bound. Required fresh reports for
exactly 49 results; retained all local-Docker/environment/source/cleanup
checks. Only cached artifacts/images were used, and the child received no
database/development credentials or configuration overrides.

Result: 49 tests passed, zero failures/errors/skips; BUILD SUCCESS. Service
tests passed 12/12 and HTTP/persistence tests 37/37, including all nine
previously failing invocations. All 21 invalid-filter 400/ProblemDetail/no-echo
cases, four valid/default/cap checks, four full count/find query checks, six
strict POST rejections, five persisted-PUT snapshots and the generated-field/
current-update/stale-409 lifecycle passed. Owned fixture cleanup and baseline
count restoration checks passed.

Maven time: 17.698 seconds; overall runner: 30.1 seconds. Two owned containers
started; zero new resources remained. Development Mongo identity/state/start
time/health and source HEAD/status/contents were unchanged. No downloads,
development database changes, existing-service operations, additional fixes
or Git mutations. Packaging and full JaCoCo gates were not run. The prior
failure is retained as history; this is a new passing focused result, not
complete I4/full-build/fresh-clone/local-runtime evidence.

README/SECURITY/root-roadmap updated with the passing scope and pending
activation boundary. No production or test code was changed during the rerun.

Next approval: Run I4-C-FULL-VERIFY offline (./mvnw clean verify), expecting
422 tests plus packaging and the unchanged JaCoCo gates, within four minutes?
Side effects: regenerated build/coverage outputs, temporary owned Mongo
containers and qa-fixtures with cleanup/count checks. Cached images only;
no downloads, development data/service changes or Git operations. Backend
restart remains a later user-controlled step after full verification.

## I4 Batch C full-verification decision — 2026-12-07

[I4-C-FULL-VERIFY] Full backend build and coverage gates - SKIPPED

What I ran: No verification command. Recorded the user's explicit skip;
checked Git status and updated this report and the root roadmap only.

Result: The corrected focused run remains PASSED at 49 tests with zero
failures/errors/skips. The proposed 422-test full build, packaging and JaCoCo
gates were not executed on this correction. No tests, downloads, containers,
data writes, service restarts, source-code edits or Git mutations occurred.
I4 is not fully verified, and the running backend has not been confirmed to
include the Batch C correction. The skip is not a passing full-build result.

Next approval: proceed to I5's read-only frontend test/coverage setup assessment
and propose any missing component tests/dependencies before execution or edits?
No package installation, coverage run, browser use or service operations are
included in that assessment. Full backend verification remains outstanding.

## Fieldnote login redesign: static verification gate — 2026-12-08

[LOGIN-STATIC] Frontend checks and Hallmark static hero verification - FAILED

What I ran: From frontend/, npm run lint; npm run test;
./node_modules/.bin/tsc --noEmit; npm run typecheck:e2e; npm run build.
From the repository root, Hallmark sloplint on LoginPage.tsx,
LoginProductStory.tsx, login-landing.tokens.css and login-landing.css with
--genre modern-minimal --stage hero --json, without rendering. Inspected the
generated build with the existing standalone loadBuild function, without
starting a server or sending traffic. Ran git diff --check.

Result: Lint, both TypeScript checks and production build passed. Vitest passed
15 files and 342 tests, with no failed/skipped tests reported. The build retains
one nonce placeholder and emits no source maps. JavaScript is 1,005,993 bytes
(gzip 304.69 kB); Vite reports a chunk-size warning. Preview assets total
401,675 bytes. Hallmark exits 1: zero Floor failures, one unresolved Reflex
26b finding, zero warnings; render tier off. Asset compatibility fails because
the HTML references /favicon.svg, absent from the server's /assets-only index.

Likely cause and proposed fix: 26b does not recognize the existing MUI disabled
class rules; add native :disabled coverage alongside them, preserving existing
disabled behavior. Move the Fieldnote SVG into Vite-managed source assets and
update its HTML reference so it is emitted under /assets; keep the server
allowlist unchanged. Both corrections require separate approval; none applied.

Side effects: regenerated ignored build output/local test caches and recorded
results in LOGIN-DESIGN.md and this report. No installs/downloads, browser
checks, API traffic, data writes, service operations, production-code/test fixes
or Git mutations. An existing standalone server retains its startup snapshot;
activation and browser verification remain separately gated. I5 remains deferred.

Next approval: apply the two narrowly scoped corrections, document them, and
rerun this static gate? Frontend restart and rendered review are not included.

## Fieldnote login redesign: approved corrections and static rerun — 2026-12-08

[LOGIN-STATIC] Frontend checks and Hallmark static hero verification - PASSED

What I ran: Applied the approved native :disabled selector coverage alongside
the existing MUI selectors; moved the Fieldnote SVG unchanged from the public
root into src/assets/fieldnote.svg and updated the HTML reference. Reran
npm run lint, npm run test, ./node_modules/.bin/tsc --noEmit,
npm run typecheck:e2e and npm run build from frontend/. Reran Hallmark's static
hero sweep on the same four login source files, without rendering. Inspected
the build using the existing loader and invoked the existing asset handler
in-process with fake GET/HEAD requests; no listening service or traffic.

Result: Lint, both TypeScript checks and the production build passed; all 342
tests across 15 files passed. Hallmark exits 0 with zero FAIL/REFLEX/WARN and
no waivers across four files (render off). The hashed favicon is indexed under
/assets/fieldnote-Cl7Fdk9Y.svg; its bytes match the source. GET/HEAD return 200
image/svg+xml, GET is 212 bytes and HEAD is bodyless. The build retains one
nonce placeholder and emits no source maps; zero upstream calls were made.
JavaScript is 1,005,993 bytes (gzip 304.69 kB); CSS is 14,590 bytes (gzip
3.73 kB). Vite's non-failing >500 kB JavaScript chunk warning remains.

Diff summary: two disabled selector additions, recoverable unchanged icon move,
and its HTML URL change; documentation records the corrections and retains the
initial failure as history. No auth logic, server/CSP policy, dependencies or
tests changed. Editor diagnostics and git diff --check passed. No suppressions,
waivers, installs/downloads, browser checks, real API traffic, database writes,
service restarts or Git mutations. Ignored build output/caches were regenerated.
The original public icon path was retired; the replacement is the source SVG.

Next approval: frontend-only manual restart followed by a separately scoped
rendered hero verification gate using synthetic API interception on localhost?
No backend/Mongo restart needed. This passing static gate is not runtime,
accessibility, contrast, responsive-fold or final Hallmark review evidence.
I5 and lower-page sections remain deferred until the hero gate is complete.

## Fieldnote login redesign: restarted mocked browser gate — 2026-12-08

[LOGIN-HERO] Rendered hero verification - BLOCKED

What I ran: Read-only localhost:5173/login readiness/build-identity check after
the user's manual restart; actual Hallmark static/render invocation with
--stage hero --render --url http://localhost:5173/login. Because temporary
Puppeteer tooling was gone, ran an ignored, one-shot Playwright fallback with
existing Chrome, synthetic API interception, external-request blocking, seven
empty-form screenshots and axe. No new packages or browsers were installed.

Result: Fallback passed 55/55 assertions across 320/375/390/768/1280/1440/1920px,
zero page errors, no horizontal overflow and desktop headline/action within
the fold. Keyboard, disabled/submitting/error/success states, build identity,
style nonces and intentional inline-script blocking passed. Axe: zero
violations, 33 passed rules, color-contrast incomplete for nine nodes. Hallmark
static: zero FAIL/REFLEX/WARN; its render tier explicitly did not run because
puppeteer-core was unavailable. Do not interpret its exit 0 as a render pass.

Likely cause and proposed fix: prior isolated Puppeteer installation was
temporary and no longer exists; restore isolated tooling with approval for npm
registry access (no project dependency changes or browser download). Reviewed
captures also show an input focus ring crossing the floating label and a
mobile preview crop starting within the price filters. Propose narrow scoped
CSS fixes and manual contrast review; none applied during verification.

Safety: seven mocked API calls, zero forwarded API calls, six allowed static
requests, one blocked external font stylesheet, zero unexpected requests.
External-font blocking means fallback fonts, not a Manrope rendering check.
Screenshots were captured only with empty inputs; all later form input was
synthetic. No real credentials, cookie values, request bodies, auth state,
traces or videos were recorded. Browser/context closed; no DB/API traffic,
service operations, production fixes, package installs or Git mutations.
Only ignored QA artifacts and approved documentation/report updates were made.

Next approval: apply/document the two CSS corrections and rerun static checks;
restore isolated Puppeteer tooling with npm network approval for the required
render gate? Subsequent frontend build activation is separately user-controlled.
No backend/Mongo restart needed. Lower-page sections and I5 remain deferred.

## Fieldnote login redesign: approved visual polish and tooling restoration — 2026-12-08

[LOGIN-POLISH-STATIC] Focus/crop corrections and renderer prerequisites - PASSED

What I ran: Applied the approved notched-fieldset focus treatment and mobile
crop adjustment in the two scoped login CSS files. Installed pinned
puppeteer-core 26.0.0 in ignored .hallmark/tools using approved npm registry
access, isolated cache/configuration, --ignore-scripts, --no-audit and --no-fund.
Reran lint, application/E2E TypeScript checks, Vitest, production build,
four-file Hallmark static hero sweep, editor diagnostics, build-loader/asset
inspection, source-preservation hashes and git diff --check.

Result: All static checks/build passed; 342 tests across 15 files passed.
Hallmark exits 0 with zero FAIL/REFLEX/WARN and no waivers; render off. The
notched fieldset reserves 2px in default/focused states, changes focus color
instantly, and replaces the inner-input outline; button focus remains 3px.
Mobile crop changes -288px to -384px only. Tool installation added 25 packages;
Puppeteer resolves locally at version 26.0.0 without an app dependency change.
The build loads, retains one nonce placeholder, indexes its hashed icon and
contains no source maps. CSS: 14,879 bytes (gzip 3.76 kB); JS: 1,005,993 bytes
(gzip 304.69 kB). Non-failing JavaScript chunk-size warning remains.

Diff summary: two scoped CSS files plus approved documentation/evidence.
Login page markup/state/handlers, AuthContext, API client and application
package manifest/lockfile retain their pre-gate hashes. No tests changed.
Isolated tooling, lockfile, cache and generated output remain gitignored.
No global installs, lifecycle scripts, browser downloads/launches, API traffic,
data writes, service operations, security weakening or Git mutations.

The tooling prerequisite is restored, but actual Hallmark rendering and manual
contrast review are still pending. The prior 55-assertion fallback pass is
historical evidence for the previous build, not verification of these CSS fixes.

Next approval: frontend-only manual restart and guarded mocked Hallmark hero
render, including visual confirmation and review of nine incomplete contrast
nodes? No backend/Mongo restart needed. Lower-page sections and I5 stay deferred.

## Fieldnote login redesign: actual guarded renderer and contrast review — 2026-12-08

[LOGIN-HERO] Guarded Hallmark render and contrast review - FAILED

What I ran: After the user's manual frontend restart, ran the unchanged
Hallmark hero renderer with isolated Puppeteer, installed Chrome and an ignored
network/empty-input screenshot guard. Reran the mocked Playwright regression,
adding notched-focus and nine-node computed-color review without weakening
prior checks. Inspected captures and hero-discovery source; requested a
fresh-context read-only hero review. No production code changes.

Result: Playwright passed 57/57 assertions across 320-1920px, including current
build, focus/crop confirmation, auth states, keyboard and nonce/CSP checks.
Zero browser errors. Axe: zero violations, nine contrast incompletes; separate
rendered-color/opaque-background review cleared all nine at 6.158-14.996:1.
The actual Hallmark render ran and generated four hero screenshots, returning
0 FAIL, 1 REFLEX, 1 WARN and exit 1. No waiver/suppression was applied.

Likely cause and proposed fix: gate79 mistakes the first HEADER (masthead ending
at y104) for the hero and reports a false 796px empty band; captures visibly
contain content past y800. Add a nonvisual hero-discovery class to the existing
container with approval, then remeasure. The font warning is expected and real:
the QA guard blocked Google Fonts, so final brand-font typography is unverified.
Propose a separately approved single-run HTTPS font-only exception for the
existing Google Fonts stylesheet and Manrope/DM Mono font files. No application
security-policy changes are required. No exception was used in this run.

Fresh-context review: fix; it confirms desktop composition and rejects the
empty-band interpretation, but notes mobile product rows below the fold and
1280px preview clipping. Reassess these with real fonts before any further
layout change. Approved focus-label and mobile filter-crop fixes are confirmed.

Safety: Hallmark guard saw 1 mocked API/8 allowed static/1 blocked external;
Playwright saw 7 mocked API/6 static/1 blocked external. Both forwarded zero
APIs, saw zero unexpected requests/page errors, and closed their browsers.
Screenshots contain empty inputs; later Playwright form input was synthetic.
No real credentials, cookie values, auth state, request bodies, traces or videos
were recorded. No DB changes, installs, service operations, production fixes
or Git mutations. Reports/ignored artifacts only; git diff --check passed.

Next approval: hero-discovery marker plus docs/static build, and the narrowly
scoped font-only network exception for a subsequent guarded recapture/review?
Frontend activation remains manual. No backend/Mongo restart needed; I5 and
lower-page sections remain deferred until the hero checkpoint is settled.

## Fieldnote login redesign: approved hero discovery and static rebuild — 2026-12-08

[LOGIN-HERO-MARKER] Nonvisual discovery marker and static rebuild - PASSED

What I ran: Added only the hero class to the existing login-story container.
Reran npm run lint, application tsc --noEmit, npm run typecheck:e2e,
npm run test and npm run build. Ran the four-file Hallmark static hero sweep,
editor diagnostics, standalone build-loader/asset checks, git diff --check and
a normalized hash comparison proving the login-page change is only the marker.

Result: All checks passed. Vitest: 342 tests across 15 files. Hallmark: zero
FAIL/REFLEX/WARN, no waivers, exit 0, render off. Build loads, preserves one
nonce marker, indexes its favicon and emits no source maps. CSS stays 14,879
bytes; JS is 1,005,998 bytes at /assets/index-BI5mhvmP.js. The non-failing
JavaScript chunk-size warning remains. No layout, auth, API, CSS, security
policy, dependency or test changes in this gate.

The single-run font-only network exception is approved but NOT USED: only the
existing HTTPS Google Fonts CSS and Manrope/DM Mono files may be fetched from
fonts.googleapis.com/fonts.gstatic.com during the next guarded capture. All
APIs remain mocked, unrelated external traffic blocked, captures empty and no
CSP/CORS/server changes permitted. This is not standing network approval.

Side effects: one-line source marker, approved documentation/static evidence,
ignored regenerated build/cache output. No browser run, network traffic,
installs, data writes, service operations or Git mutations. The prior rendered
exit-1 result remains historical; marker behavior has not yet been rendered.

Next: user-controlled frontend-only restart and readiness confirmation, then
the already approved guarded real-font recapture/review. Reassess hero bounds
and crop/fold findings; no backend/Mongo restart needed. I5/lower sections stay
deferred until the hero checkpoint is settled.

## Fieldnote login redesign: final real-font capture and handoff — 2026-12-08

[LOGIN-HERO-FONT] Guarded real-font verification - FAILED

What I ran: After the user's manual frontend restart, ran one unchanged
Hallmark hero render with installed Chrome/Puppeteer and a single-use font
network guard. Verified current build identity, actual platform-font glyphs,
four empty-form screenshots and raw renderer findings. Reviewed 1440px/375px
captures. No production fixes or extra test/build cycle.

Result: Manrope and DM Mono actually rendered; gate79's false empty band and
the fallback-font warning are gone. Raw Hallmark result: 0 FAIL, 2 REFLEX,
0 WARN, 1 NOTE, exit 1, render ran. Remaining findings: 44a vertical balance
(40px above/0px below at 1440px) and 44c hero ending at y916, 16px past the
900px fold. Note58 counts five text blocks before actions. Previous 342 unit
tests, 57 browser assertions and nine contrast reviews remain passing evidence
at their prior recorded scopes; they were not rerun during this capture.

Proposed fix: a separately approved small spacing/preview-height refinement,
then remeasure. No fix, waiver or suppression applied. The user requested a
quick wrap-up and return to I5, so further design iteration/lower sections are
deferred explicitly, not marked complete or accepted as a clean Hallmark pass.

Safety: font-only exception consumed once (6 allowed requests, 5 successful
responses observed, 0 reported font failures; actual glyph rendering confirmed).
Only existing Google Fonts CSS and Manrope/DM Mono font-file paths allowed;
credential/referrer headers stripped. One mocked API request, zero forwarded
APIs, 10 local static requests, zero unexpected requests/page errors. Browser
closed. No real credentials, DB access/writes, installs, production changes,
service operations or Git mutations. Ignored captures/metrics and approved
documentation only; git diff --check passed. No further restart required now.

Next approval: Run I5 read-only frontend test/coverage setup assessment?
No coverage execution, package installs, component/MSW implementation, threshold
enforcement, application data writes or service operations in that assessment.

## Fieldnote login redesign: final two-finding correction — 2026-12-08

[LOGIN-LAYOUT-FINAL] Hero spacing and fold correction - PASSED

What I ran: Applied the user-requested two-finding fix only in login-landing.css:
16px vertical hero padding and a correctly sized object-fit/object-position
preview image box preserving crop offsets. Reran lint, app TypeScript/build,
E2E TypeScript, Vitest, Hallmark static checks, editor/whitespace checks and
source-preservation hashes. Ran actual guarded Hallmark rendering with real
fonts and the exact compiled candidate CSS supplied through a test-only
stylesheet response override over the still-running baseline application.

Result: Both 44a and 44c cleared. Actual render exits 0 with 0 FAIL/REFLEX/WARN,
1 informational NOTE58 and no waivers; four empty-form captures produced.
Manrope/DM Mono actual glyphs confirmed; 1440px desktop and 375px mobile
captures visually checked. Static/build checks passed and 342 tests across
15 files passed. Login markup/auth/client/dependency hashes are unchanged.
No existing tests or assertions changed. No further visual finding from this
two-item correction remains open.

Scope: candidate-style verification, not regular-server activation. No source
or script response substitution beyond the compiled CSS and mocked API was
used; no per-property DOM styling, renderer edits or finding suppressions.
Final build assets: index-RlaabpnJ.css / index-omMrfKj2.js. The user can activate
them with a normal frontend-only manual restart; no rebuild/backend/Mongo
restart is needed. I5 read-only assessment need not wait for activation.

Safety: one additional font-only confirmation received explicit command
permission and was consumed once; 6 font requests, 5 successful responses
observed, 0 reported font failures. One mocked API, zero API forwarding,
7 local static requests, 3 candidate CSS responses, 0 unexpected requests/page
errors. Browser closed. No real credentials, DB changes, package installs,
service operations or Git mutations. Only scoped CSS, approved documents and
ignored verification/build/cache artifacts changed. No reusable network grant.

Next approval: Resume I5's read-only frontend test/coverage setup assessment?
No installs, coverage execution, component-test/MSW implementation, threshold
enforcement, app-data writes or service operations in that assessment.

## I5 frontend coverage: read-only setup assessment — 2026-12-08

[I5-ASSESS] Frontend test and coverage setup assessment - PASSED

What I ran: Read-only Git status, package/lockfile and installed-package metadata,
test/configuration inventory, application/auth/list/form sources and existing
unit/browser suites. No tests or network requests executed. This report append
is the pre-approved QA evidence write; no application/configuration files changed.

Result: showcase-app was clean after user commit 0ab7b75. Vitest 5.1.0 is
installed. Neither a coverage provider/configuration/report nor React Testing
Library, user-event, jest-dom, MSW or a DOM environment is present. Actual
application coverage is unknown, not zero. The previous 342 passing tests in
15 files are historical evidence, not a fresh I5 result or a UI coverage score.
Existing Node/server/harness tests must remain separate from DOM component tests.

Component-test gaps and proposed committed cases:
- Login/auth: session loading/restoration, CSRF-before-login, success/failure,
  logout and global 401 clearing/redirect. Existing browser evidence: auth.e2e.ts.
- Routes/roles: anonymous redirects, USER denied create/edit routes and write
  controls, ADMIN controls allowed. Existing browser evidence: roles.e2e.ts.
- Product list: loading/empty/error/retry, 350ms debounced search, category/price
  filters, pagination and sorting with asserted API parameters. Existing browser
  evidence: product-list.e2e.ts.
- Product form: client validation and server field errors, declared-fields-only
  POST, version-aware PUT, and 409 preserving entered values without silent
  retry/overwrite. Existing browser evidence: product-form.e2e.ts. Existing API
  client and price-validation unit tests do not replace these component cases.

Proposed infrastructure: Vitest-compatible coverage-v8, React Testing Library,
user-event, jest-dom, jsdom and MSW as development-only dependencies, with exact
compatible versions subject to an approved official-documentation lookup.
Use Node-only MSW handlers, synthetic credentials and isolated QueryClients;
fail on unhandled requests, reset handlers/state and clean up after each test.
No live API, real credentials, service startup, browser worker or database writes.
Keep existing Node tests in Node and component tests in a DOM environment.
Measure all eligible application source, including untested modules, separately
from server/QA-helper coverage. Do not exclude hard-to-test application code.

Proposed sequence: approve read-only compatibility lookup; then approve exact
development dependencies/test setup and baseline coverage execution; then approve
MSW-backed component batches and remeasurement. An 80% target is provisional
only; propose realistic metrics after measurement, with separate approval before
enforcing any build threshold. I5 overall remains in progress, not PASSED.

Safety: no secrets or local .env files accessed, package installs, test runs,
network traffic, service operations, production edits or Git mutations.

Next approval: I5-A read-only official version/compatibility lookup (NEEDS NETWORK;
no installation, execution or configuration edits).

## I5-A official dependency compatibility lookup — 2026-12-08

[I5-A] Read-only test-tool compatibility lookup - PASSED

What I ran: Official Vitest, Testing Library, MSW and jsdom documentation
lookups; read-only npm registry version/peer/engine queries; local Node and
lockfile version inspection. Initial sandbox registry query did not complete
and was cancelled; approved metadata queries then completed outside the sandbox.
No packages were installed and no test, build or service command ran.

Result: Node v22.22.1; locked React/DOM 19.3.1, React types 19.3.0,
Vitest 5.1.0, Vite 8.3.5 and TypeScript 6.0.3. Proposed exact development
dependency pins, checked against publisher metadata:
- @vitest/coverage-v8 5.1.0: exact Vitest 5.1.0 peer; browser peer optional.
- @testing-library/react 16.3.3: React/DOM/types 18 or 19 and DOM library 10.
- @testing-library/dom 10.4.2: Node >=18; explicitly include required peer.
- @testing-library/user-event 14.6.14: DOM library >=7.21.4; Node >=12.
- @testing-library/jest-dom 8.0.0: Vitest >=5 <6, DOM library >=10 <11,
  Node >=22; use its Vitest-specific setup import.
- msw 3.0.10: Node >=22.12.0; optional Vite >=6 / TypeScript >=5.9 peers fit.
- jsdom 29.1.1: Node ^20.19.0 || ^22.13.0 || >=24.0.0 fits current runtime.
  This is an intentional compatible pin, not the latest release: current
  jsdom 31.0.1 requires ^22.22.2 || ^24.15.0 || >=26.0.0 and excludes this Node.
No Node upgrade or optional browser/canvas/GraphQL package is proposed.
Declared compatibility is verified; installation/transitive resolution and
runtime compatibility remain to be tested in the next approved step.

Official guidance supports separate Vitest projects for Node versus DOM tests,
MSW setupServer from msw/node with lifecycle cleanup, and explicit coverage
include patterns so unimported source is measured. No browser worker or
production network mocking is needed. Preserve existing tests and app behavior.

Sources:
- https://main.vitest.dev/guide/coverage
- https://main.vitest.dev/guide/projects
- https://main.vitest.dev/config/coverage
- https://testing-library.com/docs/react-testing-library/intro/
- https://github.com/testing-library/jest-dom#with-vitest
- https://mswjs.io/guides/integrations/node
- https://github.com/jsdom/jsdom/releases
- Publisher metadata: npm view <package>@<version> version peerDependencies
  peerDependenciesMeta engines --json (exact pins above).

Safety: no secrets/.env access, app-data writes, app/service operations,
application/config changes or Git mutations. Only this pre-approved report
was appended; actual coverage remains unmeasured and I5 remains in progress.

Next approval: I5-B infrastructure and baseline only: install the exact pinned
dev dependencies above; update frontend package manifest/lock; add isolated
Vitest Node/DOM configuration, test-only MSW/provider setup and a setup smoke
test; add a coverage script and short README testing instructions; run existing
tests plus setup smoke, baseline coverage, lint, TypeScript and production build.
Generated coverage/build outputs stay ignored; enforce no coverage threshold.
No production component edits, application services, real API/DB traffic,
credentials or component behavior-test batches in this step. Downloads and
local dependency/config/report/build-artifact writes require this approval.

## I5-B infrastructure and baseline — 2026-12-08

[I5-B] Frontend test infrastructure and baseline coverage - BLOCKED

What I ran: Added the approved exact development dependency declarations,
isolated Node/DOM Vitest projects, application-source coverage configuration,
test typechecking command/config, MSW fail-closed lifecycle setup, isolated
QueryClient/router render helper, three setup smoke cases, and README guidance.
Attempted npm install --ignore-scripts --no-audit --no-fund with bounded network
timeouts; after diagnosing the executable mismatch, tried existing system npm
with the same peer checks and safety flags. Ran existing Node tests, lint and
test TypeScript checking. No existing tests/assertions or production code changed.

Result: Existing Node suite PASSED: 342 tests across 15 files. Lint PASSED.
Both npm installers failed in Arborist loadPeerSet with Cannot read properties
of null (reading 'edgesOut'). External default Node/npm: 22.23.4/10.9.9;
sandbox Node/npm: 22.22.1/9.2.0. Explicit system npm retry also failed. All
seven new direct test-tool packages remain unresolved; lockfile unchanged.
Test typechecking FAILED with eight missing-module/matcher diagnostics caused
by the absent dependencies. Component smoke tests, coverage, E2E typecheck and
production build were not run; no baseline percentage or threshold claimed.

Likely cause: npm dependency-graph/peer resolution failure (not a demonstrated
incompatible peer range). The final resolver activity involved optional peer
resolution including Vite; this alone does not establish the offending package.
Proposed next step: separately approved isolated minimal-manifest resolver
diagnosis to identify the conflicting graph/metadata, then retry the exact pins.
Do not use --force/--legacy-peer-deps, delete the existing lockfile/dependencies,
upgrade npm/Node or change approved versions without separate approval.

Diff summary: package.json has pinned dev tools and coverage/test-typecheck
scripts; new vitest.config.ts and tsconfig.test.json; new test/{server.ts,
setup.ts,render.ts,setup.test.tsx}; README setup and explicit blocked-status note;
this QA report appended. Application source, existing Vite config/security
policy, backend, database, Git index and package-lock.json unchanged. Draft
component setup is not yet runtime-verified; default test execution now also
selects its component project and will require the missing dependencies.

Safety: registry-only install/metadata traffic; lifecycle scripts/audit disabled;
no real credentials, secret files, live application API/DB traffic, browser
downloads or service operations. No application restart required. No commits.

Next approval: investigate I5-B dependency resolver in an isolated temporary
manifest, without tool upgrades or bypassing peer validation, then report the
minimum correction before applying any change outside the approved exact pins.

## I5-B resolver investigation — 2026-12-08

[I5-B-RESOLVER] Isolated npm dependency-resolution investigation - PASSED

What I ran: Temporary minimal manifests and lockfile-only npm resolutions with
peer validation enabled, lifecycle scripts/audit disabled and bounded registry
timeouts. Compared DOM, MSW/Vite, coverage/Vitest, matcher/Vitest and Vitest-only
graphs. Inspected only package names/stack frames from resolver logs and public
publisher peer metadata. Finally resolved temporary copies of the full project
manifest and existing lockfile with the proposed single Vitest alignment.

Result: DOM tools and MSW/Vite probes PASSED. Coverage/Vitest, matcher/Vitest
and even plain Vitest 5.1.0/Vite 8.3.5 reproduced edgesOut failure without any
project lockfile or installed dependencies. Therefore existing repository files
or node_modules corruption is not required to reproduce the failure. Resolver
activity included optional browser 5.1.2 packages while requested Vitest was
5.1.0; publisher metadata confirms browser 5.1.2 requires Vitest 5.1.2.
This localizes the failure to npm peer-graph resolution around Vitest; it does
not establish the exact upstream npm implementation defect.

The single temporary override vitest: 5.1.0 PASSED; overriding only
@vitest/browser did not. An initial multi-override reference form using $vitest
failed with Unable to resolve reference; the successful candidate uses the
literal exact version. The full manifest plus copied original lockfile then
PASSED lockfile-only resolution in eight seconds with direct Vitest pinned
5.1.0 and overrides.vitest set to 5.1.0. Comparison: zero existing package
version changes, zero removed entries, 106 new entries; Vitest and coverage
provider both resolve to 5.1.0. Installation/runtime remain unverified.

Proposed minimum repository correction, NOT APPLIED: change the existing
Vitest range ^5.1.0 to its already-installed version 5.1.0; add the single
top-level overrides entry vitest: 5.1.0. This aligns nested references without
adding browser packages, bypassing peer checks, upgrading tools or deleting
existing dependencies/lockfile. Document the reason, then retry the previously
approved pinned installation and remaining I5-B verification after approval.

Safety: no repository manifest/lockfile/application/config edits in this
investigation; only this pre-approved report appended. Temporary manifests and
generated lockfiles retained outside the repository. No package extraction,
lifecycle execution, tests/builds, service operations, credentials/secret files,
live application traffic, database writes or Git mutations. Prior 342-test/lint
results were not rerun. I5-B overall remains BLOCKED pending approved correction
and successful installation, smoke/type checks, coverage and build verification.

Next approval: apply the exact Vitest pin/single override and README explanation;
retry exact-pinned development dependency installation with scripts/audit off;
complete I5-B smoke/existing tests, baseline coverage, lint, test/E2E TypeScript
and production build. No threshold enforcement or production behavior changes.

## I5-B installation recovery and completed baseline — 2026-12-08

[I5-B] Frontend test infrastructure and baseline coverage - PASSED

What I ran: Applied the approved direct Vitest 5.1.0 pin and single matching
override; installed the seven exact development test-tool dependencies with
lifecycle scripts and automatic audit disabled. Completed test-only Node/DOM
configuration, MSW/provider setup and three infrastructure smoke tests. Updated
README with commands, alignment rationale and actual baseline; ESLint now ignores
generated coverage output in addition to dist (no source rule disabled).
Ran npm run test, npm run test:coverage, npm run lint (also after coverage output
existed), npm run typecheck:test, npm run typecheck:e2e, npm run build,
npm ls --depth=0, editor diagnostics, generated-output ignore checks, lockfile
comparison and git diff --check.

Result: Dependency installation PASSED (106 packages added). No existing locked
package versions changed and no existing entries removed. Plain and coverage
test runs each PASSED 345 tests in 16 files: all 342 existing cases plus three
new smoke cases. Lint, test/E2E TypeScript, production TypeScript/build,
dependency tree and whitespace checks PASSED; inspected configuration editor
diagnostics reported no errors. No existing test file/assertion was changed.

Application baseline (all 13 eligible src TS/TSX modules, including unimported
UI/bootstrap; excluding tests/declarations and non-application QA/server code):
- Lines: 12.24% (36/294).
- Statements: 11.14% (39/350).
- Functions: 9.09% (12/132).
- Branches: 9.96% (30/301).
The price helper and style-cache modules are represented and fully covered;
auth context, route/layout and page modules are currently unexecuted in Vitest.
Existing browser suites are separate evidence, not part of this percentage.
HTML, LCOV and JSON-summary coverage reports are generated under ignored
frontend/coverage. No threshold is enforced; 80% is not yet a justified gate.
Reassess thresholds after the approved component behavior-test batches.

Debugging evidence: the initial draft used MSW 2's onUnhandledRequest option.
MSW 3's installed type declarations rejected that property; a deliberately
unhandled synthetic GET logged a warning and attempted localhost:5173 with
zero bytes written before its socket closed. No credentials/body were involved.
Corrected the new test setup to MSW 3's onUnhandledFrame. Its thrown error is
converted by MSW to an intercepted 500 response, not a rejected fetch promise;
the smoke assertion now verifies that actual response and generic guard message.
An after-test counter fails unexpected blocked frames even when UI code catches
the error; only the explicit guard probe permits exactly one. Final full runs
passed without the initial passthrough warning. No existing assertion weakened.

Build: original asset names retained, including index-RlaabpnJ.css and
index-omMrfKj2.js. Main JS 1005.99 kB / gzip 304.69 kB; Vite warns that it exceeds
500 kB. Warning recorded, not hidden or fixed outside this scope.

Diff summary: frontend/package.json and package-lock.json; new frontend/
vitest.config.ts, tsconfig.test.json, test/server.ts, test/setup.ts,
test/render.ts and test/setup.test.tsx; generated-coverage ignore in existing
frontend/eslint.config.js; README and this report. Application frontend source,
Vite serving/CSP configuration and all backend files unchanged. No service
restarts, browser downloads, real credentials, product/DB writes, production
code changes or Git mutations. Local secret files were not inspected or printed.
I5-B is complete; overall I5 remains in progress pending component behavior tests.

Next approval: I5-C auth/routes/roles component batch, using the approved
MSW-based infrastructure and synthetic data only. Proposed new files:
src/pages/LoginPage.test.tsx, src/auth/AuthContext.test.tsx, src/App.test.tsx
and test-only fixtures/helpers as needed. Cover login success/failure and CSRF
sequence, loading/session restoration/logout/401, anonymous route redirects,
USER hidden write controls/direct-route denial and ADMIN permitted controls.
Preserve production behavior/existing tests; run focused/full tests, coverage,
lint, test/E2E TypeScript and build; append this report. No dependencies,
credentials, live app/DB access or service restarts proposed.

## I5-C auth, route and role component tests — 2026-12-08

[I5-C] Auth/protected-route/role component regression batch - PASSED

What I ran: Added src/pages/LoginPage.test.tsx (five cases),
src/auth/AuthContext.test.tsx (six cases) and src/App.test.tsx (seven cases),
plus test-only fixtures and a boolean-only fetch-credential observer. Hardened
test setup to omit DOM-query failure snapshots so form values cannot be dumped.
Ran focused component tests, full npm run test:coverage, npm run lint,
npm run typecheck:test, npm run typecheck:e2e, npm run build and editor checks;
updated README and this report. No new dependencies or production-code edits.

Result: Focused batch PASSED 18/18. Full coverage suite PASSED 363 tests in
19 files, including all previous 345 cases. Final lint, test/E2E TypeScript,
production TypeScript/build and editor checks PASSED. Existing source/tests
and their assertions remain unchanged. Generated production asset names are
unchanged; the existing >500 kB main-JS warning remains, not hidden or fixed.

Covered behavior:
- Login: accessible fields/disabled incomplete form; CSRF before login; trimmed
  username and declared request fields; cookie credential mode; success route
  and no browser storage; invalid-credentials ProblemDetail; network fallback;
  failed CSRF prevents login submission.
- Session: loading until /me resolves; ADMIN/USER restoration and role flag;
  mid-session 401 clears user/cache and redirects; logout sends CSRF and clears
  user/cache on both success and network failure; unavailable /me grants no role.
- Actual App: anonymous protected-route redirect; USER lacks create/edit/delete
  controls and cannot open create/edit directly; ADMIN has write controls and
  can open both forms. Auth/route components are real, not mocked. Only the
  query-client constructor is wrapped to disable retries/retention and provide
  cleanup of App's otherwise-private client; no query/authorization result mocked.

Coverage (same 13 application modules and exclusions as I5-B): lines 57.82%
(170/294), statements 53.71% (188/350), functions 45.45% (60/132), branches
46.84% (141/301). Prior lines 12.24%, branches 9.96%. Login is 100% lines/
92.30% branches; auth context 100% lines/60% branches; App 78.94% lines/90%
branches. These are component metrics, not a claim of exhaustive auth/security
coverage or a replacement for backend authorization/browser cookie tests.
Product list/form behavior batches remain; no threshold enforced.

Debugging: initial failures came from a test-probe output element's implicit
status role and credential checks on MSW's reconstructed Request. The probe now
uses an unambiguous span; credential assertions instead inspect the real fetch
init through a forwarding observer retaining only booleans, while MSW still
checks CSRF/body shape. Username/body/CSRF/cookie assertions retained. Build
initially lacked jest-dom augmentation because the app tsconfig excludes the
external setup file; added type-only imports in the three new tests. No app
config/type escapes or existing assertions weakened. Final focused/full tests
and static/build reruns passed after these test-only corrections.

Safety: synthetic qa- identities/products and ephemeral generated form input
only, no real credentials/environment access, secret-file inspection, request
body logging, live API/DB requests, data writes, downloads, service operations
or Git mutations. MSW rejects unhandled traffic and the after-test counter
remains enabled. Reports/build outputs stay ignored. No restart required.

Next approval: I5-D product-list and form component batch: loading/empty/error/
retry; debounced search, filters, sorting/pagination with API-parameter assertions;
client/server field validation; declared-fields POST, version-aware PUT and 409
preserving input without silent overwrite/retry. Use synthetic MSW fixtures,
preserve production behavior and existing assertions; focused/full tests,
coverage, lint, test/E2E types and build plus README/report updates. Then propose
realistic coverage thresholds for separate approval. No live services/data or
additional dependency installation proposed; report any discovered app defect
and seek approval rather than changing production code.

## I5-D product-list and form component tests — 2026-12-08

[I5-D] Product-list/form/version-conflict component regressions - PASSED

What I ran: Added src/pages/ProductsPage.test.tsx (six cases) and
src/pages/ProductFormPage.test.tsx (27 cases, including 20 table-driven invalid
input cases). Ran focused tests, full npm run test:coverage, npm run lint,
npm run typecheck:test, npm run typecheck:e2e, npm run build, editor diagnostics
and git diff --check. Updated README and this report. No dependencies added,
production edits or existing test/assertion changes.

Result: Focused PASSED 33/33. Full coverage suite PASSED 396 tests in 21 files,
retaining all previous 363 cases. Lint, both test/E2E TypeScript checks,
production TypeScript/build, editor diagnostics and whitespace checks PASSED.
Main build assets remain index-RlaabpnJ.css / index-omMrfKj2.js; existing large
JS chunk warning remains. No application defect demonstrated by this batch.

List cases: pending skeleton rows, empty result, RFC ProblemDetail/retry,
network fallback, exact 350ms debounce boundary and trimmed query/page reset;
page-size/default sort, next page, ascending/descending toggle, category and
min/max-price query parameters, clearing filters. Requests inspected as URL
parameters only through MSW; no live API.

Form cases: required fields and numeric/name/category/description/tag limits;
invalid JSON/non-object specs, operator-like key, key count/depth/string/array/
numeric precision limits. Invalid forms send no CSRF/write request, enforced
by the existing unhandled-network guard. Valid create checks exact declared
fields, trimming/conversion/nested specs, CSRF/cookie mode and cache invalidation.
Server errors are associated with individual fields; editing clears only the
relevant field error and form banner. Edit-load errors are controlled. PUT uses
the loaded version; 409 retains unsaved values, shows the conflict, keeps the
form and makes exactly one mutation without silent retry. Successful update
has disabled pending state and navigates; network save failure retains input.

Debugging: first focused run PASSED 31/33. Two failures were harness issues:
an assumed MUI sort-control accessible name and garbage-collected inactive
test cache entries. Sort lookup is now scoped to the actual column header;
only deliberately seeded inactive cache fixtures get infinite retention for
invalidation assertions, still cleared by the shared unmount cleanup. All
assertions retained. Edit-load error handler is registered before rendering to
avoid a timing race. Focused/full reruns passed after test-only corrections.

Coverage (same 13 application modules, no new exclusions): lines 82.99%
(244/294), statements 84% (294/350), functions 75% (99/132), branches 76.41%
(230/301). Prior I5-C lines 57.82%, branches 46.84%. ProductFormPage is 96.25%
lines/90.15% branches; ProductsPage 77.77%/72.13%. These are aggregate metrics,
not proof of exhaustive per-component behavior or real Mongo conflict handling.

Threshold proposal, NOT APPLIED: global 80% lines, 80% statements, 75%
functions and 75% branches. 80% is realistic for lines/statements now; functions
and branches use the current level rounded down to five-point increments.
Function coverage has no headroom at the proposed gate. Do not impose per-file
80% or hide cold modules: dashboard/bootstrap/not-found/error-boundary and
delete-dialog branches remain incompletely covered by Vitest. Browser suites
are separate evidence; additional component cases can raise these gates later.

Safety: only synthetic qa- fixture products, locally intercepted MSW mutations
and generated test/build artifacts. No external network, real credentials,
secret-file inspection, live API/DB traffic or data writes, service operations,
Git mutations or production behavior changes. No restart required. I5 requested
component-test work and threshold proposal are delivered; threshold enforcement
requires separate approval and I6 was not started.

Next approval: enforce the proposed global thresholds in test:coverage, update
README/report and rerun coverage/static verification. Keep all source modules
included, preserve tests and add no production changes. Alternatively retain
report-only coverage and explicitly approve proceeding to I6 separately.

## I5 approved coverage enforcement verification — 2026-12-08

[I5-GATE] Enforce approved coverage thresholds and verify - FAILED

What I ran: Added global Vitest coverage thresholds (lines/statements 80%,
functions/branches 75%) without changing source inclusion or exclusions.
Ran npm run test:coverage, npm run lint, npm run typecheck:test,
npm run typecheck:e2e and npm run build. Also ran a targeted negative control:
npm run test:coverage -- --project node src/validation/productPrice.test.ts
--coverage.thresholds.lines=100
--coverage.reportsDirectory=coverage/gate-negative-control.
Only configuration and approved README/report edits in this step.

Result: Full run FAILED: 395 passed, one failed, 396 total across 21 files.
Failure: ProductsPage.test.tsx:96, sends page/sort/category/price parameters
and clears filters; expected last observed page parameter "1", received "0"
after the Next click. This is a test-behavior failure, not a reported coverage
threshold deficit. Full run ended without refreshing its coverage summary;
prior I5-D percentages must not be presented as a fresh gated success.
Lint, test/E2E TypeScript and production TypeScript/build all PASSED.
Negative control PASSED its expected-failure check: 30/30 helper tests passed,
but process exited 1 with explicit threshold errors, including 0.34% lines
versus the temporary 100% minimum. Its reports are separate/ignored; configured
thresholds remain 80/80/75/75. Existing bundle-size warning remains unchanged.

Likely cause: ProductsPage's mount-time search effect schedules setPage(0)
after 350ms even for the initial empty search. A sufficiently early Next click
can race that timer under parallel coverage/static-check load. Source supports
this explanation, but the exact failing request/timer sequence was not captured;
do not claim the cause is proven or classify it as only a harness defect yet.

Proposed next step, NOT APPLIED: deterministic component diagnostic with
controlled timers and explicit request-sequence assertions around initial
settling/Next. If it is only fixture synchronization, propose a test-only
correction retaining pagination assertions. If it demonstrates a real initial
page reset, report the production defect and obtain separate fix approval.
Do not add retries, suppress the case, extend timeouts blindly or weaken checks.
Then rerun the full coverage gate sequentially to reduce diagnostic contention.

Safety: MSW/synthetic data only, no external traffic/dependency installs,
credentials/secret-file access, live app/DB writes, production/test-code edits,
service operations or Git mutations. No restart required. Current I5 closure
is BLOCKED by the failed pagination verification; I6 has not started.

Next approval: focused deterministic pagination/debounce investigation and
report; no production fix or assertion change without the applicable approval.

## I5 pagination/debounce diagnostic — 2026-12-08

[I5-DIAG] Deterministic pagination/debounce investigation - PASSED

What I ran: Added test/pagination-diagnostic.test.tsx with two diagnostic-only
MSW component cases. Captured only page/query parameters and controlled the
component's 350ms mount timer, preserving real request/query scheduling. Ran
the focused diagnostic, lint and test TypeScript checking. No production edits
or existing assertion changes; no full coverage/build/E2E rerun in this step.

Result: Two diagnostic cases PASSED, confirming an application behavior defect
rather than merely a flaky assertion. With Next before the unchanged mount
debounce fires, requests are page 0 -> page 1 -> page 0. With that callback
completed before Next, requests are page 0 -> page 1. q remains absent and the
search field empty in both cases. All sequence assertions are exact. Final
lint and test TypeScript checks PASSED; whitespace check PASSED. These passing
diagnostics reproduce bad behavior and do not mean I5/gated verification passed.

Root cause: ProductsPage.tsx:36-39 schedules setPage(0) on initial mount, even
though the trimmed input equals the already-applied empty search. Its delayed
callback can reset a user's early navigation, explaining why execution timing
changes the original pagination test result. No extra backend request or data
mutation is needed to trigger it.

Diagnostic harness: initial global fake-timer attempt stalled MSW/query
scheduling and timed out twice; replaced only in this NEW diagnostic with
control of the component's 350ms callback. Other timers run normally; a real
placeholder timer handle remains cancelable by ordinary effect cleanup.
A Node/DOM timer-return type mismatch was corrected using a DOM Window timer
interface, without type escapes. Final two-case diagnostic passed twice with
identical asserted sequences. No assertion was weakened to accept a fix.
The file explicitly labels its bad-behavior assertions as temporary diagnostic
evidence, not a permanent product contract; convert to preservation regressions
when correcting the source rather than keeping tests that require the bug.

Proposed correction, NOT APPLIED: compute the normalized search in the effect;
return without scheduling when it equals applied search; otherwise retain the
350ms timer and reset page only when applying that actual search change. Include
both searchInput and search in the effect dependencies. This preserves genuine
debounced search and page reset, and prevents initial/no-op search from resetting
pagination. No timeout/retry increase, assertion removal or coverage exclusion.

Safety: test-only changes and this pre-approved report; synthetic fixture GETs
fully intercepted, no real credentials/secret files, external network, live API
or DB traffic/writes, dependency installs, service operations or Git mutations.
No restart needed for this diagnostic. Production defect/I5 closure remain open.

Next approval: apply the narrow ProductsPage effect correction; convert the
temporary diagnostic to durable page-preservation regressions for initial and
unchanged normalized search while retaining real-change debounce assertions;
update README/report; run focused tests, then full gated coverage sequentially,
lint, test/E2E TypeScript and build. Production-serving frontend requires normal
manual restart after an approved source fix/build; backend/Mongo do not.

## I5 pagination correction and final gated verification — 2026-12-08

[I5-FINAL] Approved pagination correction and coverage gates - PASSED

What I ran: Changed only ProductsPage's search effect in production: compare
trimmed input with applied search before scheduling, retaining the 350ms timer
and page reset for actual changes; include both state values in dependencies.
Replaced temporary pagination-diagnostic.test.tsx (bad-behavior reproduction)
with pagination-regression.test.tsx (three preservation cases). Kept all six
existing list tests and their assertions unchanged. Ran focused list/regression
tests, then full npm run test:coverage without overlapping build/static checks;
after it completed, ran lint, test/E2E TypeScript, production build, editor
diagnostics and git diff --check. Updated README and this report.

Result: Final focused selection PASSED nine cases; full gated suite PASSED
399 tests in 22 files, zero failures. This includes all 396 preceding regression
cases plus three new preservation cases. All approved aggregate coverage gates
passed: lines 83.10% (246/296) >=80; statements 84.13% (297/353) >=80;
functions 75% (99/132) >=75; branches 76.56% (232/303) >=75. No denominator
exclusions, thresholds, timeouts, retries or existing assertions relaxed.
Lint, test/E2E TypeScript, production TypeScript/build, editor diagnostics and
whitespace checks PASSED. The previous negative-control evidence remains
valid; it was not rerun or substituted for this successful full coverage run.

Behavior verified: mount with empty search schedules no reset; whitespace-only
input preserves page 1; after applying a real search, adding surrounding
whitespace preserves page 1 and its query. Exact MSW query sequences and absence
of new no-op debounce callbacks are asserted; prior real-change test still
checks 349/350ms boundary, trimming and reset to page 0. No diagnostic remains
that requires the original bug to exist. The application now meets the intended
pagination behavior, not merely a delayed test setup.

Diff for this correction: narrow ProductsPage.tsx effect, converted test-only
diagnostic/regression file, README and report. All prior I5 setup/tests remain
uncommitted as requested; no Git mutations. Production bundle now
index-Bkjh3Ve8.js (1006.02 kB / gzip 304.70 kB); CSS remains index-RlaabpnJ.css.
Existing >500 kB JS warning recorded, no bundling change in this task.

Safety: local MSW synthetic fixtures only; no live API/DB traffic, real
credentials, secret-file inspection, external network/downloads, database
writes or service operations. Generated reports/build assets stay ignored.
The standalone frontend has NOT been restarted or its runtime activation
claimed. User should manually restart npm start from frontend to serve the
rebuilt fix; backend and Mongo need no restart. Vite users instead receive HMR.

I5 status: PASSED/complete for requested tests, measured coverage and approved
gate enforcement. Remaining cold Vitest paths and aggregate-gate limitations
are documented, not represented as full per-file or browser coverage. I6 has
not started. Next handoff: user stages/commits I5 manually, activates the frontend
build, then separately approves I6 planning/preflight (three no-retry E2E runs
require their own prerequisites, credential/data-safety and runtime approval).

## Clearshelf branding and single-line login headline — 2026-12-08

[BRAND-CLEARSHELF] Focused branding/layout change - PASSED

What I ran: Replaced current frontend Fieldnote branding with Clearshelf;
introduced a shared shelf-style SVG in login/header/favicon; updated browser
metadata, footer, preview alt text and existing test/E2E selectors. Regenerated
both synthetic catalog preview images so their embedded header/footer branding
matches. Replaced the headline's 20ch wrapping constraint with responsive
container-based sizing and no-wrap. Ran full gated Vitest coverage, lint,
test/E2E TypeScript, production builds, editor diagnostics, stale-brand text
scan and git diff --check. Ran locally fulfilled candidate browser checks at
nine widths, without starting or contacting an application service.

Result: 399 tests PASSED in 22 files. Coverage gates remain passing: 83.10%
lines, 84.13% statements, 75% functions and 76.56% branches. Lint, test/E2E
TypeScript, build, editor and whitespace checks PASSED. No current frontend
source text references to the old brand remain; historical documentation was
not rewritten. New SVG replaces the old initial-letter asset; preview PNGs
were recaptured from the real candidate components with synthetic read-only data.

Responsive evidence: 320, 375, 380, 381, 390, 768, 1280, 1440 and 1920px.
Headline has one rendered line and fits its container/document at each width;
header branding fits without overlapping navigation, including the existing
wrapped mobile navigation. At 320px headline size is about 12.7px; at 390px,
16px. All browser documents/assets/API responses were locally fulfilled, external
requests and WebSockets blocked, with no API forwarding. Fonts were fallback
fonts because remote font traffic was blocked. Do not present this as a
production-font render or full live role/accessibility/E2E verification.

Final build: index-B-uXvAu8.css / index-BzkYrMlr.js, new Clearshelf SVG and
recaptured preview assets. Existing >500 kB JS warning remains, not suppressed.
Existing test assertions were preserved except intentional branding strings;
no auth/API/backend behavior changes, additional packages, real credentials,
secret-file inspection, live API/DB access/writes, service operations or Git
mutations. Screenshot asset regeneration is the requested design work, not
manual bitmap editing or a live-data capture.

Documentation: README overview and this note were added after explicit user
approval. No tests rerun solely for this documentation-only follow-up; results
above refer to the preceding branding verification. Standalone frontend runtime
activation is not claimed: user must manually restart the frontend after build;
backend/Mongo need no restart. I6 remains unstarted and will resume only with
separate approval when the user is ready this evening.

## I6 E2E stability - 2026-12-08

[I6] E2E stability - FAILED

- Preflight: frontend HTTP 200; backend HTTP 200; exported credential variables present; Playwright retries 0.
- Run 1: 10 passed entries (including setup), then `QA_RATE_LIMITED`; process exit 1.
- Runs 2-3: not run because the backend rate limiter blocked continuation.
- Brand scan: current E2E assertions inspected use `Clearshelf`; no `Fieldnote` assertion found.
- Cause: live backend login rate limit; proposed fix: user restarts backend with the approved temporary two-minute `LOGIN_RATE_LIMIT_WINDOW`, then separately approves rerun.

I6 rerun after user restart - FAILED

- Health: frontend HTTP 200; backend HTTP 200.
- Run 1: 10 passed reporter entries, then `QA_RATE_LIMITED`; exit 1.
- Run 2: 0 passed entries; first test `E2.anonymous-invalid` was `QA_RATE_LIMITED`; exit 1.
- Run 3: 0 passed entries; first test `E2.anonymous-invalid` was `QA_RATE_LIMITED`; exit 1.
- No flaky test could be isolated; all failures share the live login limiter. No fix applied.

I6 second rerun after shorter limiter window - FAILED

- Health: frontend HTTP 200; backend HTTP 200.
- Run 1: 10 passed reporter entries, then setup `QA_CHECK_FAILED`; exit 1.
- Run 2: 10 passed reporter entries, then setup `QA_CHECK_FAILED`; exit 1.
- Run 3: 10 passed reporter entries, then setup `QA_CHECK_FAILED`; exit 1.
- No flaky test identified; the same sanitized setup failure repeated. Clearshelf assertions remain current; no production fix applied.

I6 E5/setup diagnosis - 2026-12-08

- Isolated `E5.create-edit-validation-and-conflict`: PASSED.
- Isolated `4C2.admin-cookie-session-reads-and-logout`: failed in setup with sanitized `QA_CHECK_FAILED`.
- Cause: 4C2 requires the standalone nonce server (`app-style-nonce` and no Vite client); the active frontend is Vite development mode.
- Proposed correction: user-run the existing built frontend with `npm start` on port 5173, then rerun I6. No code fix applied.

I6 rerun with standalone frontend - FAILED

- Health: frontend HTTP 200; backend HTTP 200.
- Candidate markers: nonce present with length 32; Vite client absent; `Cache-Control: no-store` present.
- Runs 1-3: each had 10 passed reporter entries, then setup `QA_CHECK_FAILED`; exit 1.
- Isolated `4C2.admin-cookie-session-reads-and-logout`: setup `QA_CHECK_FAILED`.
- Earlier Vite-mode diagnosis is disproved; remaining cause is not exposed by the safe reporter. Proposed fix: targeted non-secret 4C2 assertion diagnosis; no code fix applied.

I6 targeted 4C2 diagnosis - 2026-12-08

- Functional 4C2 diagnostic: login 200; product count 500; stats total 500; reload 200; logout 204; post-logout 401; cookie/security booleans passed.
- Counter diagnostic: two external font requests are blocked by the 4C2 route, while the test expects zero blocked requests.
- Source: `frontend/src/styles.css` imports Google Fonts; the standalone runner command variables do not disable that import.
- Proposed correction requires separate approval: remove/avoid the external font import for this QA path or revise 4C2 to explicitly allow the reviewed font origins. No code/test change applied.

I6 reviewed-font adjustment verification - FAILED

- Applied test-only allowance for GET requests to the two reviewed font origins in `proxy-admin.e2e.ts`.
- Isolated 4C2 still failed with sanitized `QA_CHECK_FAILED`; counters independently measured as 0 blocked, 1 login, 1 logout, 0 WebSockets, 0 page errors.
- Functional non-secret diagnostic remained passing; the exact remaining fixture/assertion failure is not exposed by the repository sanitizer.
- No production code or frontend runner command change applied. Further diagnosis requires a separately approved temporary safe checkpoint or test adjustment.

I6 temporary checkpoint diagnosis - 2026-12-08

- Temporary source-line-only checkpoints were added and removed from test support; no diagnostic artifacts remain.
- The repository sanitizer removed the underlying 4C2 error before reporter delivery, so no assertion line could be identified.
- Independent non-secret reproduction passed all functional checks and all five 4C2 counters; isolated repository 4C2 remains `QA_CHECK_FAILED`.
- Retained only the approved reviewed-font-origin allowance in `proxy-admin.e2e.ts`; no production or runner-command change applied.

I6 timing diagnosis - 2026-12-08

- Clean isolated 4C2 after removing diagnostics: FAILED with `QA_CHECK_FAILED`.
- The same test passed only while temporary allowlisted stage output was inserted, then failed again after removal.
- This demonstrates a timing-sensitive test/fixture race, not missing credentials, frontend bootstrap, backend health, or product data.
- Proposed correction: add a deterministic readiness synchronization at the affected 4C2 boundary; do not use arbitrary sleeps or retain diagnostic logging. No fix applied.

I6 approved-fix verification - 2026-12-08

- Health: frontend HTTP 200; backend HTTP 200.
- Applied and tested explicit font readiness plus network-idle waits; isolated 4C2 still failed with sanitized `QA_CHECK_FAILED`.
- Ineffective waits were reverted; the reviewed-font-origin allowance remains as the approved test-only adjustment.
- I6 remains FAILED; further changes require separate approval for sanitized fixture-level diagnosis.

I6 approved fixture diagnosis - 2026-12-08

- Temporary coarse diagnostic emitted only a category; result was `unknown` because the sanitizer/runner did not expose the originating assertion.
- No diagnostic code remains in test support.
- I6 remains FAILED; no safe evidence identifies a justified code fix.

I6 alternate diagnosis - 2026-12-08

- Temporary source-location capture produced no file, indicating the failure occurs before the guarded fixture teardown is entered.
- Temporary diagnostic code and files were removed.
- I6 remains FAILED; the remaining failure is outside the safely observable fixture path.

I7 one-command verifier - FAILED - 2026-12-08

- Added executable `scripts/verify.sh`; it is fail-fast, does not read `.env`, supports backend/frontend-only modes, and makes E2E opt-in.
- Frontend lint: PASSED; frontend E2E typecheck: PASSED.
- Frontend unit tests: FAILED, 398 passed and 1 failed (`ProductsPage.test.tsx`, debounce search assertion); build was not run because the verifier stopped at the first failure.
- Backend verify was not run by the agent; exact command is `./scripts/verify.sh --backend-only`.

I7 one-command verifier - PASSED - 2026-12-08

- Focused ProductsPage test: 6/6 passed after the approved pending-timer flush; no production code changed.
- Frontend verifier: lint passed; E2E typecheck passed; 22 test files and 399 unit tests passed; build passed.
- Verifier completed with `VERIFY PASSED` and exit 0; E2E remains opt-in and backend remains user-run.

I8 testing guide - PASSED - 2026-12-08

- Added root `TESTING.md` covering backend, frontend, E2E, accessibility, responsive checks, required variables, QA data rules, failure interpretation, and sanitized results.
- Forbidden-content scan passed: no secrets, hostnames, IP addresses, local paths, or remediation-plan findings.
- Markdown and repository diff validation passed.
