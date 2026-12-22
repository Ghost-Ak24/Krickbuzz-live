# Krikbuzz Live

An always-running India vs Australia T20 match centre for the AccioJob India AI Open. Fans follow every ball of `demo`, predict overs, chat and ask questions about the scorecard.

**Phase 7 frontend integrated.** [Run the dashboard locally](frontend/README.md) using the verified MOCK JAR. See [frontend checks](docs/progress/frontend.md) and [Gate B evidence](docs/progress/1-engine.md).

## Build order and AI costs

Three backend owners build and test their modules first. [Gate B](docs/TASKS.md) requires integrated Spring Boot services and verified HTTP and socket contracts before any React work. Each owner keeps a short handoff log.

HYBRID is the runtime default. Use MOCK for development, automated tests and load runs. External AI is disabled in the example environment and requires developer approval for routine development. FULL_AI is optional and budgeted. Cached commentary may lose credit under the per-ball AI requirement. See [evaluation risk](docs/DECISIONS.md).

## Review path

1. Compare [scope](docs/REQUIREMENTS.md) with the [architecture](docs/ARCHITECTURE.md) and [database](docs/DATABASE.md).
2. Freeze the [REST](docs/API_CONTRACT.md) and [WebSocket](docs/WEBSOCKET_CONTRACT.md) contracts.
3. Assign [tasks](docs/TASKS.md), follow [progress](docs/PROGRESS.md) and collect [test evidence](docs/TESTING.md).
4. Use the [deployment guide](docs/DEPLOYMENT.md) for planned setup, secrets and release checks.

## Local quick start

Start Docker Desktop. Open PowerShell at the project root with JDK 21 and a private .env containing MYSQL_PASSWORD and JWT_SECRET. See [Windows setup and troubleshooting](docs/DEPLOYMENT.md) for the local JDK, Docker PATH and two-node commands.

```powershell
docker compose up -d --wait
$env:AI_MODE = 'MOCK'
$env:AI_EXTERNAL_ENABLED = 'false'
Set-Location backend
.\mvnw.cmd "-Dinfra=true" verify
java -jar target/live-0.0.1-SNAPSHOT.jar --spring.profiles.active=local
```

Open [the scorecard](http://127.0.0.1:8080/api/matches/demo/scorecard) or connect to `ws://127.0.0.1:8080/ws?matchId=demo&since=0`. Press Ctrl+C to stop Java, then run `docker compose stop` from the root. No automatic Git publication.
