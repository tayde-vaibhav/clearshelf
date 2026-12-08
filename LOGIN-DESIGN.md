# Fieldnote public sign-in design

## Status and scope

Hero/sign-in implementation checkpoint, not a completed or verified redesign.
The user approved a Hallmark redesign of the existing `/login` page, retaining
Fieldnote branding and sign-in behavior. Static verification, rendered hero
review, lower-page sections and final verification are separate approval gates.
Test-codification item I5 remains deferred until this design work is settled.

Latest checkpoint (2026-12-08): both remaining layout-polish findings are
**resolved and verified** against the newly compiled CSS. The guarded real-font
Hallmark confirmation returned **0 FAIL, 0 REFLEX, 0 WARN**, one informational
note and exit 0, without waivers. Static checks/build and 342 unit tests passed.
Verification used a test-only compiled-CSS response override; a frontend-only
manual restart is still needed to activate this final CSS in the regular server.
This completes the requested two-finding fix, not the deferred lower-page scope.

## Purpose and direction

Fieldnote is a role-based product catalog workspace. Administrators manage
products, prices, stock, tags and specifications; readers inspect products and
the category dashboard. It is not an ordering, payment or AI service.

The concept, **The catalog, opened**, uses a full-width headline, a horizontal
sign-in shelf on desktop, and actual product-table imagery. The form stacks
before the preview on smaller screens. Forest green and Manrope inherit the
existing brand; the F mark uses the existing monospace face. There are no new
font providers, packages, testimonials, customer counts or performance claims.

## Copy changes

| Before | After |
| --- | --- |
| A CLEARER VIEW OF WHAT YOU HAVE | Product catalog workspace |
| Make room for good work. | Your product catalog, clearly in view. |
| A calm, considered home for your product catalogue and the details that keep it moving. | Manage products, prices, stock and specifications with role-based access. |
| PRODUCT OPERATIONS, WITH A LITTLE MORE CLARITY. | Removed as redundant, non-specific copy. |
| WELCOME BACK | Removed; the existing sign-in heading identifies the action. |
| A considered home for your product catalogue. (HTML description) | Manage products, prices, stock and specifications in Fieldnote, your role-based product catalog workspace. |
| Fieldnote · Product workspace (browser title) | Fieldnote \| Product catalog workspace |

The heading **Sign in to Fieldnote**, helper **Use your workspace account to
continue.**, button **Sign in**, error messages, and caption **Protected by
secure, cookie-based sign-in.** are unchanged.

## Preserved contract

- `/login` remains the entry route; `/` and workspace routes remain protected.
- The page owns the same submit handler, username trimming, destination restore,
  error handling and submitting state. No API client, auth context or token
  storage changes are part of this redesign.
- Username/password labels, types, autocomplete, required attributes, username
  autofocus, adornments and submit disabled/spinner behavior are preserved.
- The existing `.login-story` hook retains background `#24453d`, including the
  exact computed RGB expected by the security-header regression test.
- Nonce metadata, Emotion nonce handling, CSP and the standalone server are
  unchanged. No inline helper scripts or new external asset hosts are added.
- New layout rules are scoped to `.login-page`; old login-only CSS is replaced.
  Authenticated workspace styling is not redesigned. Browser title, description,
  theme color and favicon are shared document metadata across the SPA.

## Implementation files

- [Login page](frontend/src/pages/LoginPage.tsx): hero and sign-in composition.
- [Product preview](frontend/src/components/LoginProductStory.tsx): static image
  with an explanatory caption and responsive source selection.
- [Design tokens](frontend/src/login-landing.tokens.css) and
  [scoped styles](frontend/src/login-landing.css): inherited brand roles,
  spacing, responsive layout, focus/hover/disabled and reduced-motion treatment.
- [Shared stylesheet](frontend/src/styles.css): imports and old login-only CSS
  removal; other page rules are preserved.
- [HTML shell](frontend/index.html) and [favicon](frontend/src/assets/fieldnote.svg):
  product-specific metadata and a Vite-managed Fieldnote mark. The old public
  favicon location is retired; Vite emits the icon under `/assets/`.

## Preview provenance and privacy

The [desktop preview](frontend/src/assets/login-catalog-desktop.png) and
[mobile preview](frontend/src/assets/login-catalog-mobile.png) are unchanged
captures of the existing Fieldnote product screen, using five synthetic products
and an intercepted synthetic reader session. They contain no real account,
password, token, cookie, database records or production statistics. The caption
explicitly identifies illustrative data; this is not an interactive catalog.
CSS clips the captures to emphasize table rows without drawing substitute UI.

The approved baseline capture produced six images across login, products and
dashboard at desktop/mobile widths: 12 intercepted API requests, zero API
requests forwarded, six external font requests blocked, zero browser page
errors, and no horizontal overflow in those baseline captures. Forms and browser
storage contained no credentials. External font blocking means captures show
fallback fonts. These are **before** results, not verification of this redesign.
The two shipped images total approximately 392 KiB before HTTP compression.

Generated Hallmark records and captures under `.hallmark/` are gitignored;
reviewed source images are intentional application assets. No credentialed
captures, traces or stored browser auth state are part of this work.

## Verification and activation gates

Implementation review: `git diff --check` passed and editor diagnostics reported
no errors in the changed TSX/CSS files. Read-only comparisons against Git HEAD
confirmed byte-identical sign-in state/handler, form subtree, brand subtree and
nonce metadata. Shared styles are unchanged except the documented login-only
removal and imports; auth, routing, server, dependencies, tests and backend files
are unchanged. Both image copies have the same SHA-256 as the reviewed captures.
These source checks are not a substitute for build or runtime verification.

The implementation checkpoint ran no builds, lint, tests or browser checks and
restarted no services. The subsequent approved static verification gate ran on
2026-12-08; results are below. The standalone frontend server must eventually be
restarted with approval to serve a verified build, before a separately approved
rendered hero review on `http://localhost:5173/login`.

### Initial static verification gate — 2026-12-08 (historical)

Overall status: **FAILED**, pending separately approved corrections; not a
runtime or design-review pass.

| Check | Result | Evidence |
| --- | --- | --- |
| `npm run lint` | PASSED | Exit 0, no lint findings. |
| `npm run test` | PASSED | 15 test files, 342 tests passed; no failed or skipped tests reported. |
| `./node_modules/.bin/tsc --noEmit` | PASSED | Application TypeScript check, exit 0. |
| `npm run typecheck:e2e` | PASSED | E2E TypeScript check, exit 0; no browser tests executed. |
| `npm run build` | PASSED | TypeScript and Vite production build completed. |
| Hallmark static hero sweep | FAILED | Exit 1: 0 Floor failures, 1 unresolved Reflex finding (26b), 0 warnings across four login source files. Render tier off. |
| Standalone build asset compatibility | FAILED | Build loads and retains exactly one nonce placeholder, but `/favicon.svg` is absent from the server's indexed assets. |

Hallmark gate 26b looks for a native `:disabled` selector and does not recognize
the existing scoped `.MuiButton-root.Mui-disabled` rules, which already define
disabled background, foreground and cursor. This is a static checker limitation,
not evidence that disabled styling is absent in MUI. Proposed correction:
explicitly cover native disabled buttons alongside the existing MUI selector,
including the hover rule, without changing the form's disabled logic. No waiver,
suppression or test weakening has been applied. Rendered behavior is untested.

The favicon finding is a real integration issue: Vite copies the public icon to
the build root, whereas the security-hardened standalone server indexes only
`/assets/*`. Proposed correction: move the Fieldnote SVG into the Vite-managed
source assets and reference it from the HTML shell, so Vite emits a hashed asset
under `/assets/`. Do not broaden the server's filesystem or routing policy.
At this initial checkpoint the correction had not been applied. The subsequent
approved correction and rerun below resolve both findings.

Build output: JavaScript 1,005,993 bytes (Vite-reported gzip 304.69 kB), CSS
14.48 kB (gzip 3.72 kB); two preview PNGs total 401,675 bytes. No `.map` files
were emitted. Vite warned about the JavaScript chunk exceeding 500 kB; route
code-splitting is a future improvement, not implemented in this verification.

Side effects: regenerated ignored production build output and local test/tool
caches only, plus this approved evidence record and the QA report. No package
installation, browser launch, API requests, database changes, source fixes,
service restart or Git mutation. The standalone server snapshots its HTML and
assets at startup, so any existing process still serves its previously loaded
build. Only static file/asset inspection was performed, not a localhost probe.

### Approved corrections and static rerun — 2026-12-08

Status: **PASSED**, for the static gate only. The initial failure above is kept
as history, not erased or reclassified as an initial pass.

Changes: the two disabled rules now cover native `:disabled` and MUI's existing
`.Mui-disabled` selectors with the same declarations and specificity. The
submit condition, handlers and auth flow are unchanged. The Fieldnote SVG was
moved unchanged from `frontend/public/favicon.svg` to
`frontend/src/assets/fieldnote.svg`; the HTML reference now uses the source
asset so Vite emits a hashed `/assets/` URL. The old location was removed as
part of this recoverable move, not deleted without a replacement. No server
allowlist or CSP changes, suppressions, waivers or test edits were made.

| Rerun | Result | Evidence |
| --- | --- | --- |
| Lint | PASSED | `npm run lint`, exit 0. |
| Unit tests | PASSED | `npm run test`: 15 files, 342 tests passed. |
| Application TypeScript | PASSED | `./node_modules/.bin/tsc --noEmit`, exit 0. |
| E2E TypeScript | PASSED | `npm run typecheck:e2e`, exit 0; no E2E execution. |
| Production build | PASSED | `npm run build`, exit 0; no source maps. |
| Hallmark static hero sweep | PASSED | Four files; 0 FAIL, 0 REFLEX, 0 WARN, no waivers; exit 0, render off. |
| Build/asset compatibility | PASSED | Favicon `/assets/fieldnote-Cl7Fdk9Y.svg` is indexed, its bytes match the source, and in-process handler GET/HEAD return 200 with `image/svg+xml`. GET is 212 bytes; HEAD has no body. One nonce placeholder remains; zero upstream calls. |

The favicon check invoked the existing handler in-process with a fake request
and response, not a listening server; it sent no network traffic. Current
JavaScript is 1,005,993 bytes (gzip 304.69 kB) and CSS 14,590 bytes (gzip
3.73 kB). The non-failing >500 kB JavaScript chunk warning remains visible.
Editor diagnostics and `git diff --check` also passed. No packages, browser or
service operations were needed. Build output and local caches were regenerated;
documentation and ignored Hallmark evidence were updated. The existing running
frontend, if any, retains its startup snapshot until manually restarted.

The user subsequently approved the frontend-only manual restart and mocked
browser gate. Results and their narrower coverage are recorded below.

### Restarted frontend and mocked browser gate — 2026-12-08

Overall status: **BLOCKED** for full Hallmark rendered sign-off; the Playwright
fallback run itself **PASSED**, with 55/55 assertions and no page errors.

A read-only localhost readiness check confirmed HTTP 200, the new document
title, hashed Fieldnote icon and a CSP header. Browser comparison confirmed that
served asset references match the current production build. The user performed
the restart; the agent did not start or stop a service.

The temporary Puppeteer installation used for earlier captures no longer
exists. Chrome is installed but visible only outside this session's sandbox.
Hallmark's actual `sloplint --render --url http://localhost:5173/login` invocation
reported its render tier **not run: no puppeteer-core found**; its four-file
static tier still returned zero FAIL/REFLEX/WARN. That exit 0 is not a render
pass. Existing project Playwright plus the installed Chrome provided fallback
browser evidence; no package or browser was installed/downloaded.

The ignored `.hallmark/verify-login-hero.mjs` harness used an isolated browser
context, service-worker blocking, API interception and an exact localhost-only
static-route allowlist. It did not read credential variables, request bodies,
cookie values or local secret files. The Chrome child received only an
allowlisted noncredential environment. Test form input was synthetic and all
screenshots were taken before any input was entered. Browser/context cleanup
completed. This harness is local QA evidence, not committed test codification.

Verified widths: 320, 375, 390, 768, 1280, 1440 and 1920px. All fit horizontally,
loaded their preview images and kept the form before the preview. Headline,
description and action fit inside the desktop viewport at 1280x800, 1440x900
and 1920x1080; the large-screen story width capped at 1440px. Seven empty-form
captures are under ignored `.hallmark/hero-browser/` and were not published as
tracked application assets. The 1280, 390 and 1920 captures were reviewed.

Other checks passed: username autofocus; username/password/submit Tab order;
visible button keyboard focus; empty-input disabled state; enabled populated
state; spinner/disabled submitting state; invalid-login and network-error
alerts; mocked successful navigation to the dashboard; no browser credential
storage/cookies; Emotion style nonces matching document metadata; strict
security headers; and rejection of an intentionally inserted unnonced script.
Before that intentional CSP probe there were zero unexpected CSP violations.
Auth/API states were fully mocked, not live backend authentication evidence.

Axe reported zero violations and 33 passed rules, but **nine nodes under
color-contrast remained incomplete**. Those require manual contrast review;
this is not full WCAG or contrast certification. The external font stylesheet
was blocked, so this run and its captures use fallback fonts, not Manrope.

Traffic: seven API calls intercepted, zero API calls forwarded, six allowed
static requests, one external font request blocked, zero unexpected requests
and zero page errors. No application data was read or written, no real login
occurred, and no rate limiter was exercised. The backend and MongoDB were not
restarted or queried. No traces, videos, cookie jars or auth state were saved.

Visual findings, not fixed in this verification:

1. The input's keyboard outline crosses the floating Username label. Proposed
   fix: apply the field focus treatment through MUI's notched fieldset instead
   of outlining the inner input; keep button focus, labels, handlers and Tab
   order unchanged.
2. The mobile preview starts inside the captured price-filter row and clips
   controls. Proposed fix: adjust only the mobile crop offset to start at the
   table header/rows, retaining the image and illustrative-data caption.

Next approval needed: the two narrow CSS corrections with documentation and
static reruns; restore isolated Puppeteer tooling (npm registry access, no
browser download or project dependency changes) for the required Hallmark
render gate. Manual contrast review remains part of that gate. Any subsequent
build activation still requires the user-controlled frontend restart. Lower
sections and I5 remain deferred; no production fix was applied during this run.

### Approved visual polish and tooling restoration — 2026-12-08

Status: **PASSED** for implementation, isolated tool restoration and static
rechecks only. The earlier browser results describe the preceding build, not
these newly built CSS changes.

Approved changes:

- [Login styles](frontend/src/login-landing.css): remove the outline around the
  inner input and use MUI's existing notched fieldset for focus. Fields reserve
  a constant 2px border in both default and focused states, rather than varying
  border width on focus; this makes the default edge 1px thicker than before.
  Focus changes the fieldset color instantly, without transition or a new
  rectangular line through the floating label. The button keeps its 3px outline.
- [Login tokens](frontend/src/login-landing.tokens.css): add the fixed field
  border token and move only the mobile image crop from -288px to -384px to
  target the table header/rows. Source images, caption and desktop crop stay
  unchanged. This crop and focus treatment are not yet visually reverified.
- Restore `puppeteer-core` **26.0.0**, with its 25 installed packages, inside
  ignored `.hallmark/tools/`. Lifecycle scripts, audit and browser download were
  not run. Registry access was approved and installation used an isolated npm
  cache/configuration. The application manifest and lockfile are unchanged.
  The locally installed Chrome remains the browser candidate; no new browser
  was acquired or launched in this gate. No global package installation.

Verification: `npm run lint`, application `tsc --noEmit`,
`npm run typecheck:e2e`, `npm run test` and `npm run build` all passed. Vitest
passed 342 tests across 15 files. Hallmark's four-file static hero sweep returned
exit 0 with zero FAIL/REFLEX/WARN and no waivers; render was off. Editor
diagnostics and `git diff --check` passed. Hash comparisons confirmed no changes
to LoginPage, AuthContext, API client, application manifest or application
lockfile during this gate. No tests were edited or relaxed.

The existing standalone build loader accepts the regenerated build; exactly
one nonce placeholder remains, the hashed favicon is indexed and no source
maps were emitted. CSS is 14,879 bytes (gzip 3.76 kB); JavaScript is 1,005,993
bytes (gzip 304.69 kB). Vite's non-failing large-chunk warning remains.
The current CSS asset is `/assets/index-D8I-WP5_.css`.

Reproducibility: the local tools manifest pins the restored version, and its
lockfile/cache are ignored along with `.hallmark/`. For the later guarded
Hallmark renderer, point `HALLMARK_PUPPETEER` at the absolute `.hallmark/tools`
directory and `CHROME_PATH` at the existing `/opt/google/chrome/chrome`.
These settings identify tools only; they are not permission to launch an
unguarded browser or allow the renderer's requests to reach the real API.

Side effects: two scoped CSS files changed, ignored tool/cache/build output
created or regenerated, and approved evidence documentation updated. No API
traffic, data changes, service restarts, browser run, security-policy changes
or Git mutations occurred. The running standalone server retains its old
startup snapshot until the user restarts it.

Next approval: frontend-only manual restart and guarded Hallmark rendered hero
verification, including visual confirmation of the two fixes and manual
review of the nine incomplete contrast nodes. All API responses must remain
intercepted and external requests blocked. No backend/Mongo restart needed.
Do not begin the lower-page sections or I5 before that hero checkpoint.

### Guarded Hallmark render and contrast review — 2026-12-08

Overall status: **FAILED** for full hero sign-off; 57/57 mocked browser
assertions passed. The user manually restarted the frontend, and both harnesses
confirmed served asset references match the current build. No source fixes,
service operations, package installs or network exceptions were applied here.

The actual unchanged Hallmark renderer ran through an ignored Puppeteer preload
guard using the installed Chrome. It produced four first-screen captures at
375x812, 1280x800, 1440x900 and 1920x1080. Its result was **0 FAIL, 1 REFLEX,
1 WARN, exit 1, render ran**, with no suppression or waiver:

- Gate79 reports 796px of unused space after y104 at 1440px. Source inspection
  of `observeSpace` shows that its hero-discovery heuristic accepts the first
  `HEADER` when no ancestor of h1 has a recognized hero class. Here that is
  `.login-masthead`, not `.login-story`, so y104 is the brand header's bottom.
  Screenshots show the heading, sign-in shelf, catalog and caption below it,
  with content extending past y800. This is a **false-positive assessment of
  hero bounds**, not evidence of a genuine 796px empty band. The raw finding
  remains open; no result was silently rewritten or waived. Proposed correction:
  add the nonvisual `hero` discovery class to the existing `.login-story`
  container, then rebuild, activate and remeasure the real hero. No layout
  change is proposed to satisfy the incorrect empty-band measurement.
- The render warning is real: the Google Fonts stylesheet was deliberately
  blocked by the localhost-only QA guard. These are fallback-font captures.
  They cannot establish final Manrope/DM Mono typography, wrapping or fold.

Hallmark guard counts: one mocked auth/me request, zero forwarded API requests,
eight allowed static requests, one blocked external request, zero unexpected
requests, four screenshots with empty inputs, zero page errors, browser closed.
Only the unchanged login route was rendered; no real account was authenticated.

The separate Playwright regression was strengthened without removing any
previous checks: it now verifies notched-fieldset input focus and reviews axe's
incomplete contrast nodes. All 57 assertions passed across seven widths from
320 through 1920px. Its counts were seven intercepted API requests, six static
requests, one external font request blocked, zero forwarded/unexpected API
requests and zero page errors. It saved seven empty-form captures separately
under ignored `.hallmark/hero-browser-polished/`, and closed its browser/context.

The focused fieldset has a 2px notched edge with no inner-input outline or label
crossing; button focus remains visible. The mobile capture now starts at table
headings and rows, excluding the formerly clipped filter controls. The 1440px
Hallmark capture and 390px full-page capture were inspected directly.

#### Review of the nine axe contrast incompletes

Axe itself still reports nine incomplete nodes and zero violations. A separate
computed-color review resolved those nodes for the tested capture: colors were
read from rendered styles, transparent backgrounds composited through opaque
ancestors, alpha foregrounds composited, and WCAG relative luminance ratios
calculated. All reviewed ancestors had opacity 1 and no background image.
The ordinary-text threshold is 4.5:1; the 24px bold heading threshold is 3:1.

| Node | Ratio | Threshold | Review |
| --- | --- | --- | --- |
| Hero description | 6.936:1 | 4.5:1 | PASSED |
| Sign-in heading | 13.164:1 | 3:1 | PASSED |
| Workspace helper | 6.158:1 | 4.5:1 | PASSED |
| Username label | 6.158:1 | 4.5:1 | PASSED |
| Username input foreground | 14.996:1 | 4.5:1 | PASSED |
| Password label | 6.158:1 | 4.5:1 | PASSED |
| Password input foreground | 14.996:1 | 4.5:1 | PASSED |
| Cookie-sign-in caption | 6.158:1 | 4.5:1 | PASSED |
| Illustrative-preview caption | 6.936:1 | 4.5:1 | PASSED |

Input foreground checks concern configured text color against the empty field
surface; no real credential glyphs were captured. This resolves these nine
specific contrast questions, not a full WCAG certification or a font review.

A fresh-context read-only Hallmark hero review returned **fix**. It agrees the
capped desktop composition holds and the empty-band measurement contradicts
the captures. It also notes that at 375x812 the product rows sit below the fold,
and that the 1280px preview clips the Status column/second row. These are open
composition notes to reassess after loading the real brand fonts; the primary
desktop headline/action fold checks still pass. No further layout change or
lower-page section was authorized or implemented by this verification gate.

Next proposed approval: add the nonvisual hero-discovery class, document it and
rerun static checks/build; permit a **single-run font-only network exception**
for the existing HTTPS Google Fonts stylesheet and its Manrope/DM Mono files
from `fonts.googleapis.com` and `fonts.gstatic.com`. All APIs would remain
mocked and other external requests blocked; application CSP/CORS/server rules
would not change. This exception has not been used. After user-controlled
frontend activation, recapture/review real typography and reassess crop/fold
notes before proposing any further visual changes. Lower sections/I5 remain
deferred, and no full hero sign-off is claimed.

### Approved hero-discovery marker and static rebuild — 2026-12-08

Status: **PASSED**, implementation/static gate only. The only production
change in this gate is `className="login-story hero"` on the existing container
in [LoginPage](frontend/src/pages/LoginPage.tsx). The added class gives
Hallmark's unchanged renderer an explicit hero boundary without renaming the
existing hook, moving content, changing CSS/layout, altering authentication or
changing security policy. There are no existing `.hero` style rules in the
frontend source/public files. A hash comparison after removing only the added
class reproduces the previous LoginPage hash exactly.

Reruns passed: lint, application TypeScript, E2E TypeScript, production build,
342 unit tests across 15 files, editor diagnostics and `git diff --check`.
Hallmark's four-file static sweep returned zero FAIL/REFLEX/WARN, no waivers,
exit 0 and render off. The build loader accepts the output, the nonce marker
is retained exactly once, the favicon is indexed and no source maps are emitted.
CSS remains 14,879 bytes; JavaScript is 1,005,998 bytes, now emitted as
`/assets/index-BI5mhvmP.js`. The non-failing large JavaScript chunk warning
remains. No existing test or assertion was weakened or removed.

The user also approved a **single guarded real-font capture/review run** with
this narrowly scoped exception to the usual localhost-only QA traffic rule:

- Permit HTTPS GET of the exact existing Google Fonts CSS import for Manrope
  and DM Mono from `fonts.googleapis.com`.
- Permit only the corresponding font files from `fonts.gstatic.com` under
  the Manrope/DM Mono font paths; deny unrelated external requests/redirects.
- Keep all `/api/*` requests intercepted, no real login or database access,
  empty-form captures, isolated browser context and no recorded credentials.
- Do not modify application CSP/CORS/server rules, install packages, download
  a browser, or treat the exception as standing permission for future QA.

**The exception has not been used in this implementation/static gate.** No
browser was launched, no network traffic sent and no service restarted. Only
the one-line source change, approved evidence documents, ignored static
evidence and regenerated build/cache output changed. There were no Git
mutations. The running standalone server retains its earlier startup snapshot.

Next handoff: the user manually restarts only the frontend using the existing
standalone Node command, then confirms readiness. The approved guarded
real-font capture/review can then run against the activated marker build.
Gate79 must actually be remeasured rather than assumed resolved, and crop/fold
notes reassessed with real typography. No backend/Mongo restart is necessary.
Lower-page sections and I5 remain deferred until the hero checkpoint is settled.

### Real-font verification and checkpoint close-out — 2026-12-08

Status: **FAILED** for a completely clean Hallmark hero verdict; verification
completed with known residual layout findings. This is not a functional test
failure or permission to suppress findings. The earlier 342-test static gate,
57 browser assertions and nine computed-color reviews remain their recorded
passing evidence; those suites were not rerun by this final capture.

After the user's manual frontend restart, the unchanged Hallmark renderer ran
once under a dedicated ignored network/screenshot guard. It verified the
activated build identity and produced four empty-form screenshots at 375x812,
1280x800, 1440x900 and 1920x1080. Chrome DevTools identified actual custom-font
glyphs from **Manrope ExtraLight** (the variable Manrope font's internal family
name) in the headline and **DM Mono Medium** in the brand mark. These are no
longer fallback-font captures. The 1440px and 375px screenshots were inspected.

The one-run network exception was **consumed** and is not standing approval.
It admitted only the exact existing Google Fonts stylesheet and HTTPS woff2
requests under `/s/manrope/` or `/s/dmmono/`. Unrelated origins/paths remained
blocked, and cookie/auth/referrer headers were removed from permitted font
requests. The guard observed six font requests, five successful responses and
zero reported font failures before browser close; it does not claim every
requested font finished. Platform-font glyph inspection confirms the actual
headline and mark fonts rendered. No extra font family or dependency was added.

Hallmark's raw result was **0 FAIL, 2 REFLEX, 0 WARN, 1 NOTE; render ran;
exit 1**, without waivers or suppressions:

- **44a:** at 1440px, measured content has 40px above and 0px below. Remaining
  vertical-balance polish; propose reviewing the hero's end spacing rather
  than adding copy or changing sign-in behavior.
- **44c:** the hero ends at y916 in a 900px-high viewport, exceeding the fold
  by 16px. A later approved spacing/preview-height adjustment can bring it
  within the fold while retaining the primary action. It was not applied.
- **58 NOTE:** five text blocks precede the actions. This is informational,
  not a Floor failure; labels/helpers/branding must not be removed merely to
  improve a heuristic count.

The previous gate79 empty-band finding and font-fallback warning are absent.
The field label remains clear, the mobile preview starts at the table header,
and the desktop sign-in action remains visible. The earlier review's mobile
preview-below-fold and 1280px static-image crop notes are retained as optional
composition follow-ups; this run does not classify them as resolved.

Safety/side effects: one mocked auth/me call, zero forwarded API calls, ten
allowed local static requests, zero unexpected requests, four empty-input
captures, zero page errors, and browser/context cleanup completed. No real
credentials, account login, backend/Mongo query, data mutation, package install,
production change, service operation or Git mutation. Only ignored verification
artifacts and approved evidence documents were written; `git diff --check`
passed. No additional restart is requested for this close-out.

The user asked to wrap this task quickly and return to test codification.
Further design changes/lower sections are therefore deferred, not silently
accepted or marked PASSED. The next proposed gate is I5's **read-only** frontend
test/coverage setup assessment; installs, coverage execution, MSW/component test
implementation and coverage thresholds still require their own approvals.

### Final two-finding layout correction — 2026-12-08

Status: **PASSED**, for both requested findings and the compiled candidate CSS.

Only [login-landing.css](frontend/src/login-landing.css) changed in production:

- Hero vertical padding is now 16px, preserving responsive horizontal padding
  and the existing 16px mobile padding. This moves the desktop composition up
  enough to fit the hero inside the fold, without shrinking controls or text.
- The preview image now occupies a 240px-high box and uses `object-fit: cover`
  and the existing offsets as `object-position`. Source images, displayed scale
  and crop offsets are unchanged. Previously the translated image's DOM box
  extended below the clipped preview, causing hero-content measurement to
  include invisible image area. The new box matches the visible crop, allowing
  accurate top/bottom spacing measurement without suppressing a finding.

Reruns passed: lint, application TypeScript as part of the production build,
E2E TypeScript, all 342 unit tests across 15 files, build, editor diagnostics,
four-file Hallmark static sweep and `git diff --check`. Hash checks confirmed
the login markup/handlers, auth context, API client and application manifest/
lockfile are unchanged by this correction. No test or assertion was weakened.

To avoid another restart/verification loop, the guarded browser kept the
running baseline HTML/JavaScript and supplied the **exact new compiled CSS**
for its stylesheet request using a test-only network response override. No CSS
property was edited in the DOM, no server file/policy was changed, and the
Hallmark renderer itself was unchanged. This is candidate-style verification,
not a claim that the regular server already serves the new build.

One additional narrowly scoped font-only confirmation was explicitly approved
through the command permission flow and consumed once. It retained the exact
existing Google Fonts CSS/Manrope/DM Mono allowlist, stripped credential/referrer
headers and mocked every API request. Real custom-font glyphs were confirmed
again through Chrome DevTools, not inferred from the CSS font-family string.

Actual Hallmark render result: **0 FAIL, 0 REFLEX, 0 WARN, 1 NOTE, exit 0,
render ran, no waivers**. Gates 44a/44c are absent; the previous gate79 and
font-fallback findings are also absent. The remaining note58 counts the form's
surrounding text blocks; it is informational, not a failed gate. Four first-
screen captures were generated; desktop 1440px and phone 375px were reviewed.
Both the balanced desktop hero and unchanged mobile form/crop were confirmed.

Traffic/cleanup: six allowed font requests with five successful responses
observed and zero reported font failures; one mocked API request, zero API
forwarding, seven local static requests, three candidate-CSS responses, zero
unexpected requests/page errors, four empty-form captures and browser closed.
No real credentials, database reads/writes, app authentication, package installs,
service operations or Git mutations. The permission is not reusable network
approval. Ignored verification evidence and approved documents were updated.

The final production build uses `/assets/index-RlaabpnJ.css` and
`/assets/index-omMrfKj2.js`. Restart the standalone frontend manually with the
[existing command](README.md#standalone-frontend-html-server-nonce-csp-candidate)
to activate it; no rebuild or backend/Mongo restart is needed. I5's read-only
assessment does not require that activation and can proceed on approval.
No lower-page sections were added or marked complete by this narrow fix.

Verify desktop/mobile layout (including 320px and 1920px), headline/form above
the desktop fold, capture crop, real contrast, keyboard focus and reduced
motion, plus preserved auth/error/loading behavior and nonce CSP. Do not mark
Hallmark contrast/fold/review gates passed until rendered evidence exists.
No existing test is modified or relaxed to accommodate the design.

For activation, follow the [standalone server instructions](README.md#standalone-frontend-html-server-nonce-csp-candidate):
build first, stop the current frontend manually, and start the existing Node
server. It has no HMR. Plain static hosting or Vite preview does not substitute
the required production nonce. No backend or MongoDB restart is necessary.
