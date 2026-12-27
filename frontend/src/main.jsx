import { Fragment, useState, useRef, useEffect } from "react";
import { createRoot } from "react-dom/client";
import {
  Bell,
  X,
  Sparkles,
  LayoutDashboard,
  TableProperties,
  ArrowUpRight,
  Moon,
  Sun,
  Crosshair,
  MessagesSquare,
  Trophy,
  UserRound,
  WifiOff,
  Download,
} from "lucide-react";
import { api } from "./api";
import { useMatch } from "./feed/useMatch";
import { Hero, Feed, InningsBreak } from "./scoreboard/Score";
import { Account } from "./session/Account";
import { Picks, Standings } from "./predictions/Picks";
import { Chat } from "./chat/Chat";
import { Ask } from "./ask/Ask";
import { Alerts } from "./notifications/Alerts";
import "@fontsource/barlow-condensed/latin-700.css";
import "./style.css";
if (import.meta.env.PROD && "serviceWorker" in navigator)
  navigator.serviceWorker.register("/sw.js");
const destinations = [
  ["match", "Match Centre", LayoutDashboard, "Match"],
  ["stats", "Scorecard", TableProperties, "Scores"],
  ["predictions", "Predictions", Crosshair, "Predict"],
  ["ranking", "Leaderboard", Trophy, "Ranks"],
  ["chat", "Fan chat", MessagesSquare, "Chat"],
];
const modalIcons = {
  Account: UserRound,
  "Wicket alerts": Bell,
  "Ask the Match": Sparkles,
};
function Modal({ title, close, children }) {
  const dialog = useRef();
  const Icon = modalIcons[title];
  useEffect(() => {
    dialog.current.showModal();
  }, []);
  return (
    <dialog
      ref={dialog}
      aria-labelledby="title"
      onClose={close}
      onClick={(e) => {
        if (e.target === dialog.current) dialog.current.close();
      }}
    >
      <div className="pad">
        <div className="flex justify-between items-center mb-5">
          <h2 id="title">
            <Icon />
            {title}
          </h2>
          <button aria-label="Close" onClick={() => dialog.current.close()}>
            <X />
          </button>
        </div>
        {children}
      </div>
    </dialog>
  );
}
function App() {
  const [dark, setDark] = useState(() => {
    try {
      return localStorage.getItem("krikbuzz.theme") === "dark";
    } catch {
      return false;
    }
  });
  useEffect(() => {
    const theme = dark ? "dark" : "light";
    document.documentElement.dataset.theme = theme;
    document.querySelector('meta[name="theme-color"]').content = dark
      ? "#121421"
      : "#f6f7fb";
    try {
      localStorage.setItem("krikbuzz.theme", theme);
    } catch {
      /* session only */
    }
  }, [dark]);
  const feed = useMatch();
  const { live, card, status, errors, retry } = feed;
  const active = useRef(null);
  const revision = useRef(0);
  const [session, set] = useState(null),
    [modal, open] = useState(null),
    [view, setView] = useState("match"),
    [expired, expire] = useState(false),
    [install, prompt] = useState(null);
  useEffect(() => {
    function capture(e) {
      e.preventDefault();
      prompt(e);
    }
    window.addEventListener("beforeinstallprompt", capture);
    return () => window.removeEventListener("beforeinstallprompt", capture);
  }, []);
  useEffect(() => {
    async function restore() {
      const attempt = ++revision.current;
      try {
        const restored = await api("auth/session", { session: true });
        if (
          attempt !== revision.current ||
          restored.user.id === active.current?.user.id
        )
          return;
        account(restored);
      } catch (error) {
        if (
          attempt === revision.current &&
          error.status === 401 &&
          active.current
        ) {
          account(null);
          expire(true);
        }
      }
    }
    restore();
    window.addEventListener("focus", restore);
    window.addEventListener("online", restore);
    return () => {
      revision.current++;
      window.removeEventListener("focus", restore);
      window.removeEventListener("online", restore);
    };
  }, []);
  function account(s) {
    revision.current++;
    active.current = s;
    set(s);
    expire(false);
    open(null);
  }
  async function request(path, body, method) {
    try {
      return await api(path, { body, method, session: true });
    } catch (e) {
      if (e.status === 401 && active.current === session) {
        account(null);
        expire(true);
      }
      throw e;
    }
  }
  const user = session?.user;
  const actions = { open, request, user, live };
  function navigate(next) {
    setView(next);
    window.scrollTo({ top: 0 });
  }
  return (
    <>
      <header className="rail">
        <button
          className="logo"
          aria-label="Krikbuzz home"
          onClick={() => navigate("match")}
        >
          <svg viewBox="0 0 42 40" aria-hidden="true">
            <path
              fill="currentColor"
              d="M8 4h10l-3 14L29 4h12L23 21l11 15H21l-8-12-3 12H1z"
            />
            <path fill="#a2dc34" d="M31 3h10l-7 7H24z" />
          </svg>
          Krikbuzz<span>Live</span>
        </button>
        <nav aria-label="Match features">
          {destinations.map(([key, label, Icon, short]) => (
            <Fragment key={key}>
              {key === "match" && <span className="rail-label">Match</span>}
              {key === "predictions" && (
                <span className="rail-label">Fan zone</span>
              )}
              <button
                aria-label={label}
                aria-pressed={view === key}
                onClick={() => navigate(key)}
              >
                <Icon />
                <span>{label}</span>
                <small>{short}</small>
              </button>
            </Fragment>
          ))}
        </nav>
        <button
          className="ask-button"
          aria-label="Ask the Match"
          onClick={() => open("Ask the Match")}
        >
          <Sparkles /> <span>Ask the Match</span>
          <ArrowUpRight />
          <small>Explore player stats, scores and projections with AI.</small>
        </button>
      </header>
      <main className="wrap">
        <div className="topbar">
          <h1>{destinations.find(([key]) => key === view)[1]}</h1>
          <div className="actions">
            <button
              className="ask-mobile"
              aria-label="Ask the Match"
              onClick={() => open("Ask the Match")}
            >
              <Sparkles />
            </button>
            <button
              aria-label={dark ? "Use light mode" : "Use dark mode"}
              onClick={() => setDark(!dark)}
            >
              {dark ? <Sun /> : <Moon />}
            </button>
            {install && (
              <button
                aria-label="Install app"
                onClick={() => {
                  install.prompt();
                  prompt(null);
                }}
              >
                <Download />
              </button>
            )}
            <button
              aria-label="Wicket alerts"
              onClick={() => open("Wicket alerts")}
            >
              <Bell />
            </button>
            <button className="primary profile" onClick={() => open("Account")}>
              <UserRound />
              <span className="truncate max-w-24">
                {user?.name || "Sign in"}
              </span>
            </button>
          </div>
        </div>
        {expired && <p role="alert">Session expired. Sign in again.</p>}
        {(!live || Object.values(errors).some(Boolean)) && (
          <div role="status" className="notice">
            <WifiOff />
            {status} {Object.values(errors).filter(Boolean).join(" ")}{" "}
            {!live &&
              card &&
              " · Saved " + new Date(feed.saved).toLocaleString()}
            <button onClick={retry}>Retry</button>
          </div>
        )}
        {!card ? (
          <p className="pad">
            {status === "Connecting"
              ? "Loading scorecard…"
              : "Waiting for a connection to the match."}
          </p>
        ) : (
          <>
            <Hero card={card} live={live} compact={view !== "match"} />
            <InningsBreak card={card} live={live} />
            <div className={"columns " + view}>
              <div key={user?.id} className="participate">
                <Picks
                  {...actions}
                  expanded={view === "predictions"}
                  card={card}
                  settlement={feed.settlement}
                  retry={retry}
                />
                <Chat
                  {...actions}
                  expanded={view === "chat"}
                  hidden={view === "predictions"}
                  messages={feed.messages}
                  acceptMessage={feed.acceptMessage}
                />
              </div>
              {(view === "match" || view === "stats") && (
                <Feed
                  card={card}
                  stats={view === "stats"}
                  fallback={feed.commentaryState?.fallback}
                />
              )}
              {(view === "ranking" ||
                view === "predictions" ||
                view === "chat") && (
                <Standings board={feed.board} user={user} />
              )}
            </div>
          </>
        )}
      </main>
      {modal && (
        <Modal key={modal} title={modal} close={() => open(null)}>
          {modal === "Account" ? (
            <Account
              live={live}
              user={user}
              login={account}
              logout={() => account(null)}
            />
          ) : modal === "Wicket alerts" ? (
            <Alerts {...actions} />
          ) : (
            <Ask {...actions} />
          )}
        </Modal>
      )}
    </>
  );
}
createRoot(document.getElementById("root")).render(<App />);
