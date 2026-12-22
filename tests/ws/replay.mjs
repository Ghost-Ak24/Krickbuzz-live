// W2. Both direct ports serve the same isolated MOCK database.
import assert from 'node:assert/strict'
import {setTimeout as sleep} from 'node:timers/promises'
const ports=[Number(process.env.API_A_PORT??8081),Number(process.env.API_B_PORT??8082)]
const base='http://127.0.0.1:'+ports[0]+'/api/matches/demo'
const get=async path=>(await fetch(base+path,{signal:AbortSignal.timeout(20000)})).json()
async function until(check,ms=20000) {
  const limit=Date.now()+ms
  while(!check()) {
    if(Date.now()>limit) throw Error('replay timeout')
    await sleep(50)
  }
}
function subscribe(node,since) {
  const ws=new WebSocket('ws://127.0.0.1:'+ports[node]+'/ws?matchId=demo&since='+since)
  const start=performance.now()
  const c={ws,node,since,last:since,frames:[],closed:false,stop(){c.closed=true;ws.close()}}
  ws.onclose=()=>assert.ok(c.closed,'unexpected disconnect')
  ws.onmessage=({data})=>{
    const m=JSON.parse(data)
    if(m.type==='ready') {
      assert.equal(c.cut,undefined)
      assert.equal(m.throughSeq,c.last)
      c.cut=c.last
      c.ms=performance.now()-start
    } else if(m.type==='ball') {
      assert.equal(m.seq,++c.last)
      if(!c.cut) c.frames.push(m)
    } else assert.notEqual(c.cut,undefined,'non-ball before ready')
  }
  return c
}
const first=(await get('/scorecard')).asOfSeq
const clients=Array.from({length:50},(_,i)=>subscribe(i%2,first))
await until(()=>clients.every(c=>c.cut!==undefined && c.last>first))
const offline=clients.filter((_,i)=>i%5===0)
for(const c of offline) c.stop()
await sleep(30000)
const resumed=offline.map(c=>subscribe(1-c.node,c.last))
const zero=subscribe(0,0)
await until(()=>[...resumed,zero].every(c=>c.last>c.cut))
const history=(await get('/balls?since=0')).balls
for(const c of [...resumed,zero]) {
  assert.ok(c.cut>c.since)
  const expected=history.slice(c.since,c.cut).map(({commentary,...m})=>m)
  assert.deepEqual(c.frames,expected)
  c.stop()
}
for(const c of clients.filter(c=>!c.closed)) {
  assert.ok(c.last>first+3)
  c.stop()
}
console.log('W2 PASS',JSON.stringify({resumed:resumed.length,missed:resumed.map(c=>c.cut-c.since),
  maxCatchUpMs:Math.ceil(Math.max(...resumed.map(c=>c.ms))),zeroBalls:zero.cut,zeroMs:Math.ceil(zero.ms)}))
