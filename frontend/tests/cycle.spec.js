import { test, expect } from "@playwright/test";
test("live match crosses a cycle and refreshes player figures", async ({
  page,
}) => {
  test.setTimeout(185000);
  const faults = [];
  page.on("pageerror", (err) => faults.push(err.message));
  await page.goto("/");
  await expect(page.locator(".badge")).toHaveText("Live", { timeout: 12000 });
  const cycle = () =>
    page.evaluate(
      () => JSON.parse(localStorage.getItem("demo.v1")).card.match.cycle,
    );
  const first = await cycle();
  await page.getByText("Scorecard", { exact: true }).click();
  await expect(page.locator("tbody").first().locator("tr")).toHaveCount(11);
  await expect.poll(cycle, { timeout: 165000 }).toBeGreaterThan(first);
  await expect(page.locator(".team").first()).toContainText("India");
  await expect(page.locator(".team").last()).toContainText("Yet to bat");
  await expect(page.locator(".figures")).toHaveCount(1);
  expect(faults).toEqual([]);
});
