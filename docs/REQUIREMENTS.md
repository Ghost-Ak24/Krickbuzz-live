# Scope and acceptance

Scope combines the original project brief and the later developer constraints below. The latter govern implementation. IDs below track that brief. No independent competition rules are assumed. Designs, numeric tuning and extra interfaces in other documents are proposals unless explicitly required here or marked required in the contracts.

| ID | Required outcome |
|---|---|
| M1 | Signup and login return JWTs. BCrypt passwords, server-enforced FAN and ADMIN. Public signup cannot grant ADMIN. |
| M2 | Public demo continuously cycles complete India vs Australia T20s with 11 players each. At least one ball per three seconds during active play, with separate over and innings breaks, weighted local simulation, wickets, runs, wides, no-balls, strike, accurate player and team figures, innings and chase. Persist all balls and archive cycles with ever-increasing sequence. No cricket API. |
| M3 | Every ball reaches at least 50 simultaneous native socket clients within one second. Ordered complete replay from last received sequence before live, without gaps or duplicates. AI cannot delay delivery. |
| M4 | One prediction per user, cycle, innings and over. Lock on first delivery even if illegal. Buckets 0-5, 6-10, 11+ score 10 exact, 3 adjacent, 0 otherwise exactly once at over end. Live leaderboard. Server transaction enforces both gates. |
| M5 | Match chat persisted and broadcast after AI approval. Distributed per-user sliding limit five messages per ten seconds. Abuse 422, excess 429, safe failure. |
| M6a | Original evaluation target requires AI commentary for every delivery. One asynchronous verified line per sequence, bounded queues, timeouts, controlled retries and fallback. See runtime override below. |
| M6b | Match Q&A grounded in verified DB statistics only. Controlled read-only tools, no invented numbers or unrestricted SQL. Reject injection and unsupported requests. |
| M6c | Independent commentary, QA and moderation keys and configurable models as named in the environment example. |
| M7 | Mobile-first scoreboard, player stats, commentary, predictions, ranking, chat and Ask the Match. Loading, empty, failure and reconnect states, keyboard and screen-reader support. |
| G1 | Two Spring instances, Redis Pub/Sub fanout and one distributed, transactionally guarded simulator. |
| G2 | Three AI-generated grounded highlights at each innings end. |
| B1–B3 | Browser wicket push, installable PWA with last scorecard offline, and voice questions respectively. |

## Developer constraints superseding earlier defaults

- Complete and verify the backend with three owners and owner-written tests before any React implementation. See [gate B](TASKS.md).
- MOCK has zero external calls. HYBRID is the runtime default. FULL_AI optionally requests live commentary on every ball. Preserve live summaries, grounded Q&A and pre-acceptance moderation within client budgets. Require developer approval before external development calls. Use mock providers for every automated and load test.
- Generate and store 15–20 AI-authored templates per common outcome, substitute verified names and facts and avoid recent repeats. Share one result per delivery across fans. Restrict HYBRID live commentary to configured highlights within budget.
- The original full-per-ball evaluation expectation remains a scoring risk for cached lines. Report actual live coverage and fallbacks separately.

All rows are in project scope including good-to-haves and bonuses. Required paths and minimum payloads are recorded in the two contract documents. Use React, Vite, Tailwind, Java 21, Spring Boot, Spring Security, JWT, BCrypt, MySQL, Flyway, Spring Data JPA, native WebSockets, Redis, Groq, JUnit, Mockito, integration and socket load tests, Docker Compose and Git. Keep a modular monolith. Exclude STOMP, FastAPI, Kafka, LangChain, LangGraph, vector databases and extra services for application logic.

Use UTC, MySQL authority, atomic ball and score updates, ordered post-commit publication and durable recovery. Keep secrets private and servers awake. [Testing](TESTING.md) maps each row to evidence. A top-20 finish is an aspiration, never an acceptance claim.
