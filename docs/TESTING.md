# Verification plan

All checks are planned. No measurements yet. Use JUnit 5 and Mockito for units with deterministic draws and clocks. Use real disposable MySQL and Redis with Flyway and two Spring processes for integration. Use mock AI providers for every automated and load run. Force MOCK in routine test profiles, omit real keys and deny external egress. Exercise HYBRID and FULL_AI routing only through injected local fakes with outbound access blocked. Keep any developer-approved manual live demonstration separate from verification. Run `./mvnw.cmd verify` in backend after implementation. Agent 1 supplies tests/ws, combined integration harness and backend gate report. Run frontend commands `npm ci`, `npm test` and `npm run build` only after B and frontend implementation.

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
