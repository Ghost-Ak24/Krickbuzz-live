# Krikbuzz Live • GitHub Copilot

Phase 3 covers shared backend scaffolding and verification only. Leave domain and frontend work for later assignments. The developer reviews, tests and pushes manually. Never push automatically.

## Shared source of truth

Read [README](../README.md), [requirements](../docs/REQUIREMENTS.md) and [decisions](../docs/DECISIONS.md) first. Follow [architecture](../docs/ARCHITECTURE.md), [database](../docs/DATABASE.md), [HTTP](../docs/API_CONTRACT.md) and [WebSocket](../docs/WEBSOCKET_CONTRACT.md). Check [tasks](../docs/TASKS.md) and [progress](../docs/PROGRESS.md) for ownership and handoffs. Use [testing](../docs/TESTING.md) and [deployment](../docs/DEPLOYMENT.md) for verification. Treat proposals as reviewable decisions. Flag deviations before changing shared interfaces.

## Working agreement after approval

- Start with three backend agents. Each writes and runs its own tests. No React work before integrated backend and contract gate B passes.
- Use MOCK for routine development, automation and load tests. Never contact external AI during development without explicit developer approval, including template generation. Runtime defaults to HYBRID.
- Read only the relevant checkpoint, contracts and scoped diffs. Avoid repository-wide scans, rewrites of working modules and duplicated work. Keep checkpoints concise. Work only in assigned paths. Preserve others’ edits. Coordinate shared changes with their owner. Keep source and documentation in this local repo.
- Use Java 21 Spring Boot modular monolith and React/Vite/Tailwind. Flyway owns DDL. MySQL owns truth. Native sockets only. Keep AI and network I/O outside scoring transactions. Preserve atomic settlement, ordered replay and post-commit publication.
- Enforce roles on server, keep signup FAN-only and fail closed on moderation errors. Never print or stage real .env values, keys, bearer tokens or push secrets. Use placeholders in fixtures.
- Run applicable checks, document measured results and gaps, and append to your assigned progress log before switching tools. No performance claim without evidence.
