# HTTP contract

Phase 6 verifies the routes below. Readiness is loopback-only and blocked at the proxy. Unconfigured push key and subscription creation return 503. Invalid numeric query and path parameters return 400. Local MOCK moderation uses test vocabulary only. Never use it for public moderation.

The supplied paths, methods and explicitly marked fields are required. All other details including statuses except mandated 422 and 429, auth defaults and extensions are proposed. Substitute demo for :id. JSON UTF-8, camelCase, UTC ISO 8601 timestamps, integer IDs and counts within browser safe range. Over and innings numbers start at 1. Sequence 0 means no balls seen. Requests reject unknown properties. No secrets in URLs. Use Authorization Bearer JWT or the same-origin browser session on protected routes. ADMIN inherits FAN actions.

## Required routes

| Method and path | Access | Request → success |
|---|---|---|
| GET /api/health | Public | 200 `{"status":"ok"}` exactly, liveness |
| POST /api/auth/signup | Public | Required `{"email":"fan@example.org","password":"sample-passphrase","name":"Asha"}` → 201 Auth |
| POST /api/auth/login | Public | Required email and password strings → 200 Auth |
| GET /api/auth/session | Authenticated | 200 {user} or 401 for missing or expired credentials |
| POST /api/auth/logout | Browser session header | 204 expires the browser cookie even if its JWT has expired |
| GET /api/matches | Public | 200 `{"matches":[Match]}` |
| GET /api/matches/:id/balls?since=0 | Public | Required `{"balls":[Ball]}` all seq greater than since ascending through snapshot watermark, no silent cap |
| POST /api/matches/:id/predictions | FAN | Required `{"innings":1,"over":2,"bucket":"6-10"}`, optional cycle integer → 201 Pick |
| GET /api/matches/:id/leaderboard | Public | 200 Board, optional cycle defaults current |
| POST /api/matches/:id/chat | FAN | Required `{"text":"Great shot!"}` → 201 Message after moderation |
| POST /api/matches/:id/ask | FAN | Required `{"question":"What is the current run rate?"}` → 200 required `{"answer":"..."}`, optional asOfSeq |
| POST /api/matches/:id/simulate | ADMIN only | Empty body → 200 `{"advanced":true,"seq":45}` or advanced false with current seq if early |

Browser sessions opt in with `X-Krikbuzz-Session: 1` on signup, login, restore, protected calls and logout. Keep this custom header out of the CORS allowlist. Browser signup and login return only `{user}` and set the host-only `krikbuzz_session` cookie (HttpOnly, Secure, SameSite=Lax, Path=/api). Use HTTPS or localhost. Max-Age matches JWT_TTL_SECONDS (default 3600), with no renewal on restore. Logout deletes the cookie. Explicit bearer credentials take precedence.

Without the browser header, signup and login retain the original Auth response. Auth requires token and user. Example `{"token":"<jwt>","user":{"id":7,"name":"Asha","role":"FAN"}}`. Valid email up to 254 characters, nonblank display name 1–60, password at least 10 characters and at most 72 UTF-8 bytes. No role input. Chat 1–500 and question 1–300 trimmed characters. Unsupported ask returns 200 with a fixed refusal. Provider failure, exhausted budget or provider cooldown returns 503 for ask and moderation. Chat user-window violations remain 429.

## Proposed shapes

Notation lists required fields, ? allows null, brackets indicate arrays. Ball is the exact [socket ball object](WEBSOCKET_CONTRACT.md), optionally enriched on HTTP with commentary or null. Numeric fields are integers except rates. All names, statuses, timestamps and bucket values are strings.

- Match = {id, cycle, status, teams:[string], innings, lastSeq, result?}. Status LIVE or COMPLETE.
- Scorecard = {match:Match, asOfSeq, innings:[Innings], recent:[Ball], eligible:Target?}. Recent is up to 12 balls ascending for this cycle. asOfSeq is the match cursor at read time.
- Innings = {innings, battingTeam, bowlingTeam, runs, wickets, extras, legalBalls, overs, runRate?, target?, strikerId?, nonStrikerId?, bowlerId?, players:[Figures], highlights?:[string]}. Overs is a display string.
- Figures = {playerId, name, team, batRuns, ballsFaced, fours, sixes, dismissed:boolean, strikeRate?, ballsBowled, conceded, wickets, economy?}.
- Target = {cycle, innings, over}. Pick = {cycle, innings, over, bucket, status, points?}. Bucket exactly 0-5, 6-10 or 11+. Status PENDING, SCORED or VOID.
- Board = {cycle, entries:[{rank,userId,name,points}]}. REST returns all scored participants in rank order.
- Message = {id, matchId, userId, name, text, createdAt}. No email.
- Commentary = {seq,line,source}. Source AI for validated live generation, HYBRID for cached AI templates, MOCK for test doubles or FALLBACK for degraded output. Source records actual origin independently of configured mode.

## Proposed extensions

| Route | Access and response |
|---|---|
| GET /api/ready | Internal 200 or 503 {database:boolean,redis:boolean,simulator:boolean} |
| GET /api/matches/:id/scorecard?cycle=1 | Public 200 Scorecard. Omit cycle for active snapshot. Eligible is the first unstarted over in the active innings. During over 1 and the following seven-second break, over 2 is eligible. The first attempt locks that over, even on a wide or no-ball. Archives and innings with no remaining unstarted over have no target. Innings breaks last 15 seconds, extended if necessary to show the summary for eight seconds. |
| GET /api/matches/:id/predictions/me | FAN 200 {picks:[Pick]} for current cycle |
| GET /api/matches/:id/chat?before=101 | Public 200 {messages:[Message]} last 50 before exclusive ID, oldest first. Omit for latest. |
| GET /api/matches/:id/push/key | Public 200 {publicKey:string} VAPID public key only |
| POST /api/matches/:id/push | FAN {endpoint,keys:{p256dh,auth}} browser strings → 201 {id}. Validate HTTPS provider allowlist and block private destinations and redirects. |
| DELETE /api/matches/:id/push/:subscriptionId | FAN owner only → 204 |

## Errors and recovery

Proposed `{"error":{"code":"OVER_LOCKED","message":"This over has started.","requestId":"opaque"}}`. Use 400 for validation, invalid or ahead cursor, 401 missing/invalid credentials, 403 insufficient role, 404 unknown resource, 409 email taken, duplicate pick, stale cycle or locked over. **Required** 422 for abusive chat and 429 for rate limit. Include Retry-After seconds on 429. Return 503 for unavailable required dependencies. No stack traces. On a pick conflict refresh scorecard and own picks. Since defaults to 0 and is nonnegative. For large reads stream a JSON array in keyset batches bounded by the captured lastSeq. Clients retry incomplete responses from last applied seq.
