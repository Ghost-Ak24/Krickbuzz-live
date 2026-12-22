import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { runInNewContext } from "node:vm";
test("only wicket pushes are shown and repeat delivery uses the same silent replacement tag", () => {
  const handlers = {},
    tags = [];
  const self = {
    addEventListener: (name, fn) => (handlers[name] = fn),
    registration: {
      async showNotification(title, options) {
        assert.equal(title, "Wicket!");
        assert.equal(options.renotify, false);
        tags.push(options.tag);
      },
    },
  };
  runInNewContext(readFileSync("src/notifications/worker.js", "utf8"), {
    self,
  });
  for (const type of ["ball", "wicket", "wicket"])
    handlers.push({
      data: {
        json: () => ({ type, matchId: "demo", seq: type === "ball" ? 8 : 9 }),
      },
      waitUntil() {},
    });
  assert.deepEqual([...tags], ["demo-9"]);
});
