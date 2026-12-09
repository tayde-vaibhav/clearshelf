# Clearshelf frontend design system

## Tokens

- Forest field: `#24453d`; page: `#f5f6f2`; paper: `#ffffff`.
- Ink: `#21342e`; secondary text: `#52665b`; accent: `#eba887`.
- Manrope is the body face; DM Mono is reserved for brand marks and technical values.
- Spacing uses 4, 8, 12, 16, 24, 40, and 64px steps.
- Sheets use 4px radius; controls use 8px radius and 56px height where prominent.

## Components

- `AppShell` owns header, main, and footer landmarks.
- `Footer` reads author and fixed copyright values from `config/brand.ts`.
- `PageHeader`, `FormCard`, and `StatusMessage` provide shared page patterns.

## Rules

- Keep one capped content width and use tokenized colours, type, spacing, and radii.
- Preserve accessible names, labels, roles, focus-visible states, and keyboard order.
- Keep content responsive at 360px, 768px, and 1280px without horizontal scrolling.
- Respect `prefers-reduced-motion`; do not add decorative motion to status changes.
