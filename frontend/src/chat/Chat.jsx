import { useState, useRef, useEffect } from "react";
import { MessagesSquare, Send } from "lucide-react";
export function Chat({
  messages,
  live,
  user,
  request,
  open,
  acceptMessage,
  expanded,
  hidden,
}) {
  const [text, set] = useState(""),
    [error, fail] = useState(""),
    [busy, wait] = useState(false);
  const log = useRef();
  const follow = useRef(true);
  useEffect(() => {
    if (follow.current) log.current.scrollTop = log.current.scrollHeight;
  }, [messages, hidden, expanded]);
  async function send(e) {
    e.preventDefault();
    wait(true);
    fail("");
    try {
      const message = await request("chat", { text: text.trim() });
      acceptMessage(message);
      set("");
      follow.current = true;
      if (log.current) log.current.scrollTop = log.current.scrollHeight;
    } catch (e) {
      fail(e.message);
    } finally {
      wait(false);
    }
  }
  return (
    <section
      className={"panel pad room" + (expanded ? " expanded" : "")}
      hidden={hidden}
    >
      <h2>
        <MessagesSquare />
        Fan chat
        {live && (
          <span className="room-status">
            <i />
            Live
          </span>
        )}
      </h2>
      <div
        className="chat"
        ref={log}
        tabIndex="0"
        role="log"
        aria-label="Fan messages"
        onScroll={({ currentTarget: t }) =>
          (follow.current = t.scrollHeight - t.scrollTop - t.clientHeight < 40)
        }
      >
        {!messages.length && (
          <p className="empty">No messages yet. Start the conversation!</p>
        )}
        {messages.map((m) => (
          <div key={m.id} className="message">
            <span
              className="avatar"
              data-color={m.name.codePointAt(0) % 4}
              aria-hidden="true"
            >
              {Array.from(m.name)[0]}
            </span>
            <p>
              <strong>{m.name}</strong> {m.text}
            </p>
          </div>
        ))}
      </div>
      {user ? (
        <form className="flex gap-2" onSubmit={send}>
          <input
            aria-label="Message"
            value={text}
            maxLength="500"
            placeholder="Share your thoughts…"
            readOnly={busy}
            onChange={(e) => set(e.target.value)}
          />
          <button
            aria-label="Send message"
            className="primary"
            disabled={!live || busy || !text.trim()}
          >
            <Send />
          </button>
        </form>
      ) : (
        <button className="secondary w-full" onClick={() => open("Account")}>
          Sign in to chat
        </button>
      )}
      {error && <p role="alert">{error}</p>}
    </section>
  );
}
