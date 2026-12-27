// Dedicated disposable database and MOCK API on port 9198 with JWT_TTL_SECONDS=30.
import { chromium } from "@playwright/test";
import { preview } from "vite";
import { randomUUID, X509Certificate, createHash } from "node:crypto";
import { readFileSync } from "node:fs";
import assert from "node:assert/strict";

const rehearsal = process.env.API_ORIGIN === "https://localhost:25443";
assert.ok(rehearsal || process.env.API_ORIGIN === "http://127.0.0.1:9198");
const args = [];
if (rehearsal) {
  const cert = new X509Certificate(
    readFileSync("../.tools/release-localhost.crt"),
  );
  const spki = cert.publicKey.export({ type: "spki", format: "der" });
  args.push(
    "--ignore-certificate-errors-spki-list=" +
      createHash("sha256").update(spki).digest("base64"),
  );
  const health = await fetch(process.env.API_ORIGIN + "/api/health");
  assert.equal(health.status, 200);
  assert.match(health.headers.get("cache-control"), /no-store/);
  for (const path of ["/api/ready", "/actuator/health"]) {
    assert.equal((await fetch(process.env.API_ORIGIN + path)).status, 404);
  }
}
const server = await preview({
  build: { outDir: process.env.SESSION_BUILD || "dist" },
  preview: { host: "localhost", port: 5198, strictPort: true },
});
const profile = "../.tools/session-" + randomUUID();
const email = randomUUID() + "@example.org";
let context;
async function launch() {
  context = await chromium.launchPersistentContext(profile, {
    channel: "chrome",
    args,
  });
  const page = context.pages()[0];
  page.setDefaultTimeout(6000);
  const socket = rehearsal && page.waitForEvent("websocket");
  await page.goto("http://localhost:5198");
  if (rehearsal) {
    assert.equal(new URL((await socket).url()).origin, "wss://localhost:25443");
  }
  await page.locator(".badge").waitFor();
  return page;
}
try {
  let p = await launch();
  const button = (name) => p.getByRole("button", { name, exact: true });
  async function authenticate(create) {
    await button("Sign in").click();
    if (create) {
      await button("New fan? Create account").click();
      await p.getByLabel("Display name").fill("Tester");
    }
    await p.getByLabel("Email").fill(email);
    await p.getByLabel("Password").fill("fixture-password");
    const response = p.waitForResponse((r) =>
      r.url().endsWith(create ? "/signup" : "/login"),
    );
    await p
      .getByRole("dialog")
      .getByRole("button", {
        name: create ? "Create account" : "Sign in",
        exact: true,
      })
      .click();
    const body = await (await response).json();
    assert.equal("token" in body, false);
    await button("Tester").waitFor();
    const cookie = (await context.cookies()).find(
      (c) => c.name === "krikbuzz_session",
    );
    assert.ok(
      cookie?.httpOnly && cookie.secure && cookie.expires > Date.now() / 1000,
    );
    return cookie.expires;
  }
  await authenticate(true);
  if (rehearsal) {
    const status = await p.evaluate(async () => {
      const result = await fetch("/api/matches/demo/predictions/me", {
        headers: { "X-Krikbuzz-Session": "1" },
      });
      return result.status;
    });
    assert.equal(status, 200);
    const cursor = await p.evaluate(
      () => JSON.parse(localStorage.getItem("demo.v1")).card.asOfSeq,
    );
    await p.waitForFunction(
      (seq) => JSON.parse(localStorage.getItem("demo.v1")).card.asOfSeq > seq,
      cursor,
      { timeout: 22000 },
    );
    console.log(
      "HTTPS health, private routes, WSS delivery and protected API passed",
    );
  }
  await p.reload();
  await button("Tester").waitFor();
  await context.close();
  p = await launch();
  await button("Tester").waitFor();
  console.log("Signup, HttpOnly cookie, refresh and Chrome restart passed");
  await button("Tester").click();
  await button("Sign out").click();
  await button("Sign in").waitFor();
  assert.equal(
    (await context.cookies()).some((c) => c.name === "krikbuzz_session"),
    false,
  );
  await p.reload();
  await p.locator(".badge").waitFor();
  await button("Sign in").waitFor();
  console.log("Logout and reload passed");
  const expires = await authenticate(false);
  assert.ok(expires - Date.now() / 1000 <= 31);
  await p.reload();
  await button("Tester").waitFor();
  await new Promise((resolve) =>
    setTimeout(resolve, Math.max(0, expires * 1000 - Date.now() + 1200)),
  );
  const restored = p.waitForResponse((r) => r.url().endsWith("/auth/session"));
  await p.reload();
  assert.equal((await restored).status(), 401);
  await button("Sign in").waitFor();
  console.log("Login, restore and expiry passed");
} finally {
  await context?.close();
  await server.close();
}
