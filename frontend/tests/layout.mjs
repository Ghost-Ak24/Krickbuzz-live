// Production layout checks with in-memory match data. No backend or account required.
import assert from "node:assert/strict";
import { chromium } from "@playwright/test";
import { AxeBuilder } from "@axe-core/playwright";
import { preview } from "vite";

const teams = ["India", "Australia"];
const players = [
  "Rohit Sharma",
  "Virat Kohli",
  "Mitchell Starc",
  "Pat Cummins",
].map((name, playerId) => ({
  name,
  playerId,
  team: teams[Math.floor(playerId / 2)],
  batRuns: 40,
  ballsFaced: 32,
  fours: 3,
  sixes: 1,
  strikeRate: 125,
  ballsBowled: 12,
  conceded: 15,
  wickets: 1,
  economy: 7.5,
}));
const first = {
  innings: 1,
  battingTeam: teams[0],
  bowlingTeam: teams[1],
  players,
  strikerId: 0,
  runs: 146,
  wickets: 3,
  extras: 7,
  overs: "15.4",
  legalBalls: 94,
  runRate: 9.32,
};
const card = {
  match: { cycle: 8, teams, innings: 1 },
  innings: [first],
  asOfSeq: 6,
  eligible: { cycle: 8, innings: 1, over: 17 },
  recent: [
    ["ONE", 135, "Sharma works it away for a single."],
    ["WICKET", 135, "A sharp catch at point!"],
    ["DOT", 135, "Good length, defended back to the bowler."],
    ["SIX", 141, "Kohli launches this one over long-on and into the stands!"],
    ["ONE", 142, "A quick single brings Sharma back on strike."],
    ["FOUR", 146, "Sharma drives through the covers for four!"],
  ].map(([outcome, runsAfter, line], index) => ({
    seq: index + 1,
    legalAfter: 89 + index,
    legal: true,
    over: index < 2 ? 15 : 16,
    outcome,
    runsAfter,
    wicketsAfter: index ? 3 : 2,
    batRuns: [1, 0, 0, 6, 1, 4][index],
    bowlerId: 2,
    strikerId: index === 3 || index === 4 ? 1 : 0,
    commentary: { line },
  })),
};
const routes = {
  scorecard: card,
  chat: {
    messages: [
      { id: 1, name: "Ananya", text: "What a shot!" },
      { id: 2, name: "Arjun", text: "Can we get to 190?" },
    ],
  },
  leaderboard: {
    cycle: 8,
    entries: [{ userId: 1, rank: 1, name: "Ananya", points: 30 }],
  },
};
const server = await preview({
  preview: { host: "127.0.0.1", port: 5199, strictPort: true },
});
let browser;
try {
  browser = await chromium.launch({
    channel: process.env.BROWSER_CHANNEL || "chrome",
  });
  const context = await browser.newContext({ serviceWorkers: "block" });
  const page = await context.newPage();
  const errors = [];
  page.on("pageerror", (err) => errors.push(err.message));
  await page.route("**/api/**", (route) => {
    const action = route.request().url().split("/").pop();
    if (action === "session" && !routes.session) return route.fulfill({ status: 401 });
    if (action === "login") routes.session = routes.login;
    return route.fulfill({ json: routes[action] });
  });
  await page.routeWebSocket("**/ws?*", (socket) =>
    socket.send(JSON.stringify({ type: "ready", throughSeq: 6 })),
  );
  const button = (name) => page.getByRole("button", { name, exact: true });
  const check = async () => {
    const overflow = await page.evaluate(() =>
      [
        document.documentElement,
        ...document.querySelectorAll(
          ".team,.team span,article>span,.feed-heading,nav,.panel,.actions,.stage",
        ),
      ]
        .filter((el) => el.scrollWidth > el.clientWidth + 1)
        .map((el) => [
          el.tagName,
          el.className,
          el.scrollWidth - el.clientWidth,
        ]),
    );
    assert.deepEqual(overflow, []);
    const overlap = await page.evaluate(() => {
      const logo = document.querySelector(".logo").getBoundingClientRect();
      const actions = document
        .querySelector(".actions")
        .getBoundingClientRect();
      return logo.right > actions.left;
    });
    assert.equal(overlap, false, "Header actions overlap the logo");
  };
  await page.goto("http://127.0.0.1:5199");
  await page.locator(".badge").waitFor({ timeout: 5000 });
  await page.evaluate(() => document.fonts.ready);
  for (const width of [
    1360, 390, 320, 365, 415, 540, 680, 841, 960, 1024, 1181,
  ]) {
    await page.setViewportSize({ width, height: 900 });
    await button("Match Centre").click();
    await page.selectOption("select", { label: "Boundaries" });
    assert.equal(await page.locator("article").count(), 2);
    await check();
    await page.selectOption("select", { label: "All balls" });
    if ([1360, 390, 320].includes(width)) {
      await page.evaluate(() =>
        Promise.all(
          document
            .getAnimations()
            .filter((a) => a.effect.getTiming().iterations !== Infinity)
            .map((a) => a.finished),
        ),
      );
      if (process.env.CAPTURE)
        await page.screenshot({ path: "../.tools/design-" + width + ".png" });
      const { violations } = await new AxeBuilder({ page })
        .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
        .analyze();
      assert.deepEqual(
        violations.map((v) => [
          v.id,
          v.nodes[0].target,
          v.nodes[0].failureSummary,
        ]),
        [],
      );
    }
    await button("Scorecard").click();
    await page.locator(".figures").first().waitFor();
    await check();
    await button("Predictions").click();
    await button("6-10").click();
    await check();
    await button("Fan chat").click();
    await page.locator(".room.expanded").waitFor();
    await check();
    await button("Leaderboard").click();
    await check();
    await button("Ask the Match").click();
    await page.getByLabel("Question", { exact: true }).waitFor();
    await page.keyboard.press("Escape");
    console.log("Passed", width);
  }
  await button("Match Centre").click();
  await button("Use dark mode").click();
  await button("Use light mode").waitFor();
  const darkScan = await new AxeBuilder({ page })
    .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
    .analyze();
  assert.deepEqual(
    darkScan.violations.map((v) => [
      v.id,
      v.nodes[0].target,
      v.nodes[0].failureSummary,
    ]),
    [],
  );
  // Exercise the chase layout, long names, installed-app prompt and reduced motion.
  await page.emulateMedia({ reducedMotion: "reduce" });
  card.match.innings = 2;
  card.innings = [
    { ...first, runs: 204, wickets: 10, overs: "19.5", legalBalls: 119 },
    {
      ...first,
      innings: 2,
      target: 205,
      battingTeam: teams[1],
      bowlingTeam: teams[0],
    },
  ];
  card.eligible.innings = 2;
  routes.login = {
    user: { id: 1, name: "Long display name" },
  };
  routes.me = {
    picks: [
      {
        cycle: 8,
        innings: 1,
        over: 6,
        status: "SCORED",
        points: 10,
        bucket: "6-10",
      },
    ],
  };
  await page.reload();
  await button("Use light mode").waitFor();
  await page.locator(".badge").waitFor();
  await page.evaluate(() =>
    window.dispatchEvent(new Event("beforeinstallprompt")),
  );
  await button("Sign in").click();
  await page.getByLabel("Email").fill("demo@example.org");
  await page.getByLabel("Password").fill("test-passphrase");
  await page
    .getByRole("dialog")
    .getByRole("button", { name: "Sign in", exact: true })
    .click();
  await button("Long display name").waitFor();
  await button("Install app").waitFor();
  for (const width of [320, 375, 541, 841, 1001, 1181, 1280]) {
    await page.setViewportSize({ width, height: 820 });
    await button("Match Centre").click();
    if (process.env.CAPTURE && [320, 1280].includes(width))
      await page.screenshot({ path: "../.tools/design-dark" + width + ".png" });
    await check();
    assert.equal(await page.evaluate(() => document.getAnimations().length), 0);
    await button("Predictions").click();
    await page.locator(".history .row").waitFor();
    await check();
  }
  await button("Fan chat").click();
  await page.getByLabel("Message", { exact: true }).fill("Draft");
  await button("Predictions").click();
  await button("Fan chat").click();
  assert.equal(
    await page.getByLabel("Message", { exact: true }).inputValue(),
    "Draft",
  );
  assert.deepEqual(errors, []);
  console.log("Chase, reduced motion, pick history and chat draft passed");
} finally {
  await browser?.close();
  await server.close();
}
