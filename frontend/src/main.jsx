import { useState, useRef, useEffect } from "react";
import { createRoot } from "react-dom/client";
import {
  Bell,
  X,
  Sparkles,
  Radio,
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
function Modal({ title, close, children }) {
  const dialog = useRef();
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
          <h2 id="title">{title}</h2>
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
  const feed = useMatch();
  const { live, card, status, errors, retry } = feed;
  const active = useRef(null);
  const [session, set] = useState(null),
    [modal, open] = useState(null),
    [ranking, rank] = useState(false),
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
  function account(s) {
    active.current = s;
    set(s);
    expire(false);
    open(null);
  }
  async function request(path, body, method) {
    try {
      return await api(path, { body, method, token: session?.token });
    } catch (e) {
      if (e.status === 401 && active.current === session) {
        active.current = null;
        set(null);
        expire(true);
        open(null);
      }
      throw e;
    }
  }
  const user = session?.user;
  const actions = { open, request, user, live };
  return (
    <>
      <header>
        <div className="wrap">
          <button
            className="logo"
            aria-label="Krikbuzz home"
            onClick={() => rank(false)}
          >
            <img src="/192.png" alt="" />
            Krikbuzz<span>Live</span>
          </button>
          <nav>
            <button aria-pressed={!ranking} onClick={() => rank(false)}>
              <Radio />
              Match Centre
            </button>
            <button aria-pressed={ranking} onClick={() => rank(true)}>
              <Trophy />
              Leaderboard
            </button>
            <button onClick={() => open("Ask the Match")}>
              <Sparkles />
              Ask the Match
            </button>
          </nav>
          <div className="flex items-center gap-3 ml-auto">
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
            <button className="primary" onClick={() => open("Account")}>
              <UserRound />
              <span className="truncate max-w-24">
                {user?.name || "Sign in"}
              </span>
            </button>
          </div>
        </div>
      </header>
      <main className="wrap">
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
            <Hero card={card} live={live} />
            <InningsBreak card={card} live={live} />
            <div className="columns">
              {ranking ? (
                <Standings board={feed.board} user={user} />
              ) : (
                <Feed card={card} fallback={feed.commentaryState?.fallback} />
              )}
              <aside key={user?.id}>
                <Picks
                  {...actions}
                  card={card}
                  settlement={feed.settlement}
                  retry={retry}
                />
                <Chat
                  {...actions}
                  messages={feed.messages}
                  acceptMessage={feed.acceptMessage}
                />
              </aside>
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
