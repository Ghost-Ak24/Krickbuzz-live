import { test } from "node:test";
import assert from "node:assert/strict";
import { matchSocketUrl } from "../src/feed/socketUrl.js";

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
