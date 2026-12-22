// Node 22+. Isolated MOCK stack only. Push success and loopback readiness use MockMvc.
import assert from 'node:assert/strict'
import {request} from 'node:http'
import {randomBytes,randomUUID} from 'node:crypto'
import {setTimeout as sleep} from 'node:timers/promises'

const port = Number(process.env.GATEWAY_PORT || 8080)
const host = '127.0.0.1:' + port
const match = '/matches/demo'
const fields = (value, names) => {
  assert.ok(value && typeof value === 'object', 'expected an object')
  for (const name of names.split(' ')) assert.ok(Object.hasOwn(value,name),'missing field '+name)
}
let token
async function api(path, status=200, body, method = body ? 'POST' : 'GET') {
  const res = await fetch('http://'+host+'/api'+path, {
    method, body:body && JSON.stringify(body), signal:AbortSignal.timeout(12000),
    headers:{'content-type':'application/json',...(token && {authorization:'Bearer '+token})}
  })
  assert.equal(res.status,status,path+' HTTP '+res.status)
  assert.match(res.headers.get('content-type'),/^application\/json/)
  const data = await res.json()
  if (status >= 400) {
    fields(data.error,'code message requestId')
    assert.match(data.error.requestId,/^[a-f0-9-]{36}$/)
    assert.equal(Object.hasOwn(data,'trace'),false)
  }
  return data
}
async function until(check, max=10000) {
  const end = Date.now()+max
  while (!await check()) {
    if (Date.now()>end) throw Error('Timeout: '+check)
    await sleep(100)
  }
}
const schemas = {
  ready:'throughSeq',ball:'seq cycle innings over attempt outcome legal wicket batRuns extraRuns strikerId nonStrikerId bowlerId runsAfter wicketsAfter legalAfter target overEnded inningsEnded occurredAt',
  commentary:'seq line source',chat:'message',leaderboard:'cycle throughSeq entries',
  inningsEnd:'cycle innings throughSeq runs wickets',summary:'cycle innings throughSeq highlights source',
  cycleEnd:'cycle throughSeq result',cycleStart:'cycle throughSeq'
}
const messageFields = 'id matchId userId name text createdAt'
const rankFields = 'rank userId name points'
const types = new Set()
const deliveries = new Map()
const lines = new Map()
const badOrigin = await new Promise((resolve,reject)=>{
  const req = request('http://'+host+'/ws?matchId=demo&since=0',{headers:{
    Upgrade:'websocket',Connection:'Upgrade',Origin:'https://unauthorized.example',
    'Sec-WebSocket-Version':'13','Sec-WebSocket-Key':randomBytes(16).toString('base64')
  }}, res=>{res.resume();resolve(res.statusCode)})
  req.on('upgrade',(_,socket)=>{socket.destroy();resolve(101)})
  req.on('error',reject)
  req.setTimeout(5000,()=>req.destroy(new Error('handshake timeout')))
  req.end()
})
assert.equal(badOrigin,403)
for (const query of ['matchId=demo&since=-1','matchId=demo&since=1&since=2','matchId=bad&since=0',
                     'matchId=demo&since=99999999999999','matchId=demo&since=abc','since=0']) {
  const status=await new Promise((resolve,reject)=>{
    const socket=new WebSocket('ws://'+host+'/ws?'+query)
    const timer=setTimeout(()=>{socket.close();reject(Error('invalid cursor accepted'))},5000)
    socket.onclose=e=>{clearTimeout(timer);resolve(e.code)}
  })
  assert.equal(status,1008,query)
}
assert.deepEqual(await api('/health'),{status:'ok'})
const listing=await api('/matches')
fields(listing.matches.find(m=>m.id==='demo'),'id cycle status teams innings lastSeq result')
await api('/matches/no-such/scorecard',404)
for (const path of ['/balls?since=-1','/balls?since=abc','/balls?since=99999999999999','/scorecard?cycle=no',
                    '/leaderboard?cycle=0','/chat?before=0']) await api(match+path,400)
await api(match+'/push/key',503)
await api(match+'/predictions/me',401)
const auth = {email:randomUUID()+'@example.org',password:randomUUID()}
const signup={...auth,name:'Fixture'}
await api('/auth/signup',400,{...signup,role:'ADMIN'})
const created=await api('/auth/signup',201,signup)
fields(created,'user token')
fields(created.user,'id name role')
assert.equal(created.user.role,'FAN')
await api('/auth/signup',409,signup)
await api('/auth/login',401,{...auth,password:'wrong-password'})
const login=await api('/auth/login',200,auth)
assert.equal(login.user.id,created.user.id)
token=login.token
assert.ok(token)
await api(match+'/simulate',403,{})
await api(match+'/push/999999',404,undefined,'DELETE')
await api(match+'/push',503,{endpoint:'https://web.push.apple.com/test',keys:{p256dh:'fixture',auth:'fixture'}})
const score=()=>api(match+'/scorecard')
const card=await score()
fields(card,'match asOfSeq innings recent eligible')
for(const inn of card.innings) {
  fields(inn,'innings battingTeam bowlingTeam runs wickets extras legalBalls overs runRate target strikerId nonStrikerId bowlerId players highlights')
  assert.equal(inn.players.length,22)
  for(const p of inn.players) fields(p,'playerId name team batRuns ballsFaced fours sixes dismissed strikeRate ballsBowled conceded wickets economy')
}
const history=(await api(match+'/balls?since=0')).balls
history.forEach((b,i)=>{fields(b,schemas.ball);assert.equal(b.seq,i+1)})
const since=Math.max(0,card.asOfSeq-3)
let last=since
const socket=new WebSocket('ws://'+host+'/ws?matchId=demo&since='+since)
socket.onmessage=({data})=>{
  const m=JSON.parse(data)
  assert.ok(Object.hasOwn(schemas,m.type))
  assert.equal(m.matchId,'demo')
  fields(m,schemas[m.type])
  if(!types.has('ready')) assert.ok(['ready','ball'].includes(m.type))
  if(m.type==='ready') assert.equal(m.throughSeq,last)
  if(m.type==='ball') {
    assert.equal(m.seq,++last)
    deliveries.set(m.seq,m)
  }
  if(m.type==='commentary') {
    assert.equal(m.source,'MOCK')
    assert.ok(m.line.length>0 && !lines.has(m.seq))
    lines.set(m.seq,m.line)
  }
  if(m.type==='summary') {
    assert.equal(m.source,'MOCK')
    assert.equal(new Set(m.highlights).size,3)
  }
  if(m.type==='chat') fields(m.message,messageFields)
  if(m.type==='leaderboard') m.entries.forEach(e=>fields(e,rankFields))
  if(m.throughSeq) assert.ok(m.throughSeq<=last)
  types.add(m.type)
}
try {
  await until(()=>types.has('ready'))
  const chat=await api(match+'/chat',201,{text:'Good shot'})
  fields(chat,messageFields)
  assert.ok((await api(match+'/chat')).messages.some(m=>m.id===chat.id))
  assert.ok(!(await api(match+'/chat?before='+chat.id)).messages.some(m=>m.id>=chat.id))
  await api(match+'/chat',422,{text:'You idiot!'})
  const answer=await api(match+'/ask',200,{question:'What is the current score?'})
  fields(answer,'answer asOfSeq')
  assert.match(answer.answer,/\d+\/\d+/)
  let pick
  await until(async()=>{
    const c=await score()
    if(!c.eligible || c.eligible.over===20) return false
    pick=await api(match+'/predictions',201,{...c.eligible,bucket:'6-10'})
    return true
  },45000)
  fields(pick,'cycle innings over bucket status points')
  assert.equal(pick.status,'PENDING')
  assert.equal((await api(match+'/predictions/me')).picks.length,1)
  const board=await api(match+'/leaderboard')
  fields(board,'cycle entries')
  console.log('HTTP and invalid handshake checks passed')
  await until(()=>types.size===Object.keys(schemas).length,630000)
  const finished=[...deliveries.values()].find(b=>b.innings===2 && b.inningsEnded)
  assert.ok(finished)
  const archive=await api(match+'/scorecard?cycle='+finished.cycle)
  assert.equal(archive.match.status,'COMPLETE')
  assert.equal(archive.eligible,null)
  assert.equal(archive.innings.length,2)
  const rows=(await api(match+'/balls?since='+since)).balls
  for(const row of rows) {
    const frame=deliveries.get(row.seq)
    if(!frame) continue
    const {commentary,...ball}=row
    assert.deepEqual(ball,frame)
    if(lines.has(row.seq)) assert.equal(commentary.line,lines.get(row.seq))
  }
  console.log('H1 frames:',[...types].sort().join(','),'validated',deliveries.size,'balls')
} finally {socket.close()}
