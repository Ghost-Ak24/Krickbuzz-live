# Krikbuzz Live

An always-running India vs Australia T20 match centre for the AccioJob India AI Open. Fans follow every ball of `demo`, predict overs, chat and ask questions about the scorecard.

**Planning only.** This repository contains a proposed three-day build. No application, Compose stack, test results or deployment exists yet. Review [decisions](docs/DECISIONS.md) before implementation.

## Build order and AI costs

Three backend owners build and test their modules first. [Gate B](docs/TASKS.md) requires integrated Spring Boot services and verified HTTP and socket contracts before any React work. Each owner keeps a short handoff log.

HYBRID is the runtime default. Use MOCK for development, automated tests and load runs. External AI is disabled in the example environment and requires developer approval for routine development. FULL_AI is optional and budgeted. Cached commentary may lose credit under the per-ball AI requirement. See [evaluation risk](docs/DECISIONS.md).

## Review path

1. Compare [scope](docs/REQUIREMENTS.md) with the [architecture](docs/ARCHITECTURE.md) and [database](docs/DATABASE.md).
2. Freeze the [REST](docs/API_CONTRACT.md) and [WebSocket](docs/WEBSOCKET_CONTRACT.md) contracts.
3. Assign [tasks](docs/TASKS.md), follow [progress](docs/PROGRESS.md) and collect [test evidence](docs/TESTING.md).
4. Use the [deployment guide](docs/DEPLOYMENT.md) for planned setup, secrets and release checks.

## Planned local quick start

After implementation, install Git and Docker with Compose v2. From the repository root in PowerShell, run `if (!(Test-Path .env)) { Copy-Item .env.example .env }`. Reconcile missing keys manually if an environment already exists. Fill private values as described in the deployment guide. For backend verification run `docker compose up --build api-a api-b gateway` with AI_MODE=MOCK, check `http://localhost:8080/api/health`, then check `/api/matches/demo/balls?since=0` for advancing sequences. After frontend implementation start the full stack with `docker compose up --build` and open `http://localhost:8080`. Create a FAN account to participate. Stop with `docker compose down` to retain volumes.

[Codex](AGENTS.md) and [Copilot](.github/copilot-instructions.md) share these plans. The developer reviews, tests and pushes manually.
