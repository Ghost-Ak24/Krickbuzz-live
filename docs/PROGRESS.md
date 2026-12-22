# Progress index

Planning baseline awaiting review. No implementation, migration, test run or deployment has occurred. This index is intentionally stable. [Tasks](TASKS.md) defines dependencies and sole writers.

| Work | Baseline | Future owner log |
|---|---|---|
| 1A–1B | Pending | docs/progress/1-engine.md |
| 2A–2B | Pending | docs/progress/2-identity.md |
| 3A–3B | Pending | docs/progress/3-ai.md |
| B backend integration and contracts | Blocked on all three owners | docs/progress/1-engine.md |
| F frontend | Blocked on B | docs/progress/frontend.md |
| R release | Blocked on F | docs/progress/1-engine.md |

Create only your own log when your phase starts. Agents 2 and 3 link their module evidence to Agent 1 for B. Record B as passed only with the [required evidence](TASKS.md). No frontend work while B is pending.

Keep each checkpoint to a few lines. Include UTC, tool, task/state, changed paths, checks and outcomes, blocker and next action. Link existing evidence instead of copying it. Exclude secrets and raw user data. Missing evidence means unverified.

On a Codex/Copilot switch read the latest relevant checkpoint and prerequisite results. Inspect only the scoped status and diff. Resume at the recorded next action, preserving edits and reusing verified results unless inputs changed. Never push automatically.
