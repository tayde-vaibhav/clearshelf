# Testing guide

This guide describes the committed backend, frontend, and browser-test checks.
Run commands from the repository root unless a command changes directory.

## Required environment

Never commit or print secret values. Export credentials in the shell that runs
the tests; do not load `.env` files from automation.

- Backend development runs require `MONGODB_URI` and the development security
  credentials described in `SECURITY.md`.
- Backend tests use the repository's owned MongoDB Testcontainers setup and do
  not require a development database URI when Docker is available.
- Browser tests require `DEV_ADMIN_PASSWORD` and `DEV_USER_PASSWORD`. The
  default usernames are `admin` and `user`; optional username overrides are
  `DEV_ADMIN_USERNAME` and `DEV_USER_USERNAME`.
- Frontend development uses `VITE_BACKEND_PROXY_TARGET` for the development
  proxy and `VITE_API_BASE_URL` for the browser API base. Do not put secrets in
  `VITE_*` variables.

If a required variable is absent, stop and report the missing variable. Do not
search for it in files or print its value.

## Backend tests

From the backend module:

```bash
./mvnw test
./mvnw clean verify
```

The full verification includes packaging and JaCoCo checks. It also starts an
owned test database when the environment supports Testcontainers. Do not point
tests at the development database, reuse a test container, or disable cleanup.

## Frontend checks

From the frontend directory:

```bash
npm ci
npm run lint
npm run typecheck:e2e
npm run test
npm run build
```

The unit suite is run by Vitest. The build performs the production TypeScript
check and bundling. A bundle-size warning is informational unless the command
exits non-zero.

## Browser and accessibility checks

The standard Playwright suite is headless, uses no retries, and requires the
two browser credential variables listed above:

```bash
npm run test:e2e
```

The browser suite must use only `qa-`-prefixed records created by its guarded
helpers. It must remove those records in cleanup and leave the product count at
500. Never save authentication state, cookies, traces, screenshots, videos,
passwords, tokens, or response bodies.

Additional committed checks are:

```bash
npm run test:a11y
npm run test:responsive
```

The persona-based UAT suite is opt-in. It uses the exported development
credentials, creates only guarded `qa-` data, removes its state file after the
run, and asserts the product count returns to 500:

```bash
cd frontend
npm run test:uat
```

Run it three separate times with retries disabled when checking stability.
Classify unavailable services, sanitized runner failures, and rate limiting as
`BLOCKED`; do not change application assertions or RATE_LIMIT to obtain a
pass. Screenshots are failure-only and all Playwright artifacts are ignored.

Use the repository verifier for the CI entry point. It runs backend verification
first, then frontend lint, E2E typecheck, unit tests, and build. Browser tests
are opt-in:

```bash
./scripts/verify.sh
./scripts/verify.sh --e2e
./scripts/verify.sh --uat
./scripts/verify.sh --backend-only
./scripts/verify.sh --frontend-only
```

The verifier fails at the first failed stage, does not read `.env`, and checks
required credentials and running services only when E2E is requested.

## Interpreting failures

- Missing variable or unavailable service: `BLOCKED`; prepare the environment
  and rerun without changing the application.
- Non-zero lint, typecheck, test, build, or E2E exit: `FAILED`; preserve the
  first failure, fix the narrowest cause, and rerun the affected stage.
- A later successful rerun supersedes an earlier transient failure only when
  the relevant code and environment are unchanged.
- For browser failures, first check credentials, service readiness, rate
  limiting, the 500-record baseline, and cleanup status. Do not weaken guards
  or add retries to conceal flakiness.
- A test that passes only with retries, diagnostics, or altered data is not a
  stability pass.

## Sanitized QA summary

The completed QA record reports the previously executed groups as passed except
for the remaining I6 browser-stability item. I6's functional checks and data
invariants were observed during diagnosis, but the committed isolated runner
still returned a sanitized `QA_CHECK_FAILED`, so I6 is recorded as failed and
requires follow-up. I7 is passed: the verifier is committed, and its frontend
lint, E2E typecheck, 399 unit tests, and production build passed. No secrets or
open security findings are reproduced in this summary.
