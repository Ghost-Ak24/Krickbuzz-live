import { useEffect, useState, useRef } from "react";
import { api } from "../api";
import { cached, combine, merge, nextCursor, commentaryStatus } from "./state";

export function useMatch() {
  const resume = useRef();
  const [snapshot, setSnapshot] = useState(cached);
  const [status, setStatus] = useState("Connecting");
  const [messages, setMessages] = useState([]);
  const [board, setBoard] = useState(null);
  const [errors, setErrors] = useState({});
  const [revision, reload] = useState(0);
  const [settlement, settle] = useState(0);
  const retry = () => {
    setStatus("Connecting");
    reload((v) => v + 1);
  };
  useEffect(() => {
    let stopped = false,
      ws,
      cursor = resume.current,
      timer,
      watchdog,
      attempt = 0,
      ready = false,
      lastSeen,
      boardRequest = 0,
      version = 0;
    const lines = new Map();
    function error(key, message) {
      if (!stopped) setErrors((prev) => ({ ...prev, [key]: message }));
    }
    function standings() {
      const id = ++boardRequest;
      api("leaderboard")
        .then((data) => {
          if (!stopped && id === boardRequest) {
            setBoard(data);
            error("board", null);
          }
        })
        .catch((e) => {
          if (id === boardRequest) error("board", e.message);
        });
      settle((v) => v + 1);
    }
    function secondary() {
      standings();
      api("chat")
        .then(({ messages }) => {
          if (!stopped) {
            setMessages((prev) => merge(prev, messages));
            error("chat", null);
          }
        })
        .catch((e) => error("chat", e.message));
    }
    function publish(data) {
      const card = combine(data, lines);
      const previous = cached();
      const prior =
        previous?.card?.asOfSeq <= card.asOfSeq
          ? previous.commentaryState
          : null;
      const next = {
        card,
        saved: Date.now(),
        commentaryState: commentaryStatus(prior, card.recent),
      };
      setSnapshot(next);
      try {
        localStorage.setItem("demo.v1", JSON.stringify(next));
      } catch {
        /* storage unavailable */
      }
    }
    async function refresh(initial = false) {
      const id = ++version;
      try {
        const data = await api("scorecard");
        if (stopped || id !== version) return;
        if (initial) cursor = data.asOfSeq;
        // A faster HTTP read must never skip deliveries still in transit.
        if (data.asOfSeq === cursor) {
          publish(data);
          error("score", null);
        }
      } catch (e) {
        if (id === version) {
          error("score", e.message);
          if (initial) {
            cursor = undefined;
            schedule();
          }
        }
      }
    }
    function processFrame(f) {
      switch (f.type) {
        case "ball": {
          const next = nextCursor(cursor, f.seq);
          if (next === cursor) return;
          cursor = next;
          for (const seq of lines.keys())
            if (seq < cursor - 12) lines.delete(seq);
          if (ready) {
            setSnapshot((prev) => {
              const c = prev.card;
              if (c.match.cycle !== f.cycle || c.match.innings !== f.innings)
                return prev;
              const recent = merge(c.recent, [f], "seq", 12);
              const innings = c.innings.map((i) =>
                i.innings === f.innings
                  ? {
                      ...i,
                      runs: f.runsAfter,
                      wickets: f.wicketsAfter,
                      legalBalls: f.legalAfter,
                      overs:
                        Math.floor(f.legalAfter / 6) + "." + (f.legalAfter % 6),
                      runRate: f.legalAfter
                        ? (f.runsAfter * 6) / f.legalAfter
                        : null,
                      extras: i.extras + f.extraRuns,
                    }
                  : i,
              );
              return {
                ...prev,
                card: {
                  ...c,
                  innings,
                  recent,
                  eligible:
                    f.inningsEnded || c.eligible?.over === f.over
                      ? null
                      : c.eligible,
                },
              };
            });
            refresh();
          }
          break;
        }
        case "ready":
          if (f.throughSeq !== cursor) throw Error("Watermark mismatch");
          ready = true;
          attempt = 0;
          setStatus("Live");
          refresh();
          secondary();
          break;
        case "commentary":
          if (f.seq >= cursor - 12 && f.seq <= cursor) {
            lines.set(f.seq, f);
            const copy = new Map(lines);
            setSnapshot(
              (s) =>
                s && {
                  ...s,
                  card: combine(s.card, copy),
                  commentaryState: commentaryStatus(s.commentaryState, [
                    { seq: f.seq, commentary: f },
                  ]),
                },
            );
          }
          break;
        case "chat":
          setMessages((prev) => merge(prev, [f.message]));
          break;
        case "leaderboard":
        case "cycleStart":
          standings();
          refresh();
          break;
        case "summary":
        case "inningsEnd":
        case "cycleEnd":
          refresh();
          break;
      }
    }
    function schedule() {
      if (stopped) return;
      ready = false;
      clearInterval(watchdog);
      clearTimeout(timer);
      setStatus(navigator.onLine ? "Reconnecting" : "Offline");
      if (navigator.onLine)
        timer = setTimeout(
          connect,
          Math.min(15000, 500 * 2 ** attempt++ * (1 + Math.random())),
        );
    }
    async function connect() {
      if (stopped || !navigator.onLine) return schedule();
      if (cursor === undefined) await refresh(true);
      if (stopped || cursor === undefined || !navigator.onLine || ws) return;
      const url = new URL("/ws", location.href);
      url.protocol = location.protocol === "https:" ? "wss:" : "ws:";
      url.search = new URLSearchParams({ matchId: "demo", since: cursor });
      const socket = (ws = new WebSocket(url));
      lastSeen = Date.now();
      // Browsers reply to protocol pings automatically. Detect silent stalls too.
      watchdog = setInterval(() => {
        if (Date.now() - lastSeen > 45000) socket.close();
      }, 5000);
      socket.onmessage = (e) => {
        if (stopped || ws !== socket || socket.readyState !== 1) return;
        lastSeen = Date.now();
        try {
          processFrame(JSON.parse(e.data));
        } catch {
          socket.close();
        }
      };
      socket.onclose = (e) => {
        if (ws !== socket || stopped) return;
        ws = null;
        if (e.code === 1008) {
          cursor = undefined;
          lines.clear();
        }
        schedule();
      };
    }
    function offline() {
      version++;
      ws?.close();
      setSnapshot((prev) => cached() ?? prev);
      schedule();
    }
    function online() {
      clearTimeout(timer);
      if (!ws) connect();
    }
    window.addEventListener("offline", offline);
    window.addEventListener("online", online);
    connect();
    return () => {
      resume.current = cursor;
      stopped = true;
      clearTimeout(timer);
      clearInterval(watchdog);
      ws?.close();
      window.removeEventListener("offline", offline);
      window.removeEventListener("online", online);
    };
  }, [revision]);
  return {
    ...snapshot,
    status,
    live: status === "Live" && !errors.score,
    board,
    messages,
    acceptMessage: (message) => setMessages((prev) => merge(prev, [message])),
    errors,
    retry,
    settlement,
  };
}
