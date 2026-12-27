# Agent 2

2026-12-26 09:24 UTC · Codex · Added opt-in same-origin HttpOnly JWT cookie, session restore and logout. Preserved bearer responses and JWT lifetime. Five JWT and identity checks passed on isolated MySQL/Redis. Chrome verified signup, reload, process restart, logout, login and 30-second test expiry using tests/session.mjs with MOCK. Temporary services stopped. Local app restarted on the existing configuration and verified through the preview proxy.

## 2026-12-22 13:48 UTC · Codex · Phase 5 · 2A and 2B ready for integration

- Added identity and prediction Java packages and corresponding tests. FAN-only signup, BCrypt 12, HS256 bearer tokens with current DB account checks, optional administrator bootstrap and route authorization. Local profile accepts legacy raw JWT secrets ≥32 bytes. Other runtime profiles require base64 encoding of ≥32 bytes.
- Picks lock the match row, enforce the earliest unstarted over and publish top-ten events through EventWriter. Tick caller must write ended_seq first. Settlement owns settled_at and joins that transaction.
- Java 21, MOCK, Compose MySQL, rollback fixtures. From backend ran `.\mvnw.cmd "-Dbuild.dir=target/identity" "-Dinfra=true" "-Dtest=FoundationTest,IdentityIntegrationTest,JwtServiceTest,PredictionIntegrationTest" test`. All 10 passed, zero skipped. Included role injection, disabled account, expiry, tampering, partial over, duplicate pick, illegal opener state, bucket boundaries, voiding, idempotence and ledger count.
- Next integration step is the coordinator's two-node race and HTTP checks. No changes to Flyway, shared ports or other agents' packages.

## 2026-12-22 19:01 UTC · Codex · Phase 6 · A1, P1, H1

- Only prediction tests changed. With Java 21 and MOCK, reran the Phase 5 command above with `-Dbuild.dir=target/identity-h1`. Passed 12/12 with no skips, including all nine scoring combinations, zero-point ties by ID, top-ten ledger payload, rollback of scores/event/cursor and successful retry.
- From backend, `powershell.exe -NoProfile -File src/test/java/in/krikbuzz/live/prediction/Run-Race.ps1 -JarPath target-gate/live-0.0.1-SNAPSHOT.jar` passed 1/1 on JAR SHA-256 prefix 25CF0177E1F6. Two JVMs, temporary Compose MySQL and Redis, MOCK. Script stopped only test services. Case-normalized signup returned 201/409. Cross-node bearer login, 401/403 and ADMIN early tick, invalid bucket, personal picks and public board passed.
- Exactly one of 20 concurrent picks succeeded before the opener. Twenty requests from a different fan remained pending while an injected first-wide SQL transaction held the match lock, then all returned 409 on commit. The opener was a deterministic fixture. The regular simulator and socket delivery are verified separately by Agent 1. No production edits.
