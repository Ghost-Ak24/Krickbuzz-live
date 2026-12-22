// Node 22+, no dependencies. Only run against a local MOCK stack.
import assert from 'node:assert/strict'
import {setTimeout as sleep} from 'node:timers/promises'

const count = Number(process.argv[2] ?? 50)
const seconds = Number(process.argv[3] ?? 600)
const warmup = Number(process.argv[4] ?? 60)
const port = Number(process.env.GATEWAY_PORT ?? 8080)
const base = 'http://127.0.0.1:' + port + '/api/matches/demo'
const origin = 'ws://127.0.0.1:' + port + '/ws?matchId=demo&since='
async function get(path) {
  const res = await fetch(base + path, {signal: AbortSignal.timeout(10000)})
  assert.equal(res.status, 200)
  return res.json()
}
const initial = (await get('/scorecard')).asOfSeq
const clients = []
let done = false
let measuring = false
const latencies = []
let through = Infinity
let after = initial
const lines = new Map()
const balls = new Map()
const kinds = new Set()
const fail = message => { if (!done) { console.error(message); process.exit(1) } }
function connect(i) {
  return new Promise(resolve => {
    const ws = new WebSocket(origin + initial)
    const client = {ws, last: initial, ready: false, measured: new Set(), lines:new Set()}
    clients.push(client)
    ws.onclose = e => fail('unexpected close ' + i + ' ' + e.code)
    ws.onerror = () => fail('socket error ' + i)
    ws.onmessage = ({data}) => {
      const received = Date.now()
      const m = JSON.parse(data)
      assert.equal(m.matchId,'demo')
      kinds.add(m.type)
      if (m.type === 'ready') {
        assert.equal(client.last, m.throughSeq)
        client.ready = true
        resolve()
      } else if (m.type === 'ball') {
        assert.equal(m.seq, ++client.last)
        if (measuring && client.ready && m.seq > after && m.seq <= through) {
          const at = Date.parse(m.occurredAt)
          assert.ok(Number.isFinite(at))
          latencies.push(received - at)
          client.measured.add(m.seq)
          if (balls.has(m.seq)) assert.deepEqual(m,balls.get(m.seq))
          balls.set(m.seq, m)
        }
      } else if (m.type === 'commentary') {
        assert.equal(m.source,'MOCK')
        assert.ok(!client.lines.has(m.seq))
        client.lines.add(m.seq)
        if (lines.has(m.seq)) assert.equal(lines.get(m.seq), m.line)
        lines.set(m.seq, m.line)
      }
    }
  })
}
const timeout = setTimeout(() => fail('ready timeout'), 30000)
await Promise.all(Array.from({length:count}, (_, i) => connect(i)))
clearTimeout(timeout)
console.log('ready', count, 'initial', initial)
await sleep(warmup * 1000)
after = Math.max(...clients.map(c => c.last))
measuring = true
const start = Date.now()
await sleep(seconds * 1000)
// Include committed deliveries even when every client was delayed.
const endSeq = (await get('/scorecard')).asOfSeq
through = endSeq
await sleep(1200)
measuring = false
const first = Math.min(...balls.keys())
assert.ok(Number.isFinite(first) && first <= endSeq)
assert.equal(first,after+1)
assert.equal(latencies.length,count*(endSeq-first+1))
const db = (await get('/balls?since=' + (first - 1))).balls.filter(b => b.seq <= endSeq)
assert.equal(db.length, endSeq - first + 1)
for (const [i, b] of db.entries()) {
  assert.equal(b.seq, first + i)
  for (const c of clients) assert.ok(c.measured.has(b.seq), 'missing seq ' + b.seq)
  for (const c of clients) assert.ok(c.lines.has(b.seq), 'missing commentary ' + b.seq)
  assert.equal(lines.get(b.seq),b.commentary.line)
  for (const [key, value] of Object.entries(balls.get(b.seq))) {
    if (key === 'occurredAt') assert.equal(Date.parse(value), Date.parse(b[key]))
    else assert.deepEqual(value, b[key])
  }
}
done = true
for (const c of clients) c.ws.close()
latencies.sort((a,b) => a-b)
const percentile = p => latencies[Math.ceil(latencies.length * p) - 1]
const gaps = db.slice(1).map((b,i) => Date.parse(b.occurredAt) - Date.parse(db[i].occurredAt))
console.log(JSON.stringify({count,seconds,warmup,elapsedMs:Date.now()-start,first,endSeq,
  cycles:[...new Set(db.map(b => b.cycle))],types:[...kinds],maxGapMs:Math.max(...gaps),
  expected:count*db.length,received:latencies.length,min:latencies[0],
  p50:percentile(.5),p95:percentile(.95),p99:percentile(.99),max:latencies.at(-1)}))
const uncertainty = Number(process.env.CLOCK_BOUND_MS ?? 0)
if (latencies.at(-1) + uncertainty >= 1000 || Math.max(...gaps) > 3000) process.exitCode = 1
if (seconds >= 600) assert.notEqual(db[0].cycle,db.at(-1).cycle)
