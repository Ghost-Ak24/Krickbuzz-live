# Backend-first delivery plan

Phase 7 follows the approved backend gate. The frontend owner maintains frontend/ and [the browser handoff](progress/frontend.md). See [owner checkpoints](PROGRESS.md) for measured results.

## Exclusive ownership

Java packages below are relative to backend/src/main/java/in/krikbuzz/live. Each owner writes and runs unit and integration tests in corresponding test packages, including their own contract cases. Share fixtures by reference.

| Owner | Paths and responsibilities | Checkpoint |
|---|---|---|
| 1 | backend build, wrapper, entry point, bootstrap, shared, match, realtime, redis and push packages, all backend resources including Flyway and configuration, docker-compose.yml, infra/, .env.example, tests/ws and shared integration harness | docs/progress/1-engine.md |
| 2 | identity and prediction packages, Spring Security configuration, account and prediction tests | docs/progress/2-identity.md |
| 3 | ai and chat packages, provider doubles, job runner, commentary catalog under ai/catalog, moderation and chat tests | docs/progress/3-ai.md |

Agent 1 alone edits all migration files under backend/src/main/resources/db/migration (V1 through V5 and later), regardless of feature. Agent 1 owns the shared Spring test profiles and bootstrap/shared tests. Agent 2 exclusively maintains identity/SecurityConfiguration.java including its CORS filter. Agent 1 alone edits shared configuration, shared ports, Redis scripts and shared build files. Agents 2 and 3 supply schema and dependency requests once at kickoff. Agent 3 supplies reviewed template data for Agent 1 to import. Developer owns shared plans and resolves contract changes. Do not duplicate shared clients, DTOs, test infrastructure or logs.

## Dependencies and acceptance

| Task | Needs | Output and passing checks |
|---|---|---|
| 1A | Frozen contracts | Build, Compose backend profile, MySQL V1–V5, Flyway clean/upgrade checks, Redis adapter and atomic chat-window port, shared test harness and DTOs. Publish CurrentUser, OverSettlement, ScorecardQuery, EventWriter, JobQueue and JobHandler boundaries. |
| 1B | 1A | Simulator, reads, distributed tick, Redis fanout, ordered replay, server push subscriptions and wicket handler. E1, W2, D1 and push adapter tests with doubles. |
| 2A | 1A identity interface and V3 | BCrypt, JWT, bootstrap and route guards. A1 and auth contract tests including simulate authorization. |
| 2B | 2A, 1A over schema and settlement port | Picks and standings. P1 with real row locks, duplicate races and live board assertions. |
| 3A | 1A jobs and budget schema | Job runner, mode routing, template selection, summaries, quotas and mock providers. I1, I3 and I4 including two-node failures. |
| 3B | 3A, 1A stats, identity and Redis ports | Grounded ask, chat, rate enforcement and moderation. C1 and I2, including rejection without persistence. |
| B | 1B, 2B, 3B | Integrate real modules on two JVMs. Agent 1 runs combined verification and records gate evidence. Agents 2 and 3 verify their routes and cross-module behavior, handle failures in owned files and rerun affected checks. |
| F | Passed B | Assign a frontend owner for frontend/ and docs/progress/frontend.md. Implement React, Vite, Tailwind, full dashboard, reconnect, push UI, PWA and voice. Pass U1–U4 and end-to-end cycle checks. |
| R | F | Agent 1 and frontend owner rehearse clean deployment, recovery and demo. Developer reviews measured evidence and handles Git publication. |

## Backend gate B

Record the tested revision or working-tree snapshot and results in Agent 1’s log. Require all backend module suites green, migrations verified, both nodes running together, all REST and native WebSocket contracts verified (H1), real transactional and Redis integration, server-side push checks, W1–W3 at 50 clients and D1 recovery passing. Use mock AI only. Validate the catalog and report its provenance separately from live-provider coverage. Any missing or failed required check keeps B pending. Schedule 100/200 stress runs separately. Reverify affected contracts after backend changes.

## Three-day target

- Day 1 — Agent 1 releases 1A interfaces early. Agents 2 and 3 prepare their own test vectors and adapters against those interfaces, then run 2A and 3A as schemas land. Start 1B.
- Day 2 — Complete 1B, 2B and 3B. Integrate, exercise failures and run B. Resolve defects with the original owners.
- Day 3 — Finish any remaining B checks first. Only after a pass start F, then R. Record schedule risk and incomplete scope explicitly.

Use [progress](PROGRESS.md) for handoffs and [testing](TESTING.md) for evidence.
