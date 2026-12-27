# Krikbuzz Live · Three-minute demo

**Opening line**

“Watch the score in these two windows. They’re following the same simulated India–Australia T20. While this over is being played, I’ll pick how many runs the next one will produce.”

## Before presenting

- Follow the [quick start](../README.md#run-locally-on-windows). Use production preview on localhost or an HTTPS deployment. Open a desktop window and a second narrow window. Sign in with a dedicated fan account before sharing your screen.
- Confirm the mode. Use [HYBRID](DEPLOYMENT.md#groq-configuration) for an approved live Groq demonstration. In MOCK, identify the provider as simulated. Keep credentials, personal notifications and network headers off screen.
- Enable [wicket alerts](DEPLOYMENT.md#wicket-alerts) in a regular browser profile. Allow microphone access only if you want to demonstrate voice. Check the score is moving in both windows.
- Record two short clips in advance if available. Capture an actual wicket with its OS alert and an innings ending with three highlights. Label recorded clips clearly. These events occur naturally and may fall outside the three-minute window.

## Live walkthrough

| Time | On screen | Narration |
| --- | --- | --- |
| 0:00–0:20 | Point to the batting side, current score, striker and latest delivery in both windows. | “Each ball has a sequence number. Both fans receive the same score and commentary.” |
| 0:20–0:45 | During an over, read out the target over, select **6–10**, then **Submit prediction**. | “The first delivery attempt closes the window, even on a wide. An exact bucket earns ten points and a neighbouring bucket earns three.” |
| 0:45–1:10 | Post “What a finish to that over!” in chat. Show it arriving in the other window. Return to the settled pick and leaderboard when the target over ends. | “Messages go through moderation before publication. Everyone sees the points once the over settles.” |
| 1:10–1:40 | Open Ask the Match. Ask about a batter visible on screen, then compare the answer with the scorecard. Dictate the second prompt if supported. | “The answer comes from the match records. The projection uses the current run rate, so it can change with the next ball.” |
| 1:40–2:00 | Show a routine delivery and a boundary or wicket in the commentary feed. | “In HYBRID we fill routine lines with verified ball data. Groq handles selected highlights while people are watching. One result serves the whole audience.” |
| 2:00–2:25 | Show the wicket alert and the three-highlight recap live or use the labelled clips. | “Subscribed fans can follow wickets in the background. At the break we pause so everyone can read the three highlights.” |
| 2:25–2:45 | In the second window only, use browser offline mode after a delivery, reload and show the saved timestamp. Restore the network. | “This is the last saved score. Predictions stay disabled offline. When we reconnect, missed balls are recovered in order.” |
| 2:45–3:00 | Show the [architecture diagram](ARCHITECTURE.md#system-diagram). | “MySQL keeps the match history. Redis wakes the connected servers. Scoring continues while commentary and wicket notifications run separately.” |

## Ask the Match cue card

- “Hello” — show the short introduction.
- “How many runs has Rohit Sharma scored?” — use the name of a batter who has appeared in this match.
- “What is the projected total at the current run rate?” — use the first innings after several legal balls.
- “Who will win tomorrow’s match?” — show how the assistant handles a question outside this scorecard.

## If the live demo changes course

If the innings ends before a pick is available, show the recap and submit in the next innings. If Groq is unavailable, show the commentary fallback notice and explain that live questions and moderation may be unavailable. If speech recognition is denied, type the same prompt. If an alert has not reached the device, describe it as unverified. Reload while online to show that a valid login survives refresh.

**Closing line**

“Two fans can watch the same delivery, compete on the next over and check an answer against the scorecard, all without leaving the match.”
