import { test, expect, chromium } from "@playwright/test";
const persistent = test.extend({
  context: async ({ baseURL }, use) => {
    const ctx = await chromium.launchPersistentContext("", {
      channel: process.env.BROWSER_CHANNEL || "chrome",
      baseURL,
    });
    try {
      await use(ctx);
    } finally {
      await ctx.close();
    }
  },
});
persistent(
  "Chrome installability, icon pixels, live announcement and wicket notifications",
  async ({ context }) => {
    const page = await context.newPage();
    await context.grantPermissions(["notifications"]);
    await page.goto("/");
    await page.evaluate(() => navigator.serviceWorker.ready.then(() => true));
    await expect(page.locator(".context [role=status]")).toContainText(/overs/);
    const session = await context.newCDPSession(page);
    const { installabilityErrors } = await session.send(
      "Page.getInstallabilityErrors",
    );
    expect(installabilityErrors).toEqual([]);
    const { errors: manifestErrors } = await session.send(
      "Page.getAppManifest",
    );
    expect(manifestErrors).toEqual([]);
    for (const size of [192, 512]) {
      expect(
        await page.evaluate(async (size) => {
          const img = new Image();
          img.src = "/" + size + ".png";
          await img.decode();
          return [img.naturalWidth, img.naturalHeight];
        }, size),
      ).toEqual([size, size]);
    }
    let registrationId;
    session.on(
      "ServiceWorker.workerRegistrationUpdated",
      ({ registrations }) => {
        registrationId = registrations.find(
          (r) => !r.isDeleted,
        )?.registrationId;
      },
    );
    await session.send("ServiceWorker.enable");
    await expect.poll(() => registrationId).toBeTruthy();
    const origin = new URL(page.url()).origin;
    await context.grantPermissions(["notifications"], { origin });
    expect(await page.evaluate(() => Notification.permission)).toBe("granted");
    const worker = context.serviceWorkers()[0];
    await worker.evaluate(() => {
      self.received = [];
      self.addEventListener("push", (e) => self.received.push(e.data.text()));
      const show = self.registration.showNotification.bind(self.registration);
      self.notifications = [];
      self.registration.showNotification = async (title, options) => {
        try {
          await show(title, options);
          self.notifications.push(options.tag);
        } catch (e) {
          self.notifications.push(e.message);
          throw e;
        }
      };
    });
    await page.goto("about:blank");
    for (const type of ["ball", "wicket", "wicket"]) {
      const data = JSON.stringify({
        type,
        matchId: "demo",
        seq: type === "ball" ? 1 : 2,
        body: "24/1",
      });
      await session.send("ServiceWorker.deliverPushMessage", {
        origin,
        registrationId,
        data,
      });
    }
    await expect
      .poll(() => worker.evaluate(() => self.received.length))
      .toBe(3);
    // Headless Windows Chrome can accept a notification without retaining an OS tray entry.
    await expect
      .poll(() => worker.evaluate(() => self.notifications))
      .toEqual(["demo-2"]);
    await page.goto("/");
    await page.evaluate(async () => {
      for (const n of await (
        await navigator.serviceWorker.ready
      ).getNotifications())
        n.close();
    });
  },
);
test("loading, dependency failure, empty standings and recovery", async ({
  page: p,
}) => {
  let release;
  const pending = new Promise((r) => (release = r));
  await p.route(
    "**/demo/scorecard",
    async (r) => {
      await pending;
      await r.fulfill({
        status: 503,
        json: { error: { message: "Scorecard unavailable" } },
      });
    },
    { times: 1 },
  );
  await p.route("**/demo/leaderboard", (r) =>
    r.fulfill({ json: { cycle: 1, entries: [] } }),
  );
  await p.goto("/");
  await expect(p.getByText("Loading scorecard…")).toBeVisible();
  release();
  await expect(p.locator(".notice")).toContainText("Scorecard unavailable");
  await p.getByText("Retry").click();
  await expect(p.locator(".badge")).toBeVisible();
  await p.getByRole("button", { name: "Leaderboard" }).click();
  await expect(p.getByText(/No scores yet/)).toBeVisible();
});
