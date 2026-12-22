export function merge(a, b, key = "id", limit = 50) {
  return [...new Map([...a, ...b].map((x) => [x[key], x])).values()]
    .sort((x, y) => x[key] - y[key])
    .slice(-limit);
}
export function nextCursor(last, seq) {
  if (!Number.isSafeInteger(seq) || seq > last + 1) throw Error("Delivery gap");
  return Math.max(last, seq);
}
export function combine(card, lines) {
  return {
    ...card,
    recent: card.recent.map((b) => ({
      ...b,
      commentary: lines.get(b.seq) ?? b.commentary,
    })),
  };
}
export function cached() {
  try {
    return JSON.parse(localStorage.getItem("demo.v1"));
  } catch {
    return null;
  }
}
