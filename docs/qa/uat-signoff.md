# Clearshelf UAT manual sign-off

Check each criterion after validating it manually against the running local
application. Do not sign off items marked BLOCKED in the automated report until
their runtime evidence is available.

- [ ] V1 Visitor login, protected routes, wrong credentials, and 404
- [ ] U1 User sign-in, reload, sign-out, and back navigation
- [ ] U2 User pagination, sorting, debounced search, category/price filters, and empty state
- [ ] U3 User dashboard counts and averages match the API
- [ ] U4 User sees no write actions and direct write routes are blocked
- [ ] U5 Expired user session redirects with a clear message
- [ ] A1 Admin sees create, edit, and delete actions
- [ ] A2 Admin create, validation, persistence, and search
- [ ] A3 Admin edit persistence and conflict recovery
- [ ] A4 Delete confirmation, cancel, confirm, and refresh
- [ ] A5 Dashboard reflects created and deleted products
- [ ] X1 Keyboard-only flows and dialog focus trap/restore/Escape
- [ ] X2 360px layout, footer, and brand on every page
- [ ] X3 Loading and friendly error when the backend is slow/unavailable
- [ ] X4 User cannot perform writes through any UI path

Reviewer: ____________________  Date: ____________________

Overall decision:  [ ] Accept   [ ] Accept with exceptions   [ ] Reject
