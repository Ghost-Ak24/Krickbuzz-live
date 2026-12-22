export async function api(
  path,
  { token, body, method = body ? "POST" : "GET" } = {},
) {
  const url =
    "/api/" + (path.startsWith("auth/") ? path : "matches/demo/" + path);
  let res;
  try {
    res = await fetch(url, {
      method,
      cache: "no-store",
      signal: AbortSignal.timeout(10000),
      headers: {
        ...(token && { Authorization: "Bearer " + token }),
        ...(body && { "Content-Type": "application/json" }),
      },
      body: JSON.stringify(body),
    });
  } catch {
    throw Error("Connection lost. Please retry.");
  }
  if (res.status === 204) return;
  const data = await res.json().catch(() => null);
  if (!res.ok || !data) {
    const wait = res.headers.get("Retry-After");
    const message =
      res.status === 401 && token
        ? "Session expired. Sign in again."
        : data?.error?.message || "Service unavailable. Please retry.";
    throw Object.assign(
      Error(message + (wait ? " Retry in " + wait + "s." : "")),
      { status: res.status },
    );
  }
  return data;
}
