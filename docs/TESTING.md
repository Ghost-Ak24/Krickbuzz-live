# Verification plan

## Phase 7 frontend

Use the [isolated browser fixture](../frontend/README.md) with the existing Gate B JAR. See [U1–U4 evidence](progress/frontend.md) for the automated results and remaining device checks.

## Phase 6 Gate B reproduction

Run in PowerShell with Node 22, Docker Compose, Maven Wrapper and JDK 21 as described in [deployment](DEPLOYMENT.md). Use a new shell for each isolated project. Only disposable fixture containers are stopped or interrupted. No external providers are needed. Use MOCK throughout. Fake transport unit tests deliberately exercise the live-mode decision paths without networking.

1. From backend run `.\mvnw.cmd "-Dbuild.dir=target-gate" -DskipTests package`. This compiles CommitBarrier in test-classes only. Record the candidate with `Get-FileHash target-gate/*.jar`. The probe is never included in the application JAR.
2. Run the migration procedure below with the Maven command `.\mvnw.cmd "-Dbuild.dir=target-verify" "-Dinfra=true" "-Dtest=!AiRaceTest,!TwoNodePredictionTest" verify`. The two excluded classes require independent scratch databases. Run both separately using [Agent 2's script](progress/2-identity.md) and [Agent 3's instructions](progress/3-ai.md).
3. Use the two-node instructions in [deployment](DEPLOYMENT.md) with project name krikbuzz-gate6, BACKEND_BUILD_DIR=target-gate and GATE_METRICS=true. Run `node tests/ws/load.mjs 50 600 60` from the repository root. Confirm 25 clients per node via the aggregate gate logs. The sampler reports instantaneous CPU, heap, queue depth and active/waiting database connections every five seconds. It is off by default.
4. Bound clock offset during the run. Capture host milliseconds immediately before and after a local database query for UNIX_TIMESTAMP(NOW(6))*1000. Subtract the second host timestamp from the database result for the lower bound and the first for the upper bound. Repeat samples close together and use the tightest valid interval, allowing for millisecond rounding. Recheck during the run. Set CLOCK_BOUND_MS in advance and verify samples support it. A negative latency outside the bound, any missing delivery or a maximum plus uncertainty ≥1 s invalidates the result.
5. From the root use `powershell.exe -NoProfile -File tests/ws/Run-FaultGate.ps1` for the separate scratch project on 9080–9082, 13309 and 16380. It requires Docker Compose with !override support. This starts scheduler-disabled nodes and an isolated writer from the same packaged JAR using a test-only launcher class. It terminates only the child at transaction synchronization barriers, then races 20 admin requests. Accelerated fixtures exercise [HTTP and all nine socket events](../tests/ws/contracts.mjs), [reconnect](../tests/ws/replay.mjs), failover and stress. The test database uses tmpfs. The runner stops the project after the checks.

BackpressureTest deterministically blocks a session writer instead of relying on OS socket buffers to fill. It preserves the 200 ms poll and repeated hints, fills 512 slots and verifies 1013 on overflow while a healthy peer receives through frame 514. PushHttpTest checks HTTP success and ownership with a fake provider. These are backend tests only.

## Phase 5 local integration (earlier baseline)

Run the full Maven suite with the temporary schema steps below and the normal developer MySQL and Redis services up. Use [the two-node overlay](DEPLOYMENT.md) on a separate database for load and fault checks. These commands require Node 22 or newer and the repository root. They create synthetic data. The demo must run in MOCK mode.

```powershell
node tests/ws/cross-node.mjs
node tests/ws/load.mjs 50 600 60
node tests/ws/load.mjs 100 35 4
node tests/ws/load.mjs 200 35 4
```

The load arguments are client count, measurement seconds and warmup seconds. The harness captures receipt before parsing, validates every client against the HTTP ledger, compares commentary for shared sequences and reports raw latency percentiles. Establish a separate host–database clock bound around SELECT UNIX_TIMESTAMP(NOW(6))*1000 before claiming latency. The short stress runs do not replace the 50-client gate. Cross-node checks use both direct ports for signup, bearer auth, a 20-request prediction race, chat limits, abusive text, Q&A, standings and reconnect.

For failure injection use a separate disposable project named krikbuzz-phase5-check. Give it MYSQL_PORT=13309, REDIS_PORT=16380, GATEWAY_PORT=9080, API_A_PORT=9081, API_B_PORT=9082 and SIMULATION_INTERVAL_MS=500. Set those process variables before starting the overlay and keep them for all tests. With that project ready, run `node tests/ws/recovery.mjs` to kill and restart api-a, stop and restart Redis, verify chat fails closed and compare api-b's contiguous stream with persisted rows. Run separately from steady-state measurements. Stop the disposable project after checks. No removal of volumes is necessary.

## Phase 4 migration and contract checks

Run from backend after [local setup](DEPLOYMENT.md) with the normal MySQL and Redis services healthy. The second Compose project uses only disposable tmpfs on 127.0.0.1:13307. Keep the temporary password out of .env. The test refuses a populated test database. Stop the test container between runs to release the temporary filesystem.

```powershell
$spec = 'src/test/resources/compose-migrations.yml'
$env:MIGRATION_TEST_PASSWORD = [guid]::NewGuid().ToString('N')
try {
    docker compose -f $spec up -d --wait
    if ($LASTEXITCODE -ne 0) { throw 'Migration test service unavailable' }
    .\mvnw.cmd "-Dinfra=true" verify
    if ($LASTEXITCODE -ne 0) { throw 'Verification failed' }
} finally {
    docker compose -f $spec stop
    Remove-Item Env:MIGRATION_TEST_PASSWORD
}
```

MigrationTest requires the temporary environment variable. It runs V1–V2 on an empty schema, verifies rosters and over order, inserts a preservation fixture, races two Flyway instances through V5, validates and repeats with zero pending changes. It checks invalid scoring states, duplicate picks and jobs, extras, event references, leases, highlight counts and budget counters. InfrastructureTest with infra=true uses the development database, applies migrations and checks Redis. SharedContractTest covers wire serialization and the chat-window result without Docker.

## Foundation and future feature checks

Phase 3 checks are implemented in backend/src/test. Run `.\mvnw.cmd test` for isolated test-profile checks or `.\mvnw.cmd "-Dinfra=true" verify` with Compose for local infrastructure. See [progress](PROGRESS.md) for results. See the [Gate B results](progress/1-engine.md) for completed backend checks. Use JUnit 5 and Mockito for units with deterministic draws and clocks. Use real disposable MySQL and Redis with Flyway and two Spring processes for integration. Use mock AI providers for every automated and load run. Force MOCK in routine test profiles, omit real keys and deny external egress. Exercise HYBRID and FULL_AI routing only through injected local fakes with outbound access blocked. Keep any developer-approved manual live demonstration separate from verification. Run `./mvnw.cmd verify` in backend after implementation. Agent 1 supplies tests/ws, combined integration harness and backend gate report. Run frontend commands `npm ci`, `npm test` and `npm run build` only after B and frontend implementation.

## Ownership and gate evidence

Agent 1 implements E1, W1–W3, D1, Redis script tests and server-side U2 tests (subscription ownership, provider validation, job deduplication and expired endpoint cleanup using a fake push provider). Agent 2 implements A1 and P1. Agent 3 implements C1 and I1–I4. Each writes H1 cases for owned routes and events. Run the integrated stack without React using HTTP and native socket clients. Capture owner results, contract fixture revisions, environment and measured latencies for [gate B](TASKS.md). Browser U1–U4 follow B.

## Traceability

| ID | Test and pass condition |
|---|---|
| M1 | A1 verify BCrypt hash, case-normalized duplicate race, role injection rejected, valid login, expired/modified JWT, disabled account, anonymous 401, FAN simulate 403, ADMIN due gate. |
| M2 | E1 scripted all outcomes including odd run on sixth, consecutive extras, last wicket, 120 balls, chase via wide and tie. Recompute team and individual figures from history. Verify roster sizes, over limits, 100 seeded cycles, no reset, archived reads and max normal gap ≤3 s. Check probability interval boundaries. |
| M3 | W1–W3 below. HTTP since zero, exact last and cross-cycle suffix equal ordered DB rows. Block AI and repeat. |
| M4 | P1 race 20 inserts against one target and a first wide/no-ball on separate nodes. Exactly one accepted before opener or none after. Check bucket boundaries 0,5,6,10,11 and all nine score combinations, partial closure, voids, rollback, repeated settlement, tie order and live board. |
| M5 | C1 split six parallel attempts across nodes. Five admitted to moderation, sixth 429. Test exact ten-second expiry, distinct users, blocked 422, provider/Redis outage 503, no rejected persistence or event, plain-text rendering and match isolation. |
| M6a,c | I1 capture fake requests by client alias. Verify model and key separation without printing secrets. MOCK makes zero external calls even if enabled. For HYBRID validate 15–20 distinct approved templates per outcome, verified names and extras, no recent repeats across nodes, and live eligibility only for configured events. For FULL_AI verify every delivery reaches the fake with ample allowance. Reject wrong facts, reorder completions, saturate queue and reclaim leases. Assert one result per seq and identical lines across 50 subscribers with no extra requests on replay. |
| M6a–c, G2 | I4 race two nodes for the last slot, enforce independent caps, summary reserve, zero budgets, disabled switch, UTC reset, 429 cooldown across nodes, timeout and retry accounting. Check source labels, unavailable ledger, QA 503 and moderation fail-closed. Compare provider attempt counts for one and 50 fans using identical scripted deliveries. |
| M6b | I2 compare every supported intent to seeded queries, including zero denominators. Try injected SQL, prompt overrides, fabricated player, future score, malicious model output and cycle switch. Refusal or grounded answer only. |
| M7 | U1 browser tests at 320, 390 and 1280 px. Keyboard-only signup to pick, chat and ask. Check focus, live announcements with screen reader, contrast, empty/loading/expired/error states, connection loss and recovery. |
| G1 | D1 start nodes simultaneously, hammer simulate, kill active writer before and after commit, suppress Pub/Sub, restart Redis. Verify unique seq, no phantom events, one due tick and eventual cross-node convergence. |
| G2 | I3 finish both innings including tiny chase. Three distinct supported highlights each, invalid IDs trigger labelled fallback. |
| B1 | U2 allow/deny, unsubscribe, expired endpoint, background wicket notification once per tag, no non-wicket push. |
| B2 | U3 verify manifest, icons, install, offline reload after score update, saved time and cursor, no cached credentials or private responses. |
| B3 | U4 verify editable speech transcript, permission refusal and unsupported-browser text fallback. |
| Contracts | H1 exercise every HTTP route and event against shared fixtures. Assert status, required fields and error shapes, reject invalid origins and malformed cursors. |

## Socket protocol and load

Use MOCK throughout, including 100 and 200 clients. Assert zero external AI requests. Simulate delayed providers locally.

- **W1 steady state** — warm up one minute. Connect 50 native WebSocket clients split evenly across nodes through the proxy with verified routing. Start at current cursor. Hold for at least ten minutes and across a rollover, extending as needed. Record each frame at receipt before parsing. Compare each client's full live sequence against committed DB rows for the measured interval.
- **W2 replay** — disconnect every fifth client for 30 seconds, reconnect to opposite node with last applied seq. Also start at zero, force a tick between registration and replay drain, overlap late commentary, duplicate wakeups and delay one reader. Verify ordered exact suffix through ready then continuous live, bounded memory and isolated slow-client closure.
- **W3 latency** — use synchronized UTC clocks, record measured skew bound and DB timestamp precision. For each live client/seq compute receive time minus occurredAt, including transaction time. Pass only if maximum plus clock uncertainty is below 1000 ms with zero gaps, duplicates or unexpected disconnects at 50. Inconclusive if clocks unreliable. Separate replay duration, fault windows and AI completion time. Include normal polling recovery with dropped wakeups.
- Repeat at 100 and 200 clients, report saturation separately. Record revision, machine, network, duration, client counts, ball counts, expected and actual frames, p50/p95/p99/max, worst cadence, catch-up times, queue depth, CPU, heap, DB pool and errors. Preserve sanitized summaries in owner log. Investigate outliers before claiming success.
