'use strict'
const assert=require('node:assert/strict'),fs=require('node:fs'),path=require('node:path')
const {spawn}=require('node:child_process'),{once}=require('node:events'),{createInterface}=require('node:readline')
const {createHash}=require('node:crypto')
const {BotClient}=require('../connected-bots/bot-client.cjs')
const {minecraft}=require('../connected-bots/protocol.cjs')
const root=path.resolve(process.argv[2]||'build/qa-1.0.1')
const d06Only=process.env.NOCTURNE_QA_MODE==='d06'
const jar=path.join(root,'plugins/Nocturne-1.0.1-dev.jar')
assert.equal(createHash('sha256').update(fs.readFileSync(jar)).digest('hex'),process.env.NOCTURNE_QA_SHA?.toLowerCase())
const stamp=new Date().toISOString().replace(/[^0-9]/g,''),log=fs.createWriteStream(path.join(root,'paper-'+stamp+'.log'),{flags:'wx'})
const clients=new Map(),spawns=new Map(),destroyed=new Map(),seen=new Set()
let paper,failure,stopping=false,passed=false,clicks=0
const delay=ms=>new Promise(r=>setTimeout(r,ms))
function stop(e){failure ||=e;if(stopping||!paper)return;stopping=true;paper.stdin.write('stop\n');setTimeout(()=>{if(paper.exitCode===null)paper.kill()},25000).unref()}
async function connect(){
  for(let i=1;i<=8;i++){
    const name='QA'+String(i).padStart(2,'0');spawns.set(name,new Set());destroyed.set(name,new Set())
    const user=new BotClient(name,25661,path.join(root,'unused-profiles'),{localOffline:true,createClient(options){
      const c=minecraft.createClient(options)
      c.on('spawn_entity',p=>spawns.get(name).add(p.entityId))
      c.on('entity_destroy',p=>p.entityIds.forEach(id=>destroyed.get(name).add(id)))
      c.on('end',()=>{if(!stopping)stop(new Error('Disconnected '+name))})
      return c
    }})
    clients.set(name,user);user.connect();await delay(150)
  }
}
async function input(kind,c){
  const user=clients.get(c.name);assert.ok(user)
  if(kind==='CLICK'){
    // A previous auto-opened view can have the same title. Let the new window
    // and its contents arrive before choosing its current network container id.
    await delay(150)
    const until=Date.now()+2500
    while((!user.window?.ready||user.window.title!==c.title||!user.window.items[c.slot]?.itemCount)&&Date.now()<until)await delay(25)
    assert.ok(user.window?.ready);assert.equal(user.window.title,c.title)
    user.execute({id:c.id,kind:'click',windowId:user.window.id,title:c.title,slot:c.slot,button:0});assert.equal(user.error,null);clicks++
  }else if(kind==='AIM'){
    const dx=c.x-user.position.x,dy=c.y-(user.position.y+1.62),dz=c.z-user.position.z
    const yaw=-Math.atan2(dx,dz)*180/Math.PI,pitch=-Math.atan2(dy,Math.hypot(dx,dz))*180/Math.PI
    user.play('look',{yaw,pitch,flags:{onGround:true,hasHorizontalCollision:false}});user.play('tick_end',{})
  }else if(kind==='SWAP'){
    // 26.3 maps SWAP_ITEM_WITH_OFFHAND to action ordinal 7 (6 is RELEASE_USE_ITEM).
    user.play('block_dig',{status:7,location:{x:0,y:0,z:0},face:0,sequence:++user.sequence});user.play('tick_end',{})
  }else if(kind==='PUNCH'){user.play('punch',{});user.play('tick_end',{})}
  console.log('QA101_WIRE '+kind+' '+JSON.stringify(c))
}
async function audience(c){
  await delay(180)
  for(const [name,ids] of spawns){
    assert.equal(ids.has(c.clue),name==='QA02','clue packet '+name)
    for(const id of c.fragment)assert.equal(ids.has(id),name==='QA01','fragment packet '+name)
  }
  seen.add('PACKET_AUDIENCE_OK');console.log('QA101 PACKET_AUDIENCE_OK clue=wolf fragment=girl other_clients=6')
}
async function run(){
  paper=spawn('C:/Program Files/JetBrains/CLion 2026.2.3.1/jbr/bin/java.exe',['-Xms512M','-Xmx1536M','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-Dterminal.jline=false','-Dterminal.ansi=false','-Dnocturne.localOfflineBots=true','-Dnocturne.acceleratedTest=true','-Dnocturne.qa.d06Only='+d06Only,'-Dpaper.disablePluginRemapping=true','-jar','paper.jar','--nogui'],{cwd:root,windowsHide:true,stdio:['pipe','pipe','pipe']})
  const deadline=setTimeout(()=>stop(new Error('QA timeout')),450000)
  paper.on('error',stop)
  createInterface({input:paper.stdout}).on('line',line=>{
    log.write(line+'\n')
    if(line.includes('Could not load plugin') || line.includes('Error occurred while enabling FinalizationProbe'))stop(new Error(line))
    if(line.includes('Done (')&&clients.size===0)connect().catch(stop)
    const match=line.match(/QA101 (.*)/);if(!match)return
    console.log(line)
    const command=match[1].match(/^(CLICK|AIM|SWAP|PUNCH|AUDIENCE) (\{.*\})/)
    if(command){const c=JSON.parse(command[2]);(command[1]==='AUDIENCE'?audience(c):input(command[1],c)).catch(stop)}
    if(match[1].startsWith('FAILED'))stop(new Error(match[1]))
    if(/^(APPOINTMENT_OK|SPIRITISM_OK|EVENT_OK|VARIANTS_OK|D06_PAUSE_OK|D06_EXPIRY_OK|D06_DISCOVERY_OK)/.test(match[1]))seen.add(match[1].split(' ')[0])
    if(match[1].startsWith('PASSED')){passed=true;stopping=true}
  })
  paper.stderr.pipe(log,{end:false})
  const [code,signal]=await once(paper,'close');stopping=true;clearTimeout(deadline)
  for(const user of clients.values())user.disconnect();log.end()
  fs.writeFileSync(path.join(root,'result-'+stamp+'.json'),JSON.stringify({code,signal,passed,clicks,seen:[...seen],failure:failure?.message,jarSha256:process.env.NOCTURNE_QA_SHA,humanCollective:false},null,2)+'\n')
  if(failure)throw failure
  assert.equal(code,0);assert.ok(passed);assert.equal(clicks,d06Only?0:6);assert.equal(seen.size,d06Only?4:8)
  console.log('QA101_PROTOCOL_PASSED '+JSON.stringify({code,clicks,seen:[...seen],humanCollective:false}))
}
run().catch(e=>{stop(e);console.error(e.stack);process.exitCode=1})
