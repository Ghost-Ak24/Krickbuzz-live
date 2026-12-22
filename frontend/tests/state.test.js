import test from "node:test";
import assert from "node:assert/strict";
import { merge, nextCursor, combine } from "../src/feed/state.js";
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
