import { useState } from "react";
import { api } from "../api";
export function Account({ live, user, login, logout }) {
  const [signup, toggle] = useState(false);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  if (user)
    return (
      <>
        <p>Signed in as {user.name}</p>
        <button
          className="primary"
          disabled={busy}
          onClick={async () => {
            setBusy(true);
            setError("");
            try {
              await api("auth/logout", { session: true, method: "POST" });
              logout();
            } catch (e) {
              setError(e.message);
            } finally {
              setBusy(false);
            }
          }}
        >
          Sign out
        </button>
        {error && <p role="alert">{error}</p>}
      </>
    );
  async function submit(e) {
    e.preventDefault();
    const body = Object.fromEntries(new FormData(e.currentTarget));
    if (new TextEncoder().encode(body.password).length > 72)
      return setError("Use a password up to 72 bytes.");
    setBusy(true);
    setError("");
    try {
      login(
        await api(signup ? "auth/signup" : "auth/login", {
          body,
          session: true,
        }),
      );
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <form onSubmit={submit} className="grid gap-4">
      {signup && (
        <label>
          Display name
          <input name="name" maxLength="60" required autoComplete="nickname" />
        </label>
      )}
      <label>
        Email
        <input
          type="email"
          name="email"
          required
          maxLength="254"
          autoComplete="email"
        />
      </label>
      <label>
        Password
        <input
          name="password"
          type="password"
          required
          minLength="10"
          placeholder="At least 10 characters"
          autoComplete={signup ? "new-password" : "current-password"}
        />
      </label>
      {error && <p role="alert">{error}</p>}
      <button className="primary" disabled={busy || (!signup && !live)}>
        {signup ? "Create account" : "Sign in"}
      </button>
      <button
        type="button"
        disabled={busy}
        onClick={() => {
          toggle(!signup);
          setError("");
        }}
      >
        {signup ? "Already registered? Sign in" : "New fan? Create account"}
      </button>
    </form>
  );
}
