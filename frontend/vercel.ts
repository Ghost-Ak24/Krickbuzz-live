// This is a public origin. No server credentials belong in the Vercel project.
const origin = process.env.VITE_BACKEND_ORIGIN;
if (
  !origin ||
  !origin.startsWith("https://") ||
  new URL(origin).origin !== origin
) {
  throw new Error(
    "Set VITE_BACKEND_ORIGIN to the HTTPS API origin without a trailing slash.",
  );
}

export const config = {
  framework: "vite",
  buildCommand: "npm run build",
  outputDirectory: "dist",
  rewrites: [{ source: "/api/:path*", destination: origin + "/api/:path*" }],
  headers: [
    {
      source: "/api/:path*",
      headers: [{ key: "Cache-Control", value: "private, no-store" }],
    },
    {
      source: "/sw.js",
      headers: [{ key: "Cache-Control", value: "no-cache" }],
    },
  ],
};
