import test from "node:test";
import assert from "node:assert/strict";
import { merge, nextCursor, combine, commentaryStatus } from "../src/feed/state.js";
test("only commentary fallback raises the notice and newer live success clears it", () => {
  const ball = (seq, source) => ({ seq, commentary: { source } });
  const normal = commentaryStatus(null, [ball(1, "HYBRID")]);
  assert.equal(normal, null);
  const failed = commentaryStatus(normal, [ball(3, "FALLBACK")]);
  assert.equal(failed.fallback, true);
  assert.equal(commentaryStatus(failed, [ball(2, "AI"), ball(4, "HYBRID")]), failed);
  assert.equal(commentaryStatus(failed, [ball(5, "AI")]).fallback, false);
});
test("ordered replay drops duplicates and rejects gaps", () => {
  assert.equal([5, 6, 6, 7].reduce(nextCursor, 5), 7);
  assert.throws(() => nextCursor(7, 9));
});
test("messages reconcile concurrent snapshot and live arrivals by id", () => {
  assert.deepEqual(
    merge([{ id: 4 }, { id: 3 }], [{ id: 2 }, { id: 3 }], "id", 2),
    [{ id: 3 }, { id: 4 }],
  );
});
test("late commentary is attached by sequence only", () => {
  const line = { seq: 8, line: "Four" };
  const card = { recent: [{ seq: 7 }, { seq: 8 }] };
  const output = combine(card, new Map([[8, line]]));
  assert.equal(output.recent[1].commentary, line);
  assert.equal(output.recent[0].commentary, undefined);
  assert.equal(card.recent[1].commentary, undefined);
});
