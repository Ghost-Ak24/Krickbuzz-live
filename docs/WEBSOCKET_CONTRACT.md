# Native WebSocket contract

The handler validates the cursor and match on socket establishment and closes invalid requests with 1008. It limits outstanding registrations to 512 per JVM, returning 1013 on overload. This is separate from the 512 pending frames per connection. It initializes each room on first registration, with a single dispatcher serializing short registration and drain operations. Each session's virtual-thread writer consumes its immutable replay before the pending queue. No other thread writes application messages to that socket.

Required route `/ws?matchId=demo&since=41` with public match ID and last received sequence. Each delivery is one text JSON object requiring type ball and integer seq. Replay all greater sequences in ascending order before live. All extra fields, other events and the following protocol details are proposed. Use wss in production, validate Origin and match before upgrade. Public read-only channel, no bearer query strings or STOMP.

## Example frame

```json
{
  "type":"ball","seq":42,"matchId":"demo","cycle":1,"innings":1,
  "over":7,"attempt":4,"outcome":"WIDE","legal":false,"wicket":false,
  "batRuns":0,"extraRuns":1,"strikerId":1,"nonStrikerId":3,"bowlerId":19,
  "runsAfter":65,"wicketsAfter":1,"legalAfter":39,"target":null,
  "overEnded":false,"inningsEnded":false,"occurredAt":"2026-01-01T00:01:24.000Z"
}
```

Seq never resets. Attempt is one-based within over including extras. Actors are pre-ball IDs. After fields are cumulative for that innings. Target null in first innings. Outcome enum and constraints follow [database](DATABASE.md). occurredAt is generated before commit. Commentary arrives separately. Every subscriber receives the same persisted line for a sequence. Source follows the [HTTP contract](API_CONTRACT.md). Summary source is AI, MOCK or FALLBACK. Reconnection never triggers inference. Replay uses the same immutable ball fields.

## Additional server frames

Every frame carries type and matchId. Nested shapes follow [HTTP](API_CONTRACT.md). Event IDs are internal dispatcher cursors, never ball sequence substitutes.

| type | Additional fields | Client action |
|---|---|---|
| ready | throughSeq | Replay complete up to this watermark. Refresh secondary snapshots. |
| commentary | seq, line, source | Upsert by match and ball seq, allow late arrival across cycles. |
| leaderboard | cycle, throughSeq, entries | Replace top ten for this cycle, refresh personal pick and full standings. |
| chat | message:Message | Merge by message ID. |
| inningsEnd | cycle, innings, throughSeq, runs, wickets | Refresh scorecard. |
| summary | cycle, innings, throughSeq, highlights:[string], source | Attach to completed innings. |
| cycleEnd | cycle, throughSeq, result | Preserve final result until new cycle. |
| cycleStart | cycle, throughSeq | Refresh the roster, standings and opening prediction window immediately. The cursor is unchanged until ball one. |

## Race-free handoff

1. Each instance tracks a committed last_event_id per active room. Subscribe to Redis channel krikbuzz.demo carrying committed event IDs as hints. Poll MySQL every 200 ms for active rooms even without hints. Drain events by event_id ascending in bounded batches. Ignore stale hints, never skip to a hinted ID.
2. Serialize registration on this dispatcher. In one short primary DB snapshot capture H = last_seq and E = last_event_id. Validate 0 ≤ since ≤ H. Register a replaying session with floor E before releasing dispatcher. Events already dispatched are covered by the snapshot. Any undrained event ≤ E is ignored for this session. All events > E enter its ordered pending buffer.
3. A separate replay reader streams immutable balls since < seq ≤ H in ascending keyset pages of 256 through a single serialized session writer with backpressure. No long DB transaction. Send ready(H) after the final replay ball. Atomically on the dispatcher splice pending frames after ready and switch to live. All subsequent frames use that same writer. Never broadcast directly from the scheduler or Redis callback.
4. Maintain last enqueued ball sequence per session. Suppress older duplicates. On a forward gap pause that session and fetch missing balls before the higher one. No concurrent sends. Bound pending plus outbound backlog, initially 512 frames per session. Close a persistently slow client with 1013 and resume from last applied seq. Isolate slow sockets from dispatch and DB threads.
5. Client applies only next contiguous ball, ignores duplicates and reconnects on gaps. Save scorecard and matching cursor atomically. First visit fetch active scorecard, connect since asOfSeq. Reconnect with exponential jitter 0.5–15 seconds. Ping every 20 seconds, close after 45 seconds without pong. Invalid cursor closes 1008 and requires a fresh snapshot. Never silently reset on ordinary disconnect.

Replay guarantee covers balls. For missed chat, commentary, summaries and standings, refetch after ready and merge by stable IDs. Use HTTP balls since the oldest displayed sequence minus one for missing lines. Buffer concurrent secondary updates during snapshot refresh and apply newer revisions without regressing the score. Delivery target applies to connected live clients. Report catch-up separately. Exactly-once display across a broken transport depends on the client cursor.
