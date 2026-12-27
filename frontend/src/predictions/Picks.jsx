import { useState, useEffect } from "react";
import {
  Target,
  Trophy,
  History,
  LockKeyhole,
  Check,
  Medal,
} from "lucide-react";
export function Picks({
  card,
  request,
  user,
  live,
  settlement,
  open,
  retry,
  expanded,
}) {
  const [picks, set] = useState([]);
  const [pending, wait] = useState(false);
  const [error, fail] = useState("");
  const [choice, select] = useState(null);
  const target = card.eligible;
  const key = target && [target.cycle, target.innings, target.over].join("/");
  const pick = picks.find(
    (p) => [p.cycle, p.innings, p.over].join("/") === key,
  );
  const history = picks
    .filter((p) => p.cycle === card.match.cycle)
    .sort((a, b) => b.innings - a.innings || b.over - a.over);
  const last = history.find((p) => p.status === "SCORED");
  useEffect(() => {
    let active = true;
    if (user && live)
      request("predictions/me")
        .then((d) => {
          if (active)
            set((old) => [
              ...d.picks,
              ...old.filter(
                (p) =>
                  p.cycle === card.match.cycle &&
                  !d.picks.some(
                    (q) => q.innings === p.innings && q.over === p.over,
                  ),
              ),
            ]);
        })
        .catch((e) => {
          if (active) fail(e.message);
        });
    return () => {
      active = false;
    };
  }, [settlement, user, live, card.match.cycle]);
  async function submit() {
    if (!user) return open("Account");
    wait(true);
    fail("");
    try {
      const p = await request("predictions", {
        ...target,
        bucket: choice.bucket,
      });
      set((old) => [p, ...old]);
    } catch (e) {
      fail(e.message);
      if (e.status === 409) retry();
    } finally {
      wait(false);
    }
  }
  const selected = choice?.key === key ? choice.bucket : null;
  return (
    <div className="picks">
      <section className="panel pad prediction">
        <Target aria-hidden="true" />
        <h2>{target ? "Predict over " + target.over : "Predictions closed"}</h2>
        <div className="options">
          {["0-5", "6-10", "11+"].map((bucket) => (
            <button
              key={bucket}
              className="bucket"
              aria-pressed={(pick?.bucket ?? selected) === bucket}
              disabled={!live || !!pick || !target || pending}
              onClick={() => {
                select({ key, bucket });
                fail("");
              }}
            >
              <span>{bucket}</span>
              <small aria-hidden="true">runs</small>
            </button>
          ))}
        </div>
        <button
          className="primary w-full"
          disabled={
            !live || !target || pending || !!pick || (!!user && !selected)
          }
          onClick={submit}
        >
          {pick ? <Check /> : !user && <LockKeyhole />}
          {pick
            ? "Prediction locked"
            : user
              ? "Submit prediction"
              : "Sign in to predict"}
        </button>
        <p className="rewards" role="status">
          {!target ? (
            card.match.result ? (
              "Picks reopen before the next match."
            ) : (
              "No more overs to predict this innings."
            )
          ) : last ? (
            "Over " +
            last.over +
            " · " +
            last.bucket +
            " runs · +" +
            last.points +
            " pts"
          ) : (
            <>
              Exact <strong>+10 pts</strong> · Adjacent <strong>+3 pts</strong>
            </>
          )}
        </p>
        {error && <p role="alert">{error}</p>}
      </section>
      {expanded && (
        <section className="history panel pad">
          <h2>
            <History />
            My predictions
          </h2>
          <p className="muted mt-3">
            Match {card.match.cycle} · One pick per over. Entries close at the
            first delivery attempt.
          </p>
          {!history.length && (
            <p className="empty">
              {user
                ? "Your first pick will appear here."
                : "Sign in to see your picks and points."}
            </p>
          )}
          {history.map((p) => (
            <div key={p.innings + "/" + p.over} className="row">
              <span>
                Innings {p.innings} · Over {p.over}
              </span>
              <strong>{p.bucket} runs</strong>
              <b className="accent ml-auto">
                {p.status === "SCORED"
                  ? "+" + p.points + " pts"
                  : p.status === "VOID"
                    ? "Void"
                    : "Pending"}
              </b>
            </div>
          ))}
        </section>
      )}
    </div>
  );
}
export function Standings({ board, user }) {
  return (
    <section className="panel pad standings">
      <h2>
        <Trophy />
        Leaderboard
      </h2>
      {!board ? (
        <p>Loading rankings…</p>
      ) : (
        <>
          <p className="my-4 muted">Match {board.cycle} · Prediction points</p>
          {!board.entries.length && (
            <p className="empty">
              <Medal /> No scores yet. Predict an over to join.
            </p>
          )}
          {board.entries.map((p) => (
            <div
              className={"row" + (user?.id === p.userId ? " mine" : "")}
              key={p.userId}
            >
              <b className="rank" data-rank={p.rank}>
                #{p.rank}
              </b>
              <span className="grow">
                {p.name}
                {user?.id === p.userId ? " (you)" : ""}
              </span>
              <strong>{p.points} pts</strong>
            </div>
          ))}
        </>
      )}
    </section>
  );
}
