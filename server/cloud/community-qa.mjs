import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';
import {communityData,cleanupCommunity} from './community.mjs';
import {createWorker,DriveQuota} from './worker.mjs';
const origin='https://drive.ignispyro.pt';
const endpoint=origin+'/api/community/reports';
const active=new Map();
const objects=new Map();
const originRequest=(url,method='GET',body,extra={})=>new Request(url,{
 method,headers:{'cf-connecting-ip':'192.0.2.1',Origin:origin,...(body===undefined?{}:{'content-type':'application/json'}),...extra},body:body===undefined?undefined:JSON.stringify(body)
});
const ctx=()=>{
 const db=new DatabaseSync(':memory:');
 const api={exec:(sql,...values)=>{
   const stmt=db.prepare(sql),normalized=values.map(v=>v instanceof ArrayBuffer?new Uint8Array(v):v);
   return /^(SELECT)|RETURNING/.test(sql)?stmt.all(...normalized):[stmt.run(...normalized)];
 }};
 let alarm=null;
 return {db,storage:{sql:api,getAlarm:async()=>alarm,setAlarm:async n=>{alarm=n;}}};
};
const get=id=>{
 if(!objects.has(id)){
  const state=ctx();
  objects.set(id,{state,durable:new DriveQuota(state)});
 }
 return objects.get(id);
};
const binding={idFromName:n=>n,get:id=>({fetch:async r=>{
  const q=get(id);
  if(new URL(r.url).pathname==='/community-v1'){
   const forwarded=JSON.stringify([...r.headers]);
   assert.doesNotMatch(forwarded,/CF-Connecting-IP|192\.0\.2\.1|Authorization/i);
  }
  return q.durable.fetch(r);
}})};
const rate={limit:async({key})=>{active.set(key,(active.get(key)||0)+1);return {success:true};}};
const deny={limit:async()=>({success:false})};
const env={COMMUNITY_REPORTS_ENABLED:'on',PUBLIC_ORIGIN:origin,DRIVE_QUOTA:binding,DRIVE_CLIENT_RATE:rate,COMMUNITY_WRITE_RATE:rate};
const worker=createWorker({fetcher:()=>{throw Error('Community must not use a provider');}});
const hit=(method='GET',body,conf=env,qs='')=>worker.fetch(originRequest(endpoint+qs,method,body),conf);
const bbox='?bbox=-10,35,5,45';
assert.equal((await hit('GET',undefined,{},bbox)).status,503);
assert.equal((await hit()).status,422);
assert.equal((await hit('GET',undefined,env,'?bbox=-180,-90,180,90')).status,422);
assert.equal((await hit('GET',undefined,{...env,DRIVE_CLIENT_RATE:deny},bbox)).status,429);
assert.equal((await hit('POST',{consent:true},{...env,COMMUNITY_WRITE_RATE:deny})).status,429);
assert.equal((await worker.fetch(originRequest(endpoint,'POST',{}, {Origin:'https://other.invalid'}),env)).status,403);
assert.equal((await hit('POST',{type:'accident',lon:-9.1375,lat:38.7212,consent:true,name:'fake'})).status,422);
assert.equal((await hit('POST',{type:'accident',lon:30,lat:40,consent:true})).status,422);
assert.equal((await hit('POST',{type:'accident',lon:-9.1375,lat:38.7212,consent:false})).status,422);
assert.equal((await hit('POST',{spam:'x'.repeat(500)})).status,413);
const data={type:'accident',lon:-9.137534128,lat:38.72122617,consent:true};
const write=await hit('POST',data);assert.equal(write.status,201);
const {report,deleteToken}=await write.json();const {id}=report;
assert.equal(report.status,'unconfirmed');assert.equal(report.lon,-9.1375);
assert.equal(Date.parse(report.expiresAt)-Date.parse(report.createdAt),3600000);
const dup=await hit('POST',{...data,lon:-9.1367});
const d=await dup.json();assert.equal(dup.status,200);assert.equal(d.report.id,id);
assert.equal(d.report.expiresAt,report.expiresAt);assert.equal(d.deleteToken,undefined);
let list=await (await hit('GET',undefined,env,bbox)).json();assert.deepEqual(list.reports,[report]);
assert.deepEqual((await (await hit('GET',undefined,env,'?bbox=-9,39,-7,42')).json()).reports,[]);
assert.equal((await hit('DELETE',{id,deleteToken:crypto.randomUUID()})).status,404);
assert.equal((await hit('DELETE',{id,deleteToken})).status,204);
assert.deepEqual((await (await hit('GET',undefined,env,bbox)).json()).reports,[]);
const forModerator=await (await hit('POST',{...data,type:'hazard'})).json();
assert.equal((await worker.fetch(originRequest(endpoint,'DELETE',{id:forModerator.report.id},{Authorization:'Bearer moderator-fixture'}),{...env,COMMUNITY_MODERATION_TOKEN:'moderator-fixture'})).status,204);
const slowed=await hit('POST',{...data,type:'slow'});assert.equal(slowed.status,201);
const slowedDTO=await slowed.json();
assert.equal(slowedDTO.report.type,'slow');
assert.equal(Date.parse(slowedDTO.report.expiresAt)-Date.parse(slowedDTO.report.createdAt),3600000);
const previousJam=await hit('POST',{...data,type:'jam'});assert.equal(previousJam.status,201);
const jamDTO=await previousJam.json();assert.equal(jamDTO.report.type,'jam');
const shoulder=await hit('POST',{...data,type:'shoulder_vehicle'});assert.equal(shoulder.status,201);
const shoulderDTO=await shoulder.json();assert.equal(shoulderDTO.report.type,'shoulder_vehicle');
assert.equal(Date.parse(shoulderDTO.report.expiresAt)-Date.parse(shoulderDTO.report.createdAt),3600000);
const visitor=await (await worker.fetch(new Request(endpoint+bbox,{headers:{'CF-Connecting-IP':'192.0.2.2'}}),env)).json();
assert.deepEqual(visitor.reports.map(x=>x.type).sort(),['jam','shoulder_vehicle','slow']);
assert.ok(visitor.reports.every(x=>x.status==='unconfirmed'&&!Object.hasOwn(x,'deleteToken')));
await hit('DELETE',{id:slowedDTO.report.id,deleteToken:slowedDTO.deleteToken});
await hit('DELETE',{id:jamDTO.report.id,deleteToken:jamDTO.deleteToken});
await hit('DELETE',{id:shoulderDTO.report.id,deleteToken:shoulderDTO.deleteToken});
const friend=get('drive-community-v1-only');
const quota=get('routes');
const reserveReq=new Request('https://quota.internal/routes',{method:'POST'});
assert.equal((await quota.durable.fetch(reserveReq)).status,204);
assert.equal(quota.state.db.prepare("SELECT name FROM sqlite_master WHERE name='community_reports'").get(),undefined);
assert.equal(friend.state.db.prepare('SELECT COUNT(*) AS n FROM counter').get().n,0);
const start=1_000_000;
const internal=(data,at)=>communityData(new Request('https://quota.internal/community-v1',{
 method:'POST',body:JSON.stringify(data)
}),friend.state,friend.state.storage.sql,at);
const temp=await (await internal({kind:'post',type:'jam',lon:-9.1,lat:38.7},start)).json();
assert.equal((await (await internal({kind:'list',bbox:[-10,35,5,45]},start+3_600_000)).json()).reports.length,0);
await cleanupCommunity(friend.state,friend.state.storage.sql,start+3_600_000);
assert.equal(friend.state.db.prepare('SELECT id FROM community_reports WHERE id=?').get(temp.report.id),undefined);
assert.ok([...active.keys()].some(k=>k.startsWith('community-v1:GET:')));
console.log('PASS community HTTP, consent, expiry/deletion, dedup, bbox, rate guards, storage separation, no personal data in payload, no supplier calls (SQLite local).');
