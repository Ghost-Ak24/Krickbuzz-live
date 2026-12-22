import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import tailwind from "@tailwindcss/vite";
import { readFileSync } from "node:fs";
import { createHash } from "node:crypto";
const target = process.env.API_ORIGIN || "http://127.0.0.1:8080";
const proxy = { "/api": target, "/ws": { target, ws: true } };
const server = { port: 5173, strictPort: true, proxy };
export default defineConfig({
  server,
  preview: server,
  plugins: [
    react(),
    tailwind(),
    {
      name: "offline-shell",
      apply: "build",
      enforce: "post",
      generateBundle(_, bundle) {
        const files = [
          "/",
          "/manifest.webmanifest",
          "/192.png",
          "/512.png",
          ...Object.keys(bundle)
            .filter((k) => k.startsWith("assets/"))
            .map((k) => "/" + k),
        ];
        const worker = readFileSync("src/notifications/worker.js", "utf8");
        const key = createHash("sha256")
          .update(JSON.stringify(files) + worker + readFileSync("index.html"))
          .digest("hex")
          .slice(0, 16);
        this.emitFile({
          type: "asset",
          fileName: "sw.js",
          source:
            "const shell=" +
            JSON.stringify(files) +
            ', cacheName="krikbuzz-' +
            key +
            '";\n' +
            worker,
        });
      },
    },
  ],
});
