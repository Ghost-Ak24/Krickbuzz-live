import { test, expect } from "@playwright/test";
import AxeBuilder from "@axe-core/playwright";
import { randomUUID } from "node:crypto";
const button = (p, name) => p.getByRole("button", { name, exact: true });
async function tab(p, target) {
  for (let n = 0; n < 45; n++) {
    if (await target.evaluate((el) => el === document.activeElement)) return;
    await p.keyboard.press("Tab");
  }
  throw Error("Control unreachable by Tab");
}
async function press(p, name) {
  await tab(p, button(p, name));
  await p.keyboard.press("Enter");
}
async function signup(p) {
  const email = randomUUID() + "@example.org";
  await press(p, "Sign in");
  await press(p, "New fan? Create account");
  for (const [label, value] of [
    ["Display name", "Tester"],
    ["Email", email],
    ["Password", "test-passphrase"],
  ]) {
    await tab(p, p.getByLabel(label, { exact: true }));
    await p.keyboard.type(value);
  }
  await press(p, "Create account");
  await expect(button(p, "Tester")).toBeVisible();
  return email;
}
const live = (p) => expect(p.locator(".badge")).toBeVisible({ timeout: 10000 });
test.beforeEach(async ({ page }) => {
  await page.goto("/");
  await live(page);
});
for (const width of [320, 390, 1280])
  test("layout and accessibility " + width, async ({ page: p }) => {
    await p.setViewportSize({ width, height: 850 });
    await p.evaluate(() => document.fonts.ready);
    const fits = () =>
      p.evaluate(() =>
        [
          document.documentElement,
          ...document.querySelectorAll(".team,.team span,article>span,.feed-heading"),
        ].every((el) => el.scrollWidth <= el.clientWidth + 1),
      );
    expect(await fits()).toBe(true);
    const { violations } = await new AxeBuilder({ page: p })
      .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
      .analyze();
    expect(violations.map((v) => [v.id, v.nodes[0].target])).toEqual([]);
    await button(p, "Scorecard").click();
    expect(await fits()).toBe(true);
  });
test("keyboard signup, prediction, chat, ask, standings, logout, login and expiry", async ({
  page: p,
}) => {
  const email = await signup(p);
  test.setTimeout(75000);
  // Pick during live play, before the current over has finished.
  await p.waitForFunction(
    () => {
      const c = JSON.parse(localStorage.getItem("demo.v1")).card;
      const side = c.innings.at(-1);
      return (
        c.eligible &&
        side.wickets < 9 &&
        (!side.target || side.target - side.runs > 36) &&
        c.recent.at(-1)?.attempt === 1 &&
        c.eligible.over === c.recent.at(-1).over + 1 &&
        Date.now() - Date.parse(c.recent.at(-1).occurredAt) < 3500
      );
    },
    {},
    { timeout: 40000 },
  );
  const pick = p.waitForResponse((r) => r.url().endsWith("/predictions"));
  await press(p, "6-10");
  await press(p, "Submit prediction");
  expect((await pick).status()).toBe(201);
  const msg = "Shot " + email.slice(0, 6);
  await tab(p, p.getByLabel("Message", { exact: true }));
  await p.keyboard.type(msg);
  await p.keyboard.press("Enter");
  await expect(p.getByRole("log")).toContainText(msg);
  await press(p, "Ask the Match");
  await expect(p.locator("dialog .secondary").filter({ hasText: "?" })).toHaveCount(0);
  await tab(p, p.getByLabel("Question", { exact: true }));
  await p.keyboard.type("Hello!");
  await p.keyboard.press("Enter");
  await expect(p.locator("dialog [role=status]")).toContainText("Hi!");
  await p.keyboard.press("Control+a");
  await tab(p, p.getByLabel("Question", { exact: true }));
  await p.keyboard.type("What is the score?");
  await p.keyboard.press("Enter");
  await expect(p.locator("dialog [role=status]")).toContainText(/\d+\/\d+/);
  await p.keyboard.press("Escape");
  await press(p, "Leaderboard");
  await expect(p.locator(".row")).toContainText(["Tester (you)"], {
    timeout: 20000,
  });
  await press(p, "Tester");
  await press(p, "Sign out");
  await press(p, "Sign in");
  await p.getByLabel("Email").fill(email);
  await p.getByLabel("Password").fill("test-passphrase");
  await p.keyboard.press("Enter");
  await expect(button(p, "Tester")).toBeVisible();
  await p.route("**/demo/chat", (r) =>
    r.fulfill({ status: 401, json: { error: { message: "Expired" } } }),
  );
  await p.getByLabel("Message", { exact: true }).fill("test");
  await p.keyboard.press("Enter");
  await expect(p.getByRole("alert")).toContainText("Session expired");
});
test("offline shell, saved cursor and reconnect", async ({
  page: p,
  context,
}) => {
  await p.evaluate(() => navigator.serviceWorker.ready.then(() => true));
  await p.waitForFunction(() => !!navigator.serviceWorker.controller);
  const seq = () =>
    p.evaluate(() => JSON.parse(localStorage.getItem("demo.v1")).card.asOfSeq);
  const first = await seq();
  await expect.poll(seq).toBeGreaterThan(first);
  const socket = p.waitForEvent("websocket");
  await context.setOffline(true);
  await expect(p.locator(".notice")).toContainText("Offline");
  const saved = await seq();
  await p.waitForTimeout(1300);
  await context.setOffline(false);
  expect((await socket).url()).toContain("since=" + saved);
  await live(p);
  await expect.poll(seq).toBeGreaterThan(saved);
  await context.setOffline(true);
  await expect(p.locator(".notice")).toContainText("Offline");
  const last = await seq();
  await p.reload();
  await expect(p.locator(".notice")).toContainText("Saved");
  await expect(p.locator(".team")).toHaveCount(2);
  expect(await seq()).toEqual(last);
  await expect(button(p, "0-5")).toBeDisabled();
  expect(
    await p.evaluate(async () => {
      for (const k of await caches.keys())
        for (const r of await (await caches.open(k)).keys())
          if (r.url.includes("/api/") || r.headers.has("Authorization"))
            return false;
      return true;
    }),
  ).toEqual(true);
});
test("voice transcript can be edited, denied or unavailable", async ({
  page: p,
}) => {
  await p.evaluate(() => {
    window.SpeechRecognition = class {
      start() {
        this.onresult({ results: [[{ transcript: "What is the score" }]] });
        this.onend();
      }
      abort() {}
    };
  });
  await button(p, "Ask the Match").click();
  await button(p, "Voice question").click();
  const input = p.getByLabel("Question", { exact: true });
  await expect(input).toHaveValue("What is the score");
  await input.fill("Current run rate?");
  await p.keyboard.press("Escape");
  await p.evaluate(() => {
    window.SpeechRecognition = class {
      start() {
        this.onerror();
      }
      abort() {}
    };
  });
  await button(p, "Ask the Match").click();
  await button(p, "Voice question").click();
  await expect(p.getByRole("alert")).toContainText("Voice unavailable");
  await p.keyboard.press("Escape");
  await p.evaluate(() => {
    window.SpeechRecognition = window.webkitSpeechRecognition = undefined;
  });
  await button(p, "Ask the Match").click();
  await expect(input).toBeEditable();
  await expect(button(p, "Voice question")).toHaveCount(0);
});
test("push permissions, registration, expiry and unsubscribe with local doubles", async ({
  page: p,
}) => {
  await signup(p);
  await p.evaluate(async () => {
    await navigator.serviceWorker.ready;
    Notification.requestPermission = async () => "denied";
    PushManager.prototype.getSubscription = async () => null;
    PushManager.prototype.subscribe = async () => ({
      toJSON: () => ({ endpoint: "https://example.invalid", keys: {} }),
    });
  });
  await button(p, "Wicket alerts").click();
  await button(p, "Enable alerts").click();
  await expect(p.locator("dialog")).toContainText("blocked");
  await p.evaluate(() => {
    Notification.requestPermission = async () => "granted";
  });
  await p.route("**/demo/push/key", (r) =>
    r.fulfill({ json: { publicKey: "fixture" } }),
  );
  await p.route("**/demo/push", (r) =>
    r.fulfill({ status: 201, json: { id: 42 } }),
  );
  await p.route("**/demo/push/42", (r) =>
    r.fulfill({ status: 404, json: { error: {} } }),
  );
  await button(p, "Enable alerts").click();
  await expect(p.locator("dialog")).toContainText("expired");
  await button(p, "Disable alerts").click();
  await expect(p.locator("dialog")).toContainText("disabled");
});
