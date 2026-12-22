# Agent 1

## 2026-12-22 11:05 UTC · Codex · Phase 4 / 1A

- Ready for review. [V1–V5](../../backend/src/main/resources/db/migration) applied to local MySQL 8.4.8. Only Agent 1 adds V6 onward. [Shared contracts](../ARCHITECTURE.md) published under in.krikbuzz.live.shared. See [ownership](../TASKS.md).
- [Full verification](../TESTING.md) passed 11/11 including Redis, concurrent Flyway clients and frame serialization. Temporary test MySQL stopped. Flyway warns its tested range ends at MySQL 8.1. No migration or validation failure observed. No external AI.
- Next Agent 1 task is the Redis adapter and window tests. Agents 2 and 3 can implement 2A and 3A with mocks. No simulator, live transports or domain adapters implemented. Gate B still pending.

## 2026-12-22 13:48 UTC · Codex · Phase 5 / 1B match engine

- Added match package and tests for weighted simulation, shared MySQL due gate, scoring, cycle archival, scorecards and HTTP ball history. Tick writes use the shared event, job and settlement ports.
- From backend ran `.\mvnw.cmd "-Dbuild.dir=target-engine" "-Dinfra=true" "-Dtest=DeliveryEngineTest,MatchFlowTest" test`. Four tests passed, zero skipped. Includes 100 seeded games and a separate rolled-back MySQL fixture covering a wide chase, rollover, replay parity and annotated HTTP output.
- Next integration check covers real port implementations, dual-node cadence and delivery latency. Module checks used event, job and settlement doubles. No external AI.

## 2026-12-22 14:01 UTC · Codex · Phase 5 combined verification

- Integrated Redis Lua admission, post-commit hints and MySQL polling, replay and single-writer sessions, readiness, encrypted subscriptions, push handler, two-node Compose overlay and Node 22 harness. See [reproduction steps](../TESTING.md). Maven verify with infra and migration tests passed **37/37**, zero skipped. This includes forced rollback and a blocked replay with a concurrent live frame.
- Both MOCK stacks passed cross-node signup, login, role rejection, 1 accepted/19 conflicting simultaneous picks, 5 accepted/1 rate-limited simultaneous chat attempts, 422 rejection, Q&A and leaderboard checks. Opposite-node reconnect after 30 s replayed 14 balls on the normal stack and 49 on the accelerated stack. The final build also returned 200 for admin simulate and 503 for an unconfigured push key.
- Windows host, Docker Desktop, two JVMs, Nginx, MySQL 8.4.8 and Redis 7.4. Normal cadence used a 2 s due interval. At 50 clients the gateway showed 25 connections per node. The test spanned cycles 1 and 2. Two MySQL clock samples bracketed within 242 ms of the host. Raw maxima plus that margin stayed below 1 s. This measures Node receipt on localhost, not a remote browser SLA.

| JAR SHA-256 prefix | Clients | Warmup + measured | Ball frames received / expected | p50 / p95 / p99 / max ms | Longest ball gap ms |
|---|---:|---|---:|---|---:|
| 2603D781D944 | 50 | 60 + 600 s | 14,850 / 14,850 | 11 / 21 / 39 / 65 | 2060 |
| 4ABF4EAD0D1A | 50 | 4 + 60 s | 4,900 / 4,900 | 10 / 17 / 42 / 66 | 645 |
| 4ABF4EAD0D1A | 100 | 4 + 35 s | 5,700 / 5,700 | 12 / 26 / 31 / 32 | 628 |
| 4ABF4EAD0D1A | 200 | 4 + 35 s | 11,400 / 11,400 | 15 / 21 / 25 / 33 | 617 |

The first run used the transport integration build before push wiring. The final JAR used a 500 ms due interval for short stress runs. The harness excluded trailing frames after the measurement cutoff on rerun. No observed gaps, duplicates or unexpected closures. Fault injection killed one JVM, restarted it, stopped and restarted Redis. The other socket received 24 contiguous balls and chat failed closed then recovered. Sampled 364 completed commentary jobs, 15 no-credential push completions, two three-highlight summaries and zero AI usage rows. No external AI or push traffic.

Gate B remains open. Repeat the long run on the final release candidate, expand fault checks to deterministic crash timing and slow-client overflow, and complete the full HTTP and event fixture matrix before React. Push encryption and expiry used test doubles. No live provider or browser claims.

## 2026-12-22 UTC · Codex · Phase 6 combined evidence

Candidate SHA-256 `25CF0177E1F695AB648B6CC6CEEAC2D4F39E88F545F4F9CDFFD0D45466EBB437` at backend/target-gate/live-0.0.1-SNAPSHOT.jar. Windows, JDK 21, Docker Desktop, MySQL 8.4.8, Redis 7.4, Nginx and two Spring JVMs. [Reproduction](../TESTING.md).

- Hardened parameter and dependency errors, capped pending socket admissions and coalesced Redis wakeups without one platform thread per hint. Added optional aggregate sampling. Verified identical compiled output across all 118 application classes/resources in the candidate build directory and combined test build.
- Maven verify passed 50/50 with no skips, including Flyway startup, upgrade, validation, rollback, Redis, mock push, readiness and WebSocket overflow. Two separate scratch suites passed [one prediction race](2-identity.md) and [two AI concurrency checks](3-ai.md). The combined total is 53 distinct passing tests. The initial standalone backpressure test missed Spring's poll and timed out. Adding the production 200 ms polling schedule verified overflow at 513 pending frames, close 1013 and healthy-peer continuity through 514.
- E1 covered a 320-attempt tie, the 256-row paging boundary, archived reads, both sides' player and innings totals, ten wickets and cycle transition. H1 covered every HTTP route including push success with a fake provider, malformed inputs and invalid socket origins/cursors. Captured all nine socket frame types with 242 live/replayed deliveries checked against HTTP.
- W2 disconnected every fifth client. All ten resumed on the opposite node after 30 seconds and recovered 73 deliveries each in ≤89 ms. A simultaneous replay from zero recovered 163 in 99 ms. Controlled tests also covered live delivery during blocked replay and duplicate wakeups.
- D1 killed an isolated JVM before commit and again after commit before notification. The first attempt was invisible and the second arrived once on both peers. One of 20 simultaneous admin requests advanced a due tick. Node and Redis restarts preserved 48 consecutive balls and chat failed closed. No external AI or push requests. Both databases contained 135 distinct approved offline Codex patterns across nine outcomes, with zero AI usage rows. No Grok quality or live push delivery claims.

### Accelerated load checks

With Redis stopped for the entire additional 30-second, 50-client window, database-backed fanout delivered 3,700/3,700 frames. Raw p50/p95/p99/max were 13/161/200/211 ms. Redis was restarted after this check.

The accelerated stack used a 350 ms configured interval and 5 s warmup. During 60 s each, 100 clients received 14,400/14,400 frames (p50/p95/p99/max 18/36/45/54 ms, max gap 437 ms) and 200 received 29,400/29,400 (15/26/37/44 ms, max gap 427 ms). Both crossed cycles. Samples confirmed 50/50 and 100/100 splits. Sampled per-JVM maxima across both checks were 98 MiB heap, 30% CPU, 3 active database connections, no waiters and zero queued frames at sample times. These are short stress measurements, not a saturation limit.

### W1 and W3 · Gate B passed

Node 22 clients ran through Nginx at the normal 2,000 ms simulator interval. Verified 25 connections per JVM. After 60 s warmup, 601,481 ms of measurement spanned cycles 23–24. Every client received sequences 5330–5626 in order, matching the HTTP ledger. MySQL confirmed 297 balls and 297 distinct commentary sequences, zero failed jobs and zero AI usage rows. All 14,850 expected ball frames arrived with no gaps, duplicates or unexpected disconnects. Clients agreed on shared commentary. Maximum inter-ball gap was 2,096 ms.

Raw receipt latency before parsing from UTC DATETIME(6) was 6/13/34/67/130 ms (min/p50/p95/p99/max). Host timestamps bracketed MySQL clock reads before, during and after the run. Sample intervals included −40 to +241 ms before, −36 to +170 ms during and −13 to +84 ms after. The 350 ms allowance includes rounding. Maximum plus allowance was 480 ms against the 1,000 ms threshold, and 561 ms in the separate Redis outage check. Sampling cannot exclude an unobserved clock jump. These results apply to the local test environment.

Per-JVM samples during the steady run peaked at 76 MiB heap, 13% CPU and four active database connections with no observed waiters or queued frames. All four verification containers matched the candidate hash above. Both test stacks stopped with volumes retained. Developer MySQL and Redis remained healthy. Recheck affected contracts after changes.
