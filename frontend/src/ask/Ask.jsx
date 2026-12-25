import { useEffect, useState, useRef } from "react";
import { Mic, Sparkles } from "lucide-react";
export function Ask({ request, live, user, open }) {
  const Speech = window.SpeechRecognition || window.webkitSpeechRecognition;
  const [question, set] = useState(""),
    [answer, show] = useState(null),
    [error, fail] = useState(""),
    [busy, wait] = useState(false),
    [listening, listen] = useState(false);
  const rec = useRef(null);
  useEffect(() => () => rec.current?.abort(), []);
  function voice() {
    if (listening) return rec.current.stop();
    fail("");
    try {
      const r = (rec.current = new Speech());
      r.lang = "en-IN";
      r.onresult = (e) => set(e.results[0][0].transcript.slice(0, 300));
      r.onerror = () => {
        fail("Voice unavailable. Type your question instead.");
        listen(false);
      };
      r.onend = () => listen(false);
      listen(true);
      r.start();
    } catch {
      fail("Voice unavailable. Type your question instead.");
      listen(false);
    }
  }
  async function submit(e) {
    e.preventDefault();
    if (!user) return open("Account");
    wait(true);
    fail("");
    show(null);
    try {
      show(await request("ask", { question: question.trim() }));
    } catch (e) {
      fail(e.message);
    } finally {
      wait(false);
    }
  }
  return (
    <form className="grid gap-4" onSubmit={submit}>
      <p className="muted">
        Ask about this match using verified scorecard data.
      </p>
      <div className="grid gap-2">
        {[
          "What is the current run rate?",
          "How much did Rohit Sharma score?",
          "How many runs can they score at this rate?",
        ].map((example) => (
          <button
            key={example}
            type="button"
            className="secondary"
            disabled={busy}
            onClick={() => {
              set(example);
              show(null);
              fail("");
            }}
          >
            {example}
          </button>
        ))}
      </div>
      <div className="flex gap-2">
        <input
          aria-label="Question"
          placeholder="Ask a question…"
          value={question}
          maxLength="300"
          onChange={(e) => set(e.target.value)}
          readOnly={busy}
        />
        {Speech && (
          <button
            className="secondary"
            type="button"
            aria-pressed={listening}
            aria-label="Voice question"
            onClick={voice}
            disabled={!live || busy}
          >
            <Mic />
          </button>
        )}
      </div>
      <small>
        {!Speech
          ? "Voice unavailable. You can type above."
          : listening
            ? "Listening…"
            : "Voice input may use your browser’s speech service. Edit before sending."}
      </small>
      <button
        className="primary"
        disabled={!live || busy || listening || (!!user && !question.trim())}
      >
        <Sparkles />
        {user ? "Ask" : "Sign in to ask"}
      </button>
      {error && <p role="alert">{error}</p>}
      <div role="status">
        {busy
          ? "Checking the scorecard…"
          : answer && (
              <>
                <p>{answer.answer}</p>
                {answer.asOfSeq != null && (
                  <small>As of delivery #{answer.asOfSeq}</small>
                )}
              </>
            )}
      </div>
    </form>
  );
}
