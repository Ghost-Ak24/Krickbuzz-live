# Windows local runbook

## Local backend setup

Start Docker Desktop and wait for its engine. Docker runs MySQL and Redis in Linux containers. No native installations are needed. Java runs on Windows. Open PowerShell.

```powershell
Set-Location D:\Krikbuzz-Live
$env:Path = "$env:LOCALAPPDATA\Programs\DockerDesktop\resources\bin;$env:Path"
docker version
docker compose version
Get-NetTCPConnection -State Listen | Where-Object LocalPort -in 3306,3307,6379,8080
```

Docker version should show a server. Port 3306 was occupied here. MySQL maps 127.0.0.1:3307 to container port 3306. Redis maps 127.0.0.1:6379 to 6379. For conflicts set a free MYSQL_PORT or REDIS_PORT in the same terminal before starting Compose and Java.

Keep the existing ignored .env. Only on a fresh checkout run `if (!(Test-Path .env)) { Copy-Item .env.example .env }` and set a private MYSQL_PASSWORD. Use unquoted KEY=value lines compatible with Compose and Java properties. Avoid dollar signs, backslashes and inline comments in local values. Never share expanded Compose config. The local Spring profile loads ../.env relative to backend. Process environment variables take precedence.

- MYSQL_DATABASE defaults to krikbuzz. MYSQL_APP_USER defaults to krikbuzz so legacy MYSQL_USERNAME=root cannot make the application a root client. MYSQL_ROOT_PASSWORD is optional, generated privately if omitted. Accounts initialize only on first boot. Changing .env later cannot reset an existing volume's passwords.
- MYSQL_HOST and REDIS_HOST default to 127.0.0.1. REDIS_PASSWORD is optional on local loopback. SERVER_PORT defaults to 8080. CORS_ALLOWED_ORIGINS accepts comma-separated exact origins, default http://localhost:5173.
- JWT_SECRET must encode at least 32 random bytes in base64. The local profile also accepts legacy raw values of at least 32 bytes. Keep it private. ADMIN_EMAIL and ADMIN_PASSWORD are optional first-start inputs. A matching FAN cannot be elevated by bootstrap.
- Local development uses MOCK. The push adapter requires VAPID_PUBLIC_KEY, VAPID_PRIVATE_KEY, VAPID_SUBJECT and a separate PUSH_STORAGE_KEY (32 random bytes encoded as base64) for encrypted endpoints and auth material. Keep keys stable across nodes. Leave unset during local testing.

## Start and verify

For an explicitly uncapped local HYBRID run, omit the three GROQ_*_DAILY_REQUESTS settings and GROQ_COMMENTARY_SUMMARY_RESERVE, then set AI_UNLIMITED_REQUESTS=true. An explicit daily cap, including zero, takes priority. With this opt-in the daily counter is for measurement only. Without a confirmed match WebSocket on either node the simulator uses templates and local summaries. Background tabs with an open socket count as viewers. Calls already in flight can finish after disconnect. Provider cooldowns and timeouts still apply. A failed commentary request uses a rotating local template. The Commentary notice clears on the next successful AI line. QA and moderation keep their existing unavailable responses.

Start from a fresh PowerShell window for live use. The MOCK overrides below are for development and take precedence over the private file. For the local Groq configuration use a fresh terminal, run docker compose up -d --wait at the root, then run java -jar target-match-ai/live-0.0.1-SNAPSHOT.jar --spring.profiles.active=local from backend. Use npm.cmd run dev from frontend in a second terminal.

```powershell
docker compose config --quiet
docker compose up -d --wait
docker compose ps
```

The first start downloads images. Both services should show healthy. MySQL runs SELECT 1 with the app account. Redis checks PONG. MySQL data persists in the Compose mysql-data volume.

This machine has a local Java 21 copy under ignored .tools. On another machine set JAVA_HOME to the installed JDK 21 instead. Maven Wrapper supplies Maven.

```powershell
$env:JAVA_HOME = (Get-ChildItem .tools -Directory -Filter 'jdk-21*' | Select-Object -First 1).FullName
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$env:MAVEN_OPTS = "-Dmaven.repo.local=$PWD\.tools\repository"
Set-Location backend
java -version
$env:AI_MODE='MOCK'
$env:AI_EXTERNAL_ENABLED='false'
.\mvnw.cmd "-Dinfra=true" verify
java -jar target/live-0.0.1-SNAPSHOT.jar --spring.profiles.active=local
```

In a second PowerShell window run `curl.exe -i http://127.0.0.1:8080/api/health`. Expect HTTP 200 and exactly `{"status":"ok"}`. This is liveness only. The infra test verifies JDBC, Flyway history and Redis PING. Local startup and the infra test apply V1–V5 automatically to the configured database. Confirm the destination before running. See [migration checks](TESTING.md) for a separate disposable test. For isolated tests without Docker run `.\mvnw.cmd test` in backend. To run directly from source use `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"`.

## Stop and troubleshoot

Press Ctrl+C in the app terminal, then run `Set-Location ..` and `docker compose stop`. Restart from the root with `docker compose up -d --wait`. Avoid volume removal, prune or factory reset. If Docker reports storage errors, check free space on the Windows drive hosting Docker, then restart Docker Desktop when other workloads are idle. If an account check fails, verify the original credentials.

## Two-node MOCK backend

Build the JAR using the steps above. Stop the host JVM first. In a PowerShell window at the root, set COMPOSE_JWT_SECRET privately or generate a temporary one for this session. The example below uses an isolated Compose project. It leaves the normal developer MySQL and Redis alone. Recreating nodes with a new key invalidates old sign-ins.

```powershell
$env:MYSQL_PORT='13308'
$env:REDIS_PORT='16379'
$bytes = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$env:COMPOSE_JWT_SECRET=[Convert]::ToBase64String($bytes)
$stack = @('-p','krikbuzz-phase5','-f','docker-compose.yml','-f','infra/compose-backend.yml')
docker compose @stack up -d --build
docker compose @stack ps
curl.exe http://127.0.0.1:8080/api/matches
```

Allow both JVMs time to start after MySQL is healthy. Nginx on 8080 balances both API and WebSocket traffic. Direct ports 8081 and 8082 support cross-node checks. Only loopback ports are published. The overlay forces MOCK, disables external AI and receives no Groq or push keys. Optional COMPOSE_ADMIN_EMAIL and COMPOSE_ADMIN_PASSWORD are for a private admin fixture. Stop this stack with `docker compose @stack stop` in the same window. Close that window before using normal developer ports again.

## Future deployment and AI activation

- HYBRID is the runtime default. Activate the reviewed versioned catalog once. Verify all nine outcome pools and recent-use exclusions. Keep template generation out of startup and load runs.
- Before any development call obtain developer approval for client, model, duration, attempt cap and data sent. This includes online template generation. Use private GROQ_COMMENTARY_API_KEY, GROQ_QA_API_KEY and GROQ_MODERATION_API_KEY with corresponding model settings for approved clients only. Never enable MOCK moderation on a public deployment.
- Set independent daily limits, timeouts and retry ceilings, reserve summary attempts and check current shared usage. Use AI_MODE=HYBRID and AI_LIVE_EVENTS=FOUR,SIX,WICKET for both boundary types and wickets. An existing WICKET-only override still narrows the default. The root .env is private. Set AI_EXTERNAL_ENABLED=true only within the approved scope on both nodes. Check each XAI client has a key, model and positive daily allowance. The commentary allowance must exceed the summary reserve for live delivery lines. Missing provider access yields labelled fallback commentary and HTTP 503 for live QA and moderation. MySQL usage limits still apply. The isolated Compose fixture always uses MOCK.
- For a separately approved FULL_AI evaluation, budget about 43,200 commentary attempts per 24 hours at a two-second interval before retries and summaries. Prefer a timed window. Record achieved coverage and [evaluation risk](DECISIONS.md). Restore the prior configuration immediately afterward and confirm spending stops when disabled.

## Always-on release

Use an always-on VM with restart policies and resource limits. Expose only TLS web traffic, redirect HTTP to HTTPS, isolate DB and Redis, restrict internal readiness and monitoring. Use a secret store, least privilege accounts and encrypted backups. Pin image versions, synchronize clocks and test restore before release. Keep migration rights separate from runtime privileges in production.

Record image digest and Flyway version. Back up MySQL, apply backward-compatible migrations once, roll one API at a time, drain sockets and verify reconnect on peer. Deploy static assets with versioned caches. Smoke test both nodes and confirm the approved mode, remaining budgets and actual output sources. For rollback restore previous compatible images and shell. If schema is incompatible, halt writers and coordinate a reviewed forward fix or backup restore with explicit data-loss assessment. Never erase volumes as a routine fix.

Monitor last ball age, commit latency, dispatcher lag, socket counts, replay duration, stale jobs, AI fallback rate, moderation failures, Redis errors, auth failures and database space. Alert on cadence >3 seconds or live latency ≥1 second. On Redis loss use DB polling and reject chat safely. On DB loss stop writes, show stale status, recover then replay. A single host cannot survive host loss. Confirm recovery objectives and provider budget before judging.
