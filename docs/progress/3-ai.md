# Agent 3 · Phase 5

Greeting-only messages use a short local response. Live questions now include innings breakdowns even when phrased differently from the local grammar. The isolated askSmoke test verified five greetings with zero provider calls and one live Groq scoreboard question.

2026-12-25 · Replaced xAI with Groq. Ask sends verified scorecard rows for multi-fact selection. Unknown response keys are refused. GroqSmokeTest is opt-in for a fresh ask_fixture database only. The isolated live check passed for chat, player comparison, commentary and summary after waiting for socket readiness. No continuous live simulator was started.

2026-12-25 · Live commentary and innings summaries now require a confirmed match viewer. Empty rooms use ordinary templates and local summary facts. Rebuilt target-match-ai with MOCK and external AI disabled. AiModuleTest, HybridMatchTest, LiveSocketsTest and SocketAudienceTest passed 27/27 with isolated MySQL and Redis. Remote presence used two Redis listeners in one JVM with a simulated peer socket registry. No live provider traffic.

2026-12-22 13:50 UTC · Codex · 3A and 3B ready for integration review

- Main and test Java packages ai and chat. Added leased jobs, 135 offline Codex templates, commentary, three-fact summaries, grounded questions, independent provider controls and moderated chat. No external provider calls. No migration or shared port edits.
- MOCK uses local fixtures and a limited abuse keyword list for testing only. HYBRID and FULL_AI require the explicit external switch, keys, models and allowances. Live moderation failures return 503. Limit retries to 0–3 and timeouts to 1–5000 ms. Only the commentary client spends summary reserve.
- QA accepts current score, target, rate, last completed over, leading scorer and named batting/bowling figures. Answers are rendered from a scorecard snapshot. Live model labels must agree with the local allowlist. Unsupported or injected prompts receive a fixed refusal. Summaries render three distinct supplied facts from total, batter, bowler, extras and length. Wrong model IDs trigger labelled fallback.
- From backend, with local Compose healthy, Java 21 and MOCK, ran `.\mvnw.cmd -o "-Dbuild.dir=target-agent3" "-Dinfra=true" "-Dtest=ChatControllerTest,AiModuleTest,AiBudgetTest" test`. Passed 10/10 with real MySQL rollback, fake HTTP responses and no external traffic. First sandboxed Mockito run stalled. Isolated rerun passed. No live model, cross-node lease crash or performance claims. Next check integrated stream and chat via Agent 1.

## Local PowerShell examples

Use an authenticated FAN token held privately in the current shell as $token. Each send counts toward the chat limit even if rejected.

```powershell
$base = 'http://127.0.0.1:8080/api/matches/demo'
$headers = @{ Authorization = "Bearer $token" }
Invoke-RestMethod "$base/chat" -Method Post -Headers $headers -ContentType application/json -Body '{"text":"Great shot!"}'  # 201
Invoke-RestMethod "$base/chat" -Method Post -Headers $headers -ContentType application/json -Body '{"text":"You idiot!"}'  # 422
Invoke-RestMethod "$base/ask" -Method Post -Headers $headers -ContentType application/json -Body '{"question":"What is the score?"}'
```

## 2026-12-22 19:01 UTC · Codex · Phase 6 verification

- No production edits. Added FanApiIntegrationTest and AiRaceTest, extended AiModuleTest. MOCK only with injected fake transports for live-mode paths. No external AI calls.
- In backend with development Compose running, `.\mvnw.cmd -o "-Dbuild.dir=target-agent3" "-Dinfra=true" "-Dtest=ChatControllerTest,FanApiIntegrationTest,AiBudgetTest,AiModuleTest" test` passed 17/17. H1 exercised MockMvc with authenticated fixtures, MySQL rollback, Redis, public history, accepted chat event, abuse/rate errors, validation and grounded ask. I1–I4 included unsupported/injected prompts, malicious intent output, rollover, unavailable provider, first-innings fallback and a one-wide chase, reserved slots, cooldown and request suppression.
- Two additional AiRaceTest checks passed on standalone MySQL tmpfs. Four blocked workers left eight jobs ready. A second runner reclaimed the expired lease and completed newer jobs first. Twelve unique results persisted without duplicate events or repeated template IDs within five completions. Two independent gateway instances raced for one remaining QA slot. Yesterday's usage did not affect today. A simulated timeout charged both attempts. No separate 50-subscriber measurement in this suite. See Agent 1 for socket evidence.

To repeat the isolated checks, from backend with Docker on PATH and port 13319 free, use a fresh PowerShell session.

```powershell
$spec = "../.tools/agent3-compose.yml"
(Get-Content src/test/resources/compose-migrations.yml -Raw).Replace("13307:3306","13319:3306") | Set-Content $spec -Encoding UTF8
$env:MIGRATION_TEST_PASSWORD = [guid]::NewGuid().ToString("N")
$env:AI_TEST_PASSWORD = $env:MIGRATION_TEST_PASSWORD
try {
    docker compose -p krikbuzz-phase6-ai -f $spec up -d --wait
    if ($LASTEXITCODE -ne 0) { throw 'Test database unavailable' }
    .\mvnw.cmd -o "-Dbuild.dir=target-agent3" "-DaiRace=true" "-Dtest=AiRaceTest" test
    if ($LASTEXITCODE -ne 0) { throw 'Race checks failed' }
} finally {
    docker compose -p krikbuzz-phase6-ai -f $spec stop
    Remove-Item Env:AI_TEST_PASSWORD, Env:MIGRATION_TEST_PASSWORD
}
```

## 2026-12-25 · HYBRID and Ask the Match

- HYBRID limits Grok delivery requests to FOUR, SIX and WICKET by default. Configuration may narrow this list. All other outcomes use stored templates. The provider selects validated phrases and the server substitutes verified facts. Local and test runs remain MOCK. No live Grok quality or credit claim.
- Ask resolves full roster names across innings, handles chase and scorecard questions, computes a conditional 20-over projection from legal balls and reads over, partnership, powerplay and dismissal facts through the scorecard cursor. Added two example questions to the Ask dialog. The API shape is unchanged.
- Java 21 offline Maven package with `-Dbuild.dir=target-match-ai` and `-Dtest=AiModuleTest,HybridMatchTest` passed 23/23 including all nine outcome routes with local doubles. Initial sandbox Mockito attach failed. The rerun outside the sandbox passed after correcting the fixture column names and roster lookup. Frontend production build passed.
- Isolated Compose MOCK API, MySQL and Redis exercised authenticated requests. Chrome at 390 px verified all three shortcuts. At sequence 172 Australia had 84 from 47 legal balls. The API returned a 214-run full-length projection, target 194 and 110 needed off 73. Rohit's first-innings 25 from 15 remained available. Stopped krikbuzz-ask25. No external AI or changes to the private environment.

2026-12-25 · Added explicit uncapped opt-in for clients without daily limits, retained usage accounting and provider cooldowns, and rotated FALLBACK commentary templates. Rebuilt target-match-ai. AiModuleTest, HybridMatchTest and AiBudgetTest passed 25/25 with isolated MySQL and fake HTTP. Stopped the fixture. Updated the private local configuration as requested after testing. No live calls or credential changes.
