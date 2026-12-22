// Starts only an isolated test writer against the disposable gate_crash database.
import {spawn} from 'node:child_process'
import {once} from 'node:events'
import {resolve,join} from 'node:path'
import {createInterface} from 'node:readline'
import assert from 'node:assert/strict'
import {setTimeout as sleep} from 'node:timers/promises'

const env=process.env
assert.equal(env.MYSQL_DATABASE,'gate_crash')
assert.equal(env.MYSQL_PORT,'13309')
assert.equal(env.GATE_SCHEDULE,'false')
const route=(port,path) => 'http://127.0.0.1:'+port+'/api/'+path
async function until(test,ms=8000) {
  const end=Date.now()+ms
  while (!await test()) {
    if(Date.now()>end) throw Error('timed out')
    await sleep(40)
  }
}
const read = async port => (await (await fetch(route(port,'matches/demo/balls?since=0'))).json()).balls
const initial=(await read(9081)).length
const readers=[9081,9082].map(port=>{
  const socket=new WebSocket('ws://127.0.0.1:'+port+'/ws?matchId=demo&since='+initial)
  const reader={socket,ready:false,balls:[]}
  socket.onmessage=({data})=>{
    const m=JSON.parse(data)
    if(m.type==='ready') reader.ready=true
    if(m.type==='ball') {
      assert.equal(m.seq,initial+reader.balls.length+1)
      reader.balls.push(m)
    }
  }
  return reader
})
async function crash(phase) {
  const child=spawn(join(env.JAVA_HOME,'bin','java'),[
    '-Xmx256m','-XX:ActiveProcessorCount=2',
    '-Dloader.path='+resolve('backend/target-gate/test-classes'),
    '-Dloader.main=in.krikbuzz.live.realtime.CommitBarrier',
    '-cp',resolve('backend/target-gate/live-0.0.1-SNAPSHOT.jar'),
    'org.springframework.boot.loader.launch.PropertiesLauncher',phase
  ],{windowsHide:true,env:{...env,SPRING_PROFILES_ACTIVE:'gate',
    MYSQL_HOST:'127.0.0.1',REDIS_HOST:'127.0.0.1',SIMULATION_ENABLED:'false',
    AI_MODE:'MOCK',AI_EXTERNAL_ENABLED:'false',JWT_SECRET:env.COMPOSE_JWT_SECRET},
    stdio:['ignore','pipe','pipe']})
  let paused=false
  const failures=new Set()
  for(const input of [child.stdout,child.stderr]) createInterface({input}).on('line', line=>{
    if(line==='GATE_BARRIER_'+phase) paused=true
    const name=line.match(/(?:Caused by: |Exception in thread "main" )([\w.]+)/)
    if(name) failures.add(name[1])
  })
  try {
    await until(()=>{
      if(child.exitCode!==null) throw Error('Worker exited '+[...failures].join(','))
      return paused
    },45000)
  } finally {
    if(child.exitCode===null) {
      const stopped=once(child,'exit')
      child.kill('SIGKILL')
      await stopped
    }
  }
}
try {
  await until(()=>readers.every(r=>r.ready))
  await crash('before')
  await sleep(600)
  for(const r of readers) assert.equal(r.balls.length,0)
  assert.equal((await read(9082)).length,initial)
  await crash('after')
  await until(()=>readers.every(r=>r.balls.length===1))
  assert.deepEqual(readers[0].balls,readers[1].balls)
  assert.equal((await read(9081)).length,initial+1)
  const login=await fetch(route(9081,'auth/login'),{method:'POST',headers:{'Content-Type':'application/json'},
    body:JSON.stringify({email:env.COMPOSE_ADMIN_EMAIL,password:env.COMPOSE_ADMIN_PASSWORD})})
  assert.equal(login.status,200)
  const token=(await login.json()).token
  await sleep(2100)
  const results=await Promise.all(Array.from({length:20},async(_,i)=>{
    const res=await fetch(route(9081+i%2,'matches/demo/simulate'),{method:'POST',headers:{Authorization:'Bearer '+token}})
    assert.equal(res.status,200)
    return res.json()
  }))
  assert.equal(results.filter(r=>r.advanced).length,1)
  assert.ok(results.every(r=>r.seq===initial+2))
  await until(()=>readers.every(r=>r.balls.length===2))
  assert.equal((await read(9082)).length,initial+2)
  console.log('D1 PASS: uncommitted tick rolled back, committed tick recovered without publication, 1/20 due ticks advanced')
} finally { readers.forEach(r=>r.socket.close()) }
