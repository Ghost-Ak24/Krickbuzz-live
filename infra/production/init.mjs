// Generate new deployment credentials once. Never import the developer database or JWT keys.
import { createECDH, randomBytes } from "node:crypto";
import { readFileSync, writeFileSync } from "node:fs";
import { parseEnv } from "node:util";

const [host, site, mode] = process.argv.slice(2);
const domain = /^(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$/;
if (
  !domain.test(host ?? "") ||
  !site?.startsWith("https://") ||
  !domain.test(site.slice(8)) ||
  site === "https://" + host ||
  (mode && mode !== "--use-local-groq")
) {
  throw Error(
    "Pass an API hostname and a distinct HTTPS frontend origin without paths or trailing slashes.",
  );
}
const local = mode
  ? parseEnv(readFileSync(new URL("../../.env", import.meta.url), "utf8"))
  : {};
const clients = ["COMMENTARY", "QA", "MODERATION"];
const groq = clients.map((client) => {
  const name = "GROQ_" + client + "_API_KEY";
  const value = local[name] ?? "";
  if (mode && !/^[\w.-]+$/.test(value))
    throw Error("Check " + name + " in the root .env");
  return name + "=" + value;
});
const pair = createECDH("prime256v1");
const data = [
  "API_HOST=" + host,
  "FRONTEND_ORIGIN=" + site,
  "MYSQL_ROOT_PASSWORD=" + randomBytes(32).toString("hex"),
  "MYSQL_PASSWORD=" + randomBytes(32).toString("hex"),
  "REDIS_PASSWORD=" + randomBytes(32).toString("hex"),
  "JWT_SECRET=" + randomBytes(32).toString("base64"),
  "VAPID_PUBLIC_KEY=" + pair.generateKeys().toString("base64url"),
  "VAPID_PRIVATE_KEY=" +
    Buffer.from(pair.getPrivateKey("hex").padStart(64, "0"), "hex").toString(
      "base64url",
    ),
  "VAPID_SUBJECT=" + site,
  "PUSH_STORAGE_KEY=" + randomBytes(32).toString("base64"),
  ...groq,
  "# Public deployment daily attempt budgets. Review against provider allowances.",
  "GROQ_COMMENTARY_DAILY_REQUESTS=500",
  "GROQ_COMMENTARY_SUMMARY_RESERVE=25",
  "GROQ_QA_DAILY_REQUESTS=250",
  "GROQ_MODERATION_DAILY_REQUESTS=500",
];
writeFileSync(new URL(".env", import.meta.url), data.join("\n") + "\n", {
  flag: "wx",
  mode: 0o600,
});
console.log(
  "Created private infra/production/.env. Review Groq settings before deployment.",
);
