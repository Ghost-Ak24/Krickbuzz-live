import { useState, useEffect } from "react";
import { Crosshair, Trophy } from "lucide-react";
export function Picks({ card, request, user, live, settlement, open, retry }) {
  const [picks, set] = useState([]);
  const [pending, wait] = useState(false);
  const [error, fail] = useState("");
  const [choice, select] = useState(null);
  const target = card.eligible;
  const key = target && [target.cycle, target.innings, target.over].join("/");
  const pick = picks.find(
    (p) => [p.cycle, p.innings, p.over].join("/") === key,
  );
  const last = picks
    .filter((p) => p.cycle === card.match.cycle && p.status === "SCORED")
    .sort((a, b) => b.innings - a.innings || b.over - a.over)[0];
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
    <section className="panel pad">
      <h2>
        <Crosshair />
        Predict the next over
      </h2>
      <p className="mt-3 muted">
        {target ? (
          <>
            How many runs in <strong>over {target.over}</strong>? Picks close on
            the first delivery.
          </>
        ) : card.match.result ? (
          "Picks reopen before the next match."
        ) : (
          "Picks open at the end of this over."
        )}
      </p>
      <div className="grid grid-cols-3 gap-2 my-4">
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
            {bucket}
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
        {pick
          ? "Prediction locked"
          : user
            ? "Submit prediction"
            : "Sign in to predict"}
      </button>
      <p className="text-center text-xs muted mt-3" role="status">
        {last
          ? "Over " +
            last.over +
            " · " +
            last.bucket +
            " runs · +" +
            last.points +
            " pts"
          : "Exact +10 pts · Adjacent +3 pts"}
      </p>
      {error && <p role="alert">{error}</p>}
    </section>
  );
}
export function Standings({ board, user }) {
  return (
    <section className="panel pad">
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
            <p>No scores yet. Predict an over to join.</p>
          )}
          {board.entries.map((p) => (
            <div className="row" key={p.userId}>
              <b className="accent">#{p.rank}</b>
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
