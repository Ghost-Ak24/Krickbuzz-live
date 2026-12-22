import { useState, useEffect } from "react";
export function Alerts({ user, open, request, live }) {
  const key = "wicket." + user?.id;
  const [id, set] = useState(() => localStorage.getItem(key));
  const [message, report] = useState(""),
    [busy, wait] = useState(false);
  const supported =
    "serviceWorker" in navigator &&
    "PushManager" in window &&
    "Notification" in window;
  useEffect(() => {
    if (supported && id)
      navigator.serviceWorker.ready
        .then((reg) => reg.pushManager.getSubscription())
        .then((sub) => {
          if (!sub)
            report("Subscription expired. Remove it and enable alerts again.");
        });
  }, [id]);
  async function change() {
    if (!user) return open("Account");
    wait(true);
    report("");
    try {
      if (!id && (await Notification.requestPermission()) !== "granted")
        return report("Notifications blocked. Check browser permissions.");
      const reg = await navigator.serviceWorker.getRegistration();
      if (!reg?.active)
        throw Error(
          "Alerts require the installed service worker. Use the production build.",
        );
      const manager = reg.pushManager;
      const existing = await manager.getSubscription();
      if (id) {
        try {
          await request("push/" + id, undefined, "DELETE");
        } catch (e) {
          if (e.status !== 404) throw e;
        }
        await existing?.unsubscribe();
        localStorage.removeItem(key);
        set(null);
        report("Alerts disabled.");
      } else {
        const { publicKey } = await request("push/key");
        const sub =
          existing ||
          (await manager.subscribe({
            userVisibleOnly: true,
            applicationServerKey: publicKey,
          }));
        try {
          const { endpoint, keys } = sub.toJSON();
          const result = await request("push", { endpoint, keys });
          localStorage.setItem(key, result.id);
          set(result.id);
          report("Alerts enabled.");
        } catch (e) {
          if (!existing) await sub.unsubscribe();
          throw e;
        }
      }
    } catch (e) {
      report(
        e.status === 503
          ? "Wicket alerts are unavailable on this server."
          : e.message,
      );
    } finally {
      wait(false);
    }
  }
  return (
    <div className="grid gap-4">
      <p>
        {supported
          ? "Get a notification for every wicket, even with the tab closed."
          : "Push notifications are unavailable in this browser."}
      </p>
      <button
        disabled={!supported || !live || busy}
        className="primary"
        onClick={change}
      >
        {!user ? "Sign in for alerts" : id ? "Disable alerts" : "Enable alerts"}
      </button>
      <p role="status">{message}</p>
    </div>
  );
}
