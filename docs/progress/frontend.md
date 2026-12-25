# Phase 7 · Frontend handoff

2026-12-25 · Added an automatic three-highlight innings panel, break-only prediction controls and immediate merge of accepted chat messages by ID. Production build and a 390 px Chrome fixture check passed.

2026-12-25 · Commentary now shows a template fallback notice for FALLBACK lines until a newer AI line or MOCK reset. Scheduled HYBRID templates and late older lines do not toggle the notice. Five Node tests and the production build passed.

2026-12-22 UTC · Codex · [Local and isolated startup](../../frontend/README.md)

Implemented the React/Vite/Tailwind dashboard in frontend/. Feature folders cover scorecard and innings highlights, commentary, account, predictions and rankings, chat, Ask the Match and notifications. The feed uses a single native socket, checks contiguous sequence numbers, backs off on reconnect and refreshes secondary snapshots after ready. The offline snapshot stores the public scorecard and cursor together. No schema, contract or backend changes.

## Automated verification

Node 22.18, npm 11.6.3, local Chrome and the existing Gate B JAR on an isolated Docker Compose fixture with MOCK, external AI disabled and a 450 ms simulation interval. No backend suites repeated. No external AI calls.

- npm ci and npm run build passed. npm test passed 4/4 for sequence gaps, merge order, late commentary and wicket filtering.
- npm run e2e passed 10/10 in 38.2 seconds. A real cycle rollover refreshed the batting side and player tables. The original mobile review exposed wrapping at 320 px, corrected before the final run.
- U1 covered 320, 390 and 1280 px layouts, automated axe accessibility checks, keyboard signup through prediction, chat and Q&A, live ranking, logout/login, simulated expiry, loading, empty and error states, offline reconnect and cursor recovery.
- U2 covered permission outcomes, registration and removal with local doubles. Chrome DevTools delivered a non-wicket and a repeated wicket to the service worker with the page away. Chrome accepted exactly one showNotification call. The worker suppresses recent duplicate tags in memory and uses the same replacement tag across restarts.
- U3 covered Chrome installability in a temporary regular profile, manifest and icon sizes, service worker activation, offline reload, timestamp and cursor, disabled offline picks and exclusion of API responses from the shell cache.
- U4 covered editable transcripts, denied voice access and text fallback with local speech doubles.

## Remaining device checks

Verify announcements with a screen reader, install and launch from the OS, test microphone recognition on a supported device and confirm a real configured push reaches the OS tray. Headless Chrome did not retain tray entries. No live push provider or speech service was used. The isolated stack was stopped. Developer MySQL and Redis stayed healthy. Release rehearsal remains separate.
