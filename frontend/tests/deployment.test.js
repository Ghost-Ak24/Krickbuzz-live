import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { matchSocketUrl } from "../src/feed/socketUrl.js";

test("Vercel forwards the complete API path to the HTTPS backend", () => {
  const config = JSON.parse(
    readFileSync(new URL("../vercel.json", import.meta.url), "utf8"),
  );
  const route = config.rewrites.find((r) => r.source === "/api/:path*");
  const origin = process.env.VITE_BACKEND_ORIGIN || new URL(route.destination).origin;
  assert.equal(new URL(origin).protocol, "https:");
  assert.equal(route.destination, origin + "/api/:path*");
  assert.equal(
    matchSocketUrl(0, "https://example.vercel.app", origin).host,
    new URL(route.destination).host,
  );
});

test("local Vite and production sockets keep the replay cursor", () => {
  const page = "http://localhost:5173/";
  assert.equal(
    matchSocketUrl(0, page).href,
    "ws://localhost:5173/ws?matchId=demo&since=0",
  );
  assert.equal(
    matchSocketUrl(123, "https://example.vercel.app", "https://api.example.org")
      .href,
    "wss://api.example.org/ws?matchId=demo&since=123",
  );
  for (const bad of [
    "http://example.org",
    "https://example.org/extra",
    "https://user@example.org",
  ]) {
    assert.throws(() => matchSocketUrl(1, page, bad));
  }
});
