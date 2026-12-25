# Progress index

## Groq, prediction windows and innings highlights

2026-12-25 · Switched to Groq with the available openai/gpt-oss-20b model. Existing private keys retained under GROQ_* names. The isolated live test verified HTTP 201 for moderated chat, HTTP 200 for a two-player comparison, an AI commentary line and three AI-selected highlights. The first run checked socket presence too early. The passing run waited for ready. All 31 focused local tests passed. Rebuilt backend/target-match-ai and the frontend. Chrome at 390 px showed three highlights and the opening prediction controls using a fixture. No full load rerun. The original uninterrupted cadence target conflicts with the requested breaks.

Over breaks last seven seconds. Only the imminent over accepts picks and its first attempt locks it. A completed innings gets a 15-second break, extended when necessary for eight seconds of summary reading. New cycles open before the first delivery. See [local startup](DEPLOYMENT.md).

## 2026-12-25 · HYBRID commentary and match questions

[Agent 3 verification](progress/3-ai.md) covers the new boundary and wicket routing, scorecard queries, rate projections and browser shortcuts. Use the [current development JAR](../frontend/README.md) for these features. The earlier Gate B binary predates this change.

## Phase 7 · Frontend integrated

2026-12-22 UTC · React dashboard connected to the approved backend in MOCK mode. Production build, four unit checks and ten Chrome tests passed. [Frontend handoff](progress/frontend.md) lists device checks still open. [Local setup](../frontend/README.md) uses the existing JAR.

## Phase 6 · Backend Gate B passed

2026-12-22 UTC · All 53 backend tests passed across the combined and isolated suites. REST, native sockets, recovery and two-node load checks passed with MOCK AI. All 50 clients received all 297 deliveries across a rollover. Worst measured latency including clock uncertainty was 480 ms. See [candidate and measurements](progress/1-engine.md) and [verification commands](TESTING.md). Both verification stacks are stopped. Developer MySQL and Redis remain healthy.

## Phase 5 parallel backend

All three agents have integrated their backend modules. [Run locally](DEPLOYMENT.md) in MOCK mode. Verification is recorded in the owner logs below. The backend gate remains separate from this implementation checkpoint.

## Phase 4 shared schema and interfaces verified

[Agent 1 checkpoint](progress/1-engine.md) records V1–V5, shared ports, verification and remaining work. Agents 2 and 3 can build against these types with test doubles. Gate B remains pending.

## Phase 3 foundation verified

2026-12-22 10:58 UTC · Codex · Shared scaffolding complete. [Tasks](TASKS.md) defines sole writers. This is a foundation checkpoint only. Gate B remains blocked.

- Created backend/pom.xml, Maven Wrapper scripts and properties, KrikbuzzApplication, HealthController, SecurityConfiguration, ApiError, ApiExceptionHandler, seven package descriptors, local and base YAML, Flyway directory, test profile and FoundationTest, InfrastructureTest and ApiExceptionHandlerTest. Added docker-compose.yml. Updated environment example, ignore rules, agent instructions and runbooks.
- Docker Desktop 29.10.2 engine, Compose v5.8.1. Port 3306 occupied, project uses 127.0.0.1:3307 and Redis 6379. After C: filled, recovered Docker via WSL restart and pinned MySQL 8.4.8 because the first image had an empty entrypoint. Reused the named volume. Both services healthy. No database or volume removal.
- Generated Maven Wrapper with Maven Wrapper Plugin 3.3.4 (only-script). Verified Temurin 21 locally. Ran docker compose config --quiet, pull, up -d --wait and ps. Maven Wrapper verify with -Dinfra=true passed all seven tests, zero skipped. JDBC SELECT 1, Flyway history creation and validation, and Redis PING passed. Packaged JAR with local profile returned HTTP 200 and exact {"status":"ok"} via curl.exe. Verification JVM stopped. Compose services left running. No AI client or external AI calls.
- [Local commands](DEPLOYMENT.md) use the ignored D: tool cache. The original .env and existing Git index were preserved. Next work after review is interface freeze and remaining 1A schemas, ports and harness. No domain migration or feature work started.

## Module checkpoints

| Work | Status | Owner log |
|---|---|---|
| 1A–1B | Simulator, Redis, events, native sockets and server push implemented | [Agent 1](progress/1-engine.md) |
| 2A–2B | Auth, role checks, picks and rankings implemented | [Agent 2](progress/2-identity.md) |
| 3A–3B | Catalog, modes, job workers, Q&A and chat implemented | [Agent 3](progress/3-ai.md) |
| B backend integration and contracts | Passed for the recorded candidate | [Combined evidence](progress/1-engine.md) |
| F frontend | Automated checks passed, manual device validation remains | [Frontend](progress/frontend.md) |
| R release | Blocked on F | docs/progress/1-engine.md |

Create only your own log when your phase starts. Agents 2 and 3 link their module evidence to Agent 1 for B. Record B as passed only with the [required evidence](TASKS.md). No frontend work while B is pending.

Keep each checkpoint to a few lines. Include UTC, tool, task/state, changed paths, checks and outcomes, blocker and next action. Link existing evidence instead of copying it. Exclude secrets and raw user data. Missing evidence means unverified.

On a Codex/Copilot switch read the latest relevant checkpoint and prerequisite results. Inspect only the scoped status and diff. Resume at the recorded next action, preserving edits and reusing verified results unless inputs changed. Never push automatically.
