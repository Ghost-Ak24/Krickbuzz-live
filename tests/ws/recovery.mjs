// Fault injection is restricted to the disposable check project. Start it on 9080–9082.
import assert from 'node:assert/strict'
import {execFile} from 'node:child_process'
import {promisify} from 'node:util'
import {setTimeout as sleep} from 'node:timers/promises'

const gate = process.env.GATE_SCHEDULE === 'true'
const compose = (...args) => promisify(execFile)('docker', [
  'compose','-p', gate ? 'krikbuzz-gate6-fault' : 'krikbuzz-phase5-check',
  '-f','docker-compose.yml','-f','infra/compose-backend.yml',
  ...(gate ? ['-f','tests/ws/gate-stack.yml'] : []),...args
], {timeout:30000})
const prefix = 'http://127.0.0.1:9082/api'
async function until(check,timeout=20000) {
  const limit = Date.now()+timeout
  while (!(await check())) {
    if (Date.now()>limit) throw Error('Recovery timeout')
    await sleep(150)
  }
}
const card = async () => (await fetch(prefix+'/matches/demo/scorecard')).json()
const since = (await card()).asOfSeq
const user = await fetch(prefix+'/auth/signup',{method:'POST',headers:{'content-type':'application/json'},
  body:JSON.stringify({email:crypto.randomUUID()+'@example.org',name:'Recovery',password:crypto.randomUUID()})})
assert.equal(user.status,201)
const token = (await user.json()).token
const chat = () => fetch(prefix+'/matches/demo/chat',{method:'POST', headers:{'content-type':'application/json',
  authorization:'Bearer '+token},body:JSON.stringify({text:'Good shot'}),signal:AbortSignal.timeout(10000)})
const ws = new WebSocket('ws://127.0.0.1:9082/ws?matchId=demo&since='+since)
const seqs = []
const latencies = []
let ready = false
ws.onmessage = ({data}) => {
  const received=Date.now()
  const frame = JSON.parse(data)
  if (frame.type==='ready') ready=true
  if (frame.type==='ball') {
    assert.equal(frame.seq,since+seqs.length+1)
    seqs.push(frame.seq)
    latencies.push(received-Date.parse(frame.occurredAt))
  }
}
try {
  await until(()=>ready && seqs.length>0)
  // The remaining node must continue ticking and serving its own connected client.
  await compose('kill','api-a')
  const stoppedAt = seqs.length
  await until(()=>seqs.length >= stoppedAt+4)
  await compose('start','api-a')
  await until(async()=> {
    try {return (await fetch('http://127.0.0.1:9081/api/health')).ok} catch {return false}
  },45000)
  await compose('stop','redis')
  const outage = seqs.length
  assert.equal((await chat()).status,503)
  await until(()=>seqs.length >= outage+12)
  const outageMax=Math.max(...latencies.slice(outage))
  console.log('Redis unavailable, worst receipt latency ms:',outageMax)
  assert.ok(outageMax + Number(process.env.CLOCK_BOUND_MS ?? 0) < 1000)
  await compose('start','redis')
  await until(async()=>(await chat()).status===201)
  const rows = (await (await fetch(prefix+'/matches/demo/balls?since='+since)).json()).balls
  await until(()=>seqs.length>=rows.length)
  assert.deepEqual(seqs.slice(0,rows.length), rows.map(b=>b.seq))
  const peer = await (await fetch('http://127.0.0.1:9081/api/matches/demo/balls?since='+since)).json()
  assert.deepEqual(peer.balls.slice(0,rows.length).map(b=>b.seq),rows.map(b=>b.seq))
  console.log('Passed node kill, Redis outage, chat fail-closed and recovery.',rows.length,'contiguous balls')
} finally {
  ws.close()
  await compose('start','redis')
  await compose('start','api-a')
}
