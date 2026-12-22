self.addEventListener("install", (e) =>
  e.waitUntil(caches.open(cacheName).then((c) => c.addAll(shell))),
);
self.addEventListener("activate", (e) =>
  e.waitUntil(
    (async () => {
      for (const k of await caches.keys())
        if (k.startsWith("krikbuzz-") && k !== cacheName)
          await caches.delete(k);
      await self.clients.claim();
    })(),
  ),
);
self.addEventListener("fetch", (e) => {
  const url = new URL(e.request.url);
  if (
    url.origin === location.origin &&
    e.request.method === "GET" &&
    shell.includes(url.pathname) &&
    !e.request.headers.has("Authorization")
  ) {
    e.respondWith(
      caches
        .open(cacheName)
        .then(async (c) => (await c.match(url.pathname)) || fetch(e.request)),
    );
  }
});
// Collapse concurrent retries. Chrome also replaces the tag across worker restarts.
const recentWickets = new Set();
self.addEventListener("push", (e) => {
  const data = e.data?.json();
  if (
    data?.type !== "wicket" ||
    data.matchId !== "demo" ||
    !Number.isSafeInteger(data.seq)
  )
    return;
  const tag = "demo-" + data.seq;
  if (recentWickets.has(tag)) return;
  recentWickets.add(tag);
  if (recentWickets.size > 64)
    recentWickets.delete(recentWickets.values().next().value);
  e.waitUntil(
    self.registration
      .showNotification("Wicket!", {
        tag,
        body: data.body,
        icon: "/192.png",
        renotify: false,
      })
      .catch((error) => {
        recentWickets.delete(tag);
        throw error;
      }),
  );
});
self.addEventListener("notificationclick", (e) => {
  e.notification.close();
  e.waitUntil(self.clients.openWindow("/"));
});
