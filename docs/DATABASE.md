# MySQL schema

Phase 4 implements [V1–V5](../backend/src/main/resources/db/migration). These files are the authoritative SQL. Keep applied checksums stable. Only Agent 1 adds subsequent migrations. No user accounts, prompts, tokens, commentary templates or deliveries are preloaded. V2 creates only innings 1. The future engine must create innings 2 with the chase target, figures and over slots when play changes sides. V4 initializes the three client lock rows.

MySQL 8.4 InnoDB, utf8mb4, UTC sessions, Flyway versioned migrations, Hibernate validate only. PK = primary key, U = unique, I = secondary index, ? = nullable. IDs and sequence cursors are BIGINT, team and player IDs are supplied (1–2 and 1–22). User, chat, template, job and subscription IDs auto-increment. Match sequence and event counters are application-managed. Counts and scores INT nonnegative, flags BOOLEAN, times DATETIME(6), codes VARCHAR(32) with CHECK lists. All other fields required. Index foreign keys, restrict deletion by default.

## Core tables

| Table | Columns and keys |
|---|---|
| teams | id PK, name VARCHAR(64) U |
| players | id PK, team_id FK teams, slot INT 1–11, name VARCHAR(80), U(team_id,slot) |
| matches | id VARCHAR(32) PK public slug, cycle_no, active_innings, last_seq, last_event_id, next_due_at, I(next_due_at) |
| cycles | match_id FK matches, cycle_no, PK(match_id,cycle_no), first_team_id and second_team_id FK teams distinct, started_at, ended_at?, status LIVE/COMPLETE, winner_team_id? FK teams, result VARCHAR(128)? |
| innings | match_id, cycle_no, innings_no 1–2, PK on these three, batting_team_id and bowling_team_id FK teams, runs, extras, wickets 0–10, legal_balls 0–120, target?, striker_id?, non_striker_id?, bowler_id? FK players, next_slot, started_at, ended_at?, end_seq? |
| match_overs | innings key + over_no 1–20 PK, bowler_id FK players, runs, legal_balls 0–6, started_seq?, ended_seq?, settled_at? |
| player_figures | innings key + player_id FK players PK, bat_runs, balls_faced, fours, sixes, dismissed, balls_bowled, conceded, wickets, wides, no_balls |
| balls | match_id, seq PK together, cycle_no, innings_no, over_no, attempt, striker_id, non_striker_id, bowler_id FK players, outcome DOT/ONE/TWO/THREE/FOUR/SIX/WICKET/WIDE/NO_BALL, bat_runs, extra_runs, legal, wicket, runs_after, wickets_after, legal_after, occurred_at, U(over key,attempt), I(innings key,seq) |
| events | match_id FK matches + event_id PK, kind, ball_seq?, payload JSON, created_at, I(match_id,ball_seq,kind) |

“Innings key” expands to match_id, cycle_no, innings_no. “Over key” adds over_no. Enforce composite FKs innings → cycles, match_overs and player_figures → innings, balls → match_overs. events(match_id,ball_seq) references balls when supplied. A match holds the current cycle number as a service-maintained pointer to avoid circular seed dependencies. Seed demo at cycle 1, innings 1, cursors 0. Seed all 20 over slots per innings so picks can reference future overs. Keep unused slots unstarted. Increment attempt even for illegal deliveries. Check extra outcomes imply illegal and one extra, wicket implies legal and zero runs. Service validates player membership and totals in the tick transaction.

## Participation and side effects

| Table | Columns and keys |
|---|---|
| users | id PK, email VARCHAR(254) U normalized, password_hash VARCHAR(100), name VARCHAR(60), role FAN/ADMIN default FAN, enabled, created_at |
| predictions | over key FK match_overs + user_id FK users PK, bucket VARCHAR(4) in 0-5/6-10/11+, status PENDING/SCORED/VOID, points? in 0/3/10, created_at, resolved_at?, I(match_id,cycle_no,status,user_id,points), I(user_id,match_id,cycle_no) |
| chat_messages | id PK, match_id FK matches, user_id FK users, body VARCHAR(500), created_at, I(match_id,id) |
| commentary_templates | id PK, catalog_version, outcome, variant INT 1–20, pattern VARCHAR(300), provenance VARCHAR(200), approved BOOLEAN, U(catalog_version,outcome,variant), U(catalog_version,outcome,pattern) |
| commentary | match_id + seq PK FK balls, line VARCHAR(300), source AI/HYBRID/MOCK/FALLBACK, template_id? FK commentary_templates, outcome, created_at, I(match_id,outcome,created_at,seq) |
| ai_usage | client + utc_day DATE PK, attempts, non_summary_attempts. Atomic conditional increment before each external attempt. |
| ai_clients | client PK COMMENTARY/QA/MODERATION, blocked_until? shared across midnight. Lock before daily usage. |
| summaries | innings key PK FK innings, highlights JSON array length 3, source AI/MOCK/FALLBACK, created_at |
| jobs | id PK, match_id and seq FK balls, kind COMMENTARY/SUMMARY/PUSH, status READY/RUNNING/DONE/FAILED, attempts, available_at, lease_until?, lease_token CHAR(36)?, error_code?, U(match_id,seq,kind), I(status,available_at,id), I(status,lease_until) |
| push_subscriptions | id PK, user_id FK users, match_id FK matches, endpoint TEXT, endpoint_digest BINARY(32), p256dh VARCHAR(160), auth_secret VARCHAR(128), created_at, U(match_id,endpoint_digest), I(match_id,id), I(user_id,match_id) |

Check points present only for SCORED, resolved_at present exactly for terminal picks. Unique prediction PK enforces one per target. Use explicit non-null checks in SQL checks. Protect push material at rest and omit it from logs. Delete expired subscriptions on provider 404/410. Summary job references terminal ball. Jobs use conditional lease completion. No AI output mutates balls.

## Ordering and migrations

Allocate per-match event IDs under matches row lock in the same transaction as visible changes. Never infer commit order from auto-increment. Lock order is match → cycle/innings → over → dependent rows. Job claims commit separately before processing. Finalizers acquire match before job. Chat takes match lock only after moderation. Retain the event ledger initially. Revisit payload growth after measuring daily volume. Replay scans balls by PK, leaderboard aggregates indexed predictions. Archive by status in place.

Agent 1 owns all Flyway files. V1 core, V2 seeds, V3 identity/picks, V4 chat/AI/jobs including catalog and usage, V5 subscriptions. Agents 2 and 3 review their fields before integration. Agent 3 supplies the versioned catalog for controlled import. Validate 15–20 distinct approved entries per outcome before activation. Read recent non-null template IDs ordered by created_at and seq descending under the match lock. Assemble migrations in order, never edit applied versions. [MigrationTest](../backend/src/test/java/in/krikbuzz/live/shared/MigrationTest.java) verifies a clean seed and concurrent upgrade with two independent Flyway clients. Follow [testing](TESTING.md) to reproduce.
