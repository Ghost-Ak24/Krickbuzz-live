import { defineConfig } from "@playwright/test";
// Never create test fans or chat messages in the default development database.
if (process.env.API_ORIGIN !== "http://127.0.0.1:9181") {
  throw Error("Use the isolated MOCK fixture documented in frontend/README.md.");
}
export default defineConfig({
  testDir: "tests",
  testMatch: "**/*.spec.js",
  workers: 1,
  timeout: 30000,
  use: {
    baseURL: "http://localhost:5173",
    channel: process.env.BROWSER_CHANNEL || "chrome",
  },
  webServer: {
    command: "npm run preview",
    url: "http://localhost:5173",
    reuseExistingServer: false,
  },
});
