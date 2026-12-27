# Decision register

The backend gate, mode defaults and spending safeguards are developer constraints. Implementation details below remain proposals. The brief fixes the scope in [Requirements](REQUIREMENTS.md). Record acceptance date, reviewer and superseding entry here when agreed.

| ID | Proposal and rationale | Question for developer |
|---|---|---|
| D1 | India bats first every cycle. Simplified T20 scoring with bowled wickets only, one-run extras, no free hits, byes, run-outs or super over. A level finish is a tie. | Does judging require additional laws, rotating teams or specific rosters? |
| D2 | One-based overs. Accept the first unstarted over during live play and the break, including over one before ball one. Score partial final overs and void unused picks. Cycle-only standings include zero scores. | Confirm partial overs, prediction horizon and ranking scope. |
| D3 | Public reads including chat history and socket. Require bearer for predictions, chat writes, ask and push. ADMIN can request one due tick. Optional operator bootstrap. | Confirm auth matrix, simulate semantics and any hidden response envelopes. |
| D4 | Optional cycle field guards stale picks. Without it use current locked cycle for required clients. Chat spans demo cycles. | Accept ambiguity for delayed legacy requests at rollover? |
| D5 | Use 15 reviewed AI templates per outcome and a five-template exclusion window. Constrain Groq to verified phrase choices and statistical intents. Fail closed on moderation. Use deterministic labelled fallbacks for unavailable commentary and summaries. | Confirm acceptable AI output constraints, approved models, quotas, spend and permission to send chat text to Groq. |
| D6 | The demo uses one Render web service, private Key Value and external MySQL. Vercel forwards HTTP calls and the browser opens WSS directly. The two-JVM VM option still uses a MySQL row lock for distributed ticks. | Render Free can sleep, pausing the simulator. The demo has no peer failover. Verify database costs, TLS and public origins before release. |
| D7 | Measure event creation through browser receipt including commit, separately report replay and degraded periods. Keep all balls and cycle records, pending privacy policy for accounts, chat and subscriptions. | Confirm benchmark environment, privacy, deletion and retention requirements. |

## Evaluation and credit trade-off

HYBRID reuses AI-authored wording. A judge requiring a new inference for every delivery could mark cached balls incomplete even when every fan receives grounded commentary. MOCK provides no live AI evidence. FULL_AI is optional for a developer-approved evaluation window. At one delivery per two seconds, ten minutes needs about 300 commentary attempts before retries and summaries. Confirm allowance and duration before enabling. Budgets always win. Report unique deliveries, live successes, template lines, mocks, fallbacks and total attempts. A mode label alone proves no coverage.

Before coding resolve D1–D5 or explicitly adopt these defaults. Before public launch resolve D6–D7, verify provider availability and confirm any official rubric updates.
