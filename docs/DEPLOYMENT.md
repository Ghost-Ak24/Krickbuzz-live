# Proposed runbook

These steps are for the future implementation. There is no runnable stack in the planning phase.

## Local setup

1. Use Git, Docker with Compose v2 and a free port 8080. For native development use Java 21, the planned Maven wrapper and a Node LTS version pinned with the frontend lockfile.
2. In PowerShell at repo root run `if (!(Test-Path .env)) { Copy-Item .env.example .env }`. Compare key names with [.env.example](../.env.example) and fill missing settings privately. Verify `git check-ignore .env`. Never paste expanded configuration or secrets in logs, screenshots or commits.
3. Use separate random MySQL root, application and Redis passwords. Map MYSQL_USERNAME to the MySQL container user setting. Keep root credentials out of app containers. Use mysql and redis service DNS inside Compose. Both nodes need the same JWT_SECRET, base64 of at least 32 random bytes. Optional bootstrap email and password must be configured together. Remove bootstrap inputs after creation. Reject missing required secrets at startup.
4. Set AI_MODE=MOCK for local development, automated tests and load runs. Leave AI_EXTERNAL_ENABLED=false, daily caps zero and provider credentials empty. No external AI calls in routine development without explicit developer approval. See the activation checklist below.
5. Set PUBLIC_ORIGIN exactly to the browser origin. Generate a persistent VAPID pair and contact subject for push. Only expose the public key. Keep credentials out of Vite variables. Missing push configuration should show an unavailable state. Use localhost for development and HTTPS for remote device tests.
6. Once backend sources exist run `docker compose up --build -d api-a api-b gateway`, then `docker compose ps`. Both APIs depend on mysql and redis with named volumes for persistence. Wait for DB health and serialized Flyway completion. Both JVMs share one image. The gateway balances /api and /ws with upgrade headers, socket buffering disabled and idle timeout above heartbeat. Backend startup must not depend on a frontend build.
7. Check `Invoke-RestMethod http://localhost:8080/api/health` and `Invoke-RestMethod http://localhost:8080/api/matches/demo/balls?since=0`. Confirm advancing sequence, both node readiness, FAN signup, prediction, moderated chat, a verified answer and a late commentary line. Run [tests](TESTING.md). Record [gate B](TASKS.md) before starting frontend work. Once F is implemented, run `docker compose up --build -d` including the web service behind the gateway. Stop with `docker compose down`. Preserve volumes for archive and replay.

## Activation checklist

- HYBRID is the runtime default. Activate the reviewed versioned catalog once. Verify all nine outcome pools and recent-use exclusions. Keep template generation out of startup and load runs.
- Before any development call obtain developer approval for client, model, duration, attempt cap and data sent. This includes online template generation. Use private XAI_COMMENTARY_API_KEY, XAI_QA_API_KEY and XAI_MODERATION_API_KEY with corresponding model settings for approved clients only. Never enable MOCK moderation on a public deployment.
- Set independent daily limits, timeouts and retry ceilings, reserve summary attempts and check current shared usage. Configure AI_LIVE_EVENTS for HYBRID. Set AI_EXTERNAL_ENABLED=true only within the approved scope on both nodes. Verify chat and ask availability before public use. Zero budgets disable the corresponding live calls. Monitor cooldowns and source counts.
- For a separately approved FULL_AI evaluation, budget about 43,200 commentary attempts per 24 hours at a two-second interval before retries and summaries. Prefer a timed window. Record achieved coverage and [evaluation risk](DECISIONS.md). Restore the prior configuration immediately afterward and confirm spending stops when disabled.

## Always-on release

Use an always-on VM with restart policies and resource limits. Expose only TLS web traffic, redirect HTTP to HTTPS, isolate DB and Redis, restrict internal readiness and monitoring. Use a secret store, least privilege accounts and encrypted backups. Pin image versions, synchronize clocks and test restore before release. Keep migration rights separate from runtime privileges in production.

Record image digest and Flyway version. Back up MySQL, apply backward-compatible migrations once, roll one API at a time, drain sockets and verify reconnect on peer. Deploy static assets with versioned caches. Smoke test both nodes and confirm the approved mode, remaining budgets and actual output sources. For rollback restore previous compatible images and shell. If schema is incompatible, halt writers and coordinate a reviewed forward fix or backup restore with explicit data-loss assessment. Never erase volumes as a routine fix.

Monitor last ball age, commit latency, dispatcher lag, socket counts, replay duration, stale jobs, AI fallback rate, moderation failures, Redis errors, auth failures and database space. Alert on cadence >3 seconds or live latency ≥1 second. On Redis loss use DB polling and reject chat safely. On DB loss stop writes, show stale status, recover then replay. A single host cannot survive host loss. Confirm recovery objectives and provider budget before judging.
