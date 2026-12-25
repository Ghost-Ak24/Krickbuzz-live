import { test, expect } from "@playwright/test";
import { randomUUID } from "node:crypto";

test("fans can register while the match socket is unavailable", async ({
  page,
}) => {
  await page.routeWebSocket("**/ws?*", () => {});
  await page.goto("/");
  await expect(page.locator(".team")).toHaveCount(2);
  await expect(page.locator(".badge")).toHaveCount(0);
  await page.getByRole("button", { name: "Sign in", exact: true }).click();
  await page.getByText("New fan? Create account").click();
  await page.getByLabel("Display name").fill("New fan");
  await page.getByLabel("Email").fill(randomUUID() + "@example.org");
  await page.getByLabel("Password").fill("test-passphrase");
  const submit = page.getByRole("button", {
    name: "Create account",
    exact: true,
  });
  await expect(submit).toBeEnabled({ timeout: 1500 });
  const response = page.waitForResponse("**/api/auth/signup");
  await submit.click();
  expect((await response).status()).toBe(201);
  await expect(
    page.getByRole("button", { name: "New fan", exact: true }),
  ).toBeVisible();
});
