import { useState } from "react";
import Stadium from "./Stadium";
import { Activity, Radio, Table2 } from "lucide-react";
function Flag({ india }) {
  return india ? (
    <svg viewBox="0 0 36 24" aria-hidden="true">
      <path fill="#ff923d" d="M0 0h36v24H0z" />
      <path fill="white" d="M0 8h36v8H0z" />
      <path fill="#169341" d="M0 16h36v8H0z" />
      <circle cx="18" cy="12" r="3" stroke="#183a88" fill="none" />
      <path stroke="#183a88" d="M15 12h6M18 9v6M16 10l4 4m0-4l-4 4" />
    </svg>
  ) : (
    <svg viewBox="0 0 36 24" aria-hidden="true">
      <path fill="#12357f" d="M0 0h36v24H0z" />
      <path
        d="M0 0l18 12M0 12L18 0M9 0v12M0 6h18"
        stroke="white"
        strokeWidth="3"
      />
      <path d="M0 0l18 12M0 12L18 0" stroke="#ec3049" />
      <path d="M9 0v12M0 6h18" stroke="#ec3049" strokeWidth="2" />
      {[
        [9, 18, 3],
        [26, 5, 2],
        [22, 11, 2],
        [32, 9, 2],
        [27, 19, 2],
        [29, 13, 1],
      ].map(([x, y, s]) => (
        <path
          key={x}
          fill="white"
          transform={"translate(" + x + " " + y + ") scale(" + s + ")"}
          d="M0-1L.32-.32 1 0 .32.32 0 1-.32.32-1 0-.32-.32Z"
        />
      ))}
    </svg>
  );
}
function Ball({ ball }) {
  return (
    <span
      title={ball.outcome.replace("_", " ")}
      className={"ball " + ball.outcome}
    >
      {{ WICKET: "W", WIDE: "Wd", NO_BALL: "Nb", DOT: "•" }[ball.outcome] ??
        ball.batRuns}
    </span>
  );
}
const rate = (n) => n?.toFixed(2) ?? "–";
export function InningsBreak({ card, live }) {
  const last = card.recent.at(-1);
  if (!last?.inningsEnded) return null;
  const side = card.innings.find((i) => i.innings === last.innings);
  if (!side) return null;
  return (
    <section className="panel pad mt-5" role="status">
      <div className="eyebrow accent">
        {card.match.result || "Innings break"}
      </div>
      <h2 className="my-2">{side.battingTeam} innings highlights</h2>
      {side.highlights?.length === 3 ? (
        <ol className="grid gap-3 md:grid-cols-3">
          {side.highlights.map((line, index) => (
            <li className="flex gap-3 rounded-lg bg-white/5 p-4" key={line}>
              <strong className="accent">0{index + 1}</strong>
              {line}
            </li>
          ))}
        </ol>
      ) : (
        <p>Preparing three highlights…</p>
      )}
      {live && (
        <p className="muted mt-3">
          {card.match.result
            ? "The next match starts shortly."
            : "The chase starts shortly. Predictions are open for over 1."}
        </p>
      )}
    </section>
  );
}

export function Hero({ card, live }) {
  const { match, innings, recent } = card;
  const current = innings.at(-1);
  const balls = 120 - current.legalBalls,
    needed = current.target - current.runs;
  return (
    <section className="hero panel">
      <Stadium />
      <div className="stage">
        <div className="flex items-center gap-3 eyebrow">
          {live && (
            <span className="badge">
              <i />
              {match.result
                ? "Final"
                : recent.at(-1)?.inningsEnded
                  ? "Break"
                  : card.eligible
                    ? "Picks open"
                    : "Live"}
            </span>
          )}{" "}
          T20 <span>·</span> Match {match.cycle} <span>·</span>{" "}
          {current.innings === 1 ? "1st" : "2nd"} innings
        </div>
        <h1 className="sr-only">India vs Australia</h1>
        {match.teams.map((team) => {
          const side = innings.find((i) => i.battingTeam === team);
          return (
            <div key={team} className={"team " + (!side ? "waiting" : "")}>
              <Flag india={team === "India"} />
              <span>{team}</span>
              {side ? (
                <>
                  <b>
                    {side.runs}/{side.wickets}
                  </b>
                  <small>({side.overs} ov)</small>
                </>
              ) : (
                <small>Yet to bat</small>
              )}
            </div>
          );
        })}
        <p className="context">
          <span className="sr-only" role="status">
            {current.battingTeam} {current.runs} for {current.wickets},{" "}
            {current.overs} overs. {match.result}
          </span>
          {match.result ||
            (current.target
              ? "Australia need " + needed + " runs from " + balls + " balls"
              : "India batting first")}{" "}
          <span>CRR {rate(current.runRate)}</span>
          {current.target && balls > 0 && !match.result ? (
            <span>RRR {rate((needed * 6) / balls)}</span>
          ) : null}
        </p>
      </div>
      <div className="strip">
        <span className="eyebrow">Recent balls</span>
        <div className="flex gap-2">
          {recent.slice(-6).map((b) => (
            <Ball ball={b} key={b.seq} />
          ))}
          {!recent.length && "Awaiting first ball"}
        </div>
        <span className="ml-auto flex gap-2 items-center">
          <Activity /> {current.extras} extras
        </span>
      </div>
    </section>
  );
}
function Figures({ side }) {
  return (
    <section className="figures">
      <h3>
        {side.battingTeam} · {side.runs}/{side.wickets} ({side.overs})
      </h3>
      {side.highlights?.map((h) => (
        <p key={h}>{h}</p>
      ))}
      {["Batting", "Bowling"].map((label, i) => (
        <table key={label}>
          <thead>
            <tr>
              {[
                label,
                ...(i ? ["O", "R", "W", "Econ"] : ["R", "B", "4s", "6s", "SR"]),
              ].map((x) => (
                <th key={x}>{x}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {side.players
              .filter(
                (p) => p.team === (i ? side.bowlingTeam : side.battingTeam),
              )
              .map((p) => (
                <tr key={p.playerId}>
                  <th scope="row">
                    {p.name}
                    {!i && p.dismissed
                      ? " (out)"
                      : !i && p.playerId === side.strikerId
                        ? " *"
                        : ""}
                  </th>
                  {(i
                    ? [
                        Math.floor(p.ballsBowled / 6) +
                          "." +
                          (p.ballsBowled % 6),
                        p.conceded,
                        p.wickets,
                        rate(p.economy),
                      ]
                    : [
                        p.batRuns,
                        p.ballsFaced,
                        p.fours,
                        p.sixes,
                        rate(p.strikeRate),
                      ]
                  ).map((v, k) => (
                    <td key={k}>{v}</td>
                  ))}
                </tr>
              ))}
          </tbody>
        </table>
      ))}
    </section>
  );
}
export function Feed({ card, fallback }) {
  const [stats, toggle] = useState(false);
  const side = card.innings.at(-1);
  const name = (id) => side.players.find((p) => p.playerId === id)?.name;
  return (
    <section className="panel feed">
      <div className="tabs">
        <button aria-pressed={!stats} onClick={() => toggle(false)}>
          <Radio />
          Commentary
        </button>
        <button aria-pressed={stats} onClick={() => toggle(true)}>
          <Table2 />
          Scorecard
        </button>
      </div>
      {stats ? (
        [...card.innings]
          .reverse()
          .map((i) => <Figures side={i} key={i.innings} />)
      ) : (
        <>
          {fallback && (
            <p
              role="status"
              className="bg-amber-400/10 text-amber-200 px-5 py-3"
            >
              Groq limit reached or service unavailable. Commentary has switched
              to templates.
            </p>
          )}
          {card.innings.flatMap((i) =>
            i.highlights?.length
              ? [
                  <details key={i.innings}>
                    <summary>{i.battingTeam} innings highlights</summary>
                    {i.highlights.map((h) => (
                      <p key={h}>{h}</p>
                    ))}
                  </details>,
                ]
              : [],
          )}
          {!card.recent.length && (
            <p className="pad">Waiting for the first ball…</p>
          )}
          {[...card.recent].reverse().map((b) => (
            <article key={b.seq}>
              <span className="muted tabular-nums">
                {b.over - 1}.
                {b.legalAfter - (b.over - 1) * 6 + (b.legal ? 0 : 1)}
              </span>
              <Ball ball={b} />
              <div className="grow">
                <div className="flex justify-between gap-2">
                  <strong>
                    {name(b.bowlerId)} to {name(b.strikerId)}
                  </strong>
                  <b className="muted tabular-nums">
                    {b.runsAfter}/{b.wicketsAfter}
                  </b>
                </div>
                <p>{b.commentary?.line ?? "Commentary pending…"}</p>
              </div>
            </article>
          ))}
        </>
      )}
    </section>
  );
}
