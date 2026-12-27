export function matchSocketUrl(cursor, page, backend) {
  const url = new URL("/ws", backend || page);
  if (backend && (url.protocol !== "https:" || url.origin !== backend)) {
    throw new Error("Invalid public backend origin");
  }
  url.protocol = url.protocol === "https:" ? "wss:" : "ws:";
  url.search = new URLSearchParams({ matchId: "demo", since: cursor });
  return url;
}
