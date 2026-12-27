# Krikbuzz Live frontend

React 19, Vite 7 and Tailwind 4. Use Node 22.18 or newer in the Node 22 line. Fonts, icons and the stadium illustration are local. No frontend environment file or AI credential is needed.

## Local development

From the repository root, start Docker Desktop and run the following in PowerShell with Java 21 on PATH. Use the [local foundation setup](../docs/DEPLOYMENT.md) for the private environment file. Build the current source to include expanded Ask the Match and HYBRID routing.

```powershell
docker compose up -d --wait
$env:AI_MODE = 'MOCK'
$env:AI_EXTERNAL_ENABLED = 'false'
$env:CORS_ALLOWED_ORIGINS = 'http://localhost:5173'
Set-Location backend
.\mvnw.cmd "-Dbuild.dir=target-match-ai" -DskipTests package
java -jar target-match-ai/live-0.0.1-SNAPSHOT.jar --spring.profiles.active=local
```

Skip packaging if this JAR already matches your source. Open another terminal at the repository root.

```powershell
Set-Location frontend
npm.cmd ci
npm.cmd test
npm.cmd run build
npm.cmd run dev
```

Open [Match Centre](http://localhost:5173). The same-origin Vite proxy sends /api and /ws to 127.0.0.1 port 8080. Set API_ORIGIN in the frontend shell to override that target. Use localhost for the browser origin to match the WebSocket allowlist. Stop both processes with Ctrl+C. To stop your local data services, run `docker compose stop` from the root. Volumes are retained.

## Offline and device checks

Stop Vite dev and run `npm.cmd run preview` after building. Use a separate browser profile so the installed offline shell does not interfere with development. Preview and dev share port 5173. A release needs HTTPS, same-origin API routing and WebSocket upgrades. The build emits sw.js with a fingerprinted shell list. API responses never enter Cache Storage. A single localStorage record holds the public scorecard, cursor and saved time. Subscription IDs are scoped to the signed-in user. The browser stores the JWT in a persistent HttpOnly cookie. A valid session is restored on reload or reopening this origin. Sign out while connected to clear the cookie.

- Install via the browser or the install button when offered. After a delivery, disconnect and reload. Check the saved time, disabled predictions and restored score. Reconnect and check live updates.
- Try Tab, Shift+Tab, Enter and Escape with a screen reader. Confirm announcements for the score, connection state and errors.
- Ask the Match supports typing and optional speech recognition. Grant microphone access only if you want your browser's speech service to process audio. Edit the transcript before submitting.
- The bell requests notification permission on demand. Follow the [wicket alert walkthrough](../docs/DEPLOYMENT.md#wicket-alerts) with preview and the local Spring profile. The isolated Compose fixture omits push keys.

## Dashboard layout checks

Run `npm.cmd run build` then `npm.cmd run test:layout` from `frontend` with Chrome installed. The test starts a temporary preview on loopback port 5199. It supplies fixture HTTP responses and a local WebSocket handshake. No Docker, backend credentials or provider calls are needed. It checks narrow and wide layouts, delivery filters, navigation, accessibility, reduced motion, chat drafts and prediction history.

Match Centre places the next-over pick below the scoreboard, followed by commentary and fan chat. Select Scorecard to open the full innings figures. Predictions shows personal picks for the current match, Fan chat opens the larger conversation and Leaderboard shows ranks. Use the sidebar on desktop or the bottom bar on smaller screens. The sparkle button opens Ask the Match. The moon and sun controls switch themes and save the preference on this device. Both illustrations are bundled locally for offline use.

## Isolated browser tests

Use Chrome, Docker Desktop, a built frontend and the current JAR from the steps above. Stop any server on port 5173 first. Run this in a fresh PowerShell terminal from the repository root. This disposable project creates synthetic fans, picks and chat messages. It uses a temporary MySQL filesystem. Never point these checks at a shared database. The runner expects an accelerated simulator.

```powershell
$env:MYSQL_PORT = '13317'
$env:REDIS_PORT = '16387'
$env:API_A_PORT = '9181'
$env:BACKEND_BUILD_DIR = 'target-match-ai'
$env:MYSQL_DATABASE = 'frontend_test'
$env:MYSQL_APP_USER = 'frontend_fixture'
$env:MYSQL_PASSWORD = [guid]::NewGuid().ToString('N')
$env:REDIS_PASSWORD = [guid]::NewGuid().ToString('N')
$env:COMPOSE_JWT_SECRET = [Convert]::ToBase64String([guid]::NewGuid().ToByteArray()+[guid]::NewGuid().ToByteArray())
$env:GATE_SCHEDULE = 'true'
$env:SIMULATION_INTERVAL_MS = '450'
$env:CORS_ALLOWED_ORIGINS = 'http://localhost:5173'
$env:API_ORIGIN = 'http://127.0.0.1:9181'
$stack = @('-p','krikbuzz-ui7','-f','docker-compose.yml','-f','infra/compose-backend.yml','-f','tests/ws/gate-stack.yml')
docker compose @stack up -d --wait --build api-a
```

Wait for [the isolated scorecard](http://127.0.0.1:9181/api/matches/demo/scorecard) to return JSON. Then in the same shell run the following.

```powershell
Push-Location frontend
try { npm.cmd run e2e } finally {
  Pop-Location
  docker compose @stack stop
}
```

The browser suite starts preview itself. It runs against the real MOCK fixture with explicit doubles for voice, push subscription provisioning and error responses. Chrome DevTools delivers synthetic background push events. See [Phase 7 results](../docs/progress/frontend.md).

