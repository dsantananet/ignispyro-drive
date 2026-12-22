import assert from 'node:assert/strict';
import {createOfficialFireSnapshot,publicRows} from './fire-fogos.mjs';
import {createWorker} from './worker.mjs';
let time=Date.parse('2026-12-22T13:00:00Z');
const start=time,base='https://api.fogos.pt/v2/incidents/active';
const row={active:true,isFire:true,natureza:'Mato',naturezaCode:'3103',status:'Em curso',id:'qa-only',
 lat:39.123499,lng:-7.324499,updated:{date:'2026-12-22 12:53:00.000000',timezone:'Europe/Lisbon',timezone_type:3},dateTime:{date:'2026-12-22 09:30:00.000000',timezone:'UTC',timezone_type:3},
 address:'Must not leak',phone:'Must not leak',icnf:'Must not leak',kml:'https://third-party.invalid/file'};
const prevention={...row,natureza:'Prevenção a Queimadas',naturezaCode:'4335',id:'qa-prevention',status:'Despacho de 1º Alerta'};
assert.deepEqual(publicRows([prevention],time),{accepted:[],invalid:0});
assert.deepEqual(publicRows([{...row,active:false},{...row,isFire:false},{...row,status:'Encerrada'}],time),{accepted:[],invalid:0});
let accepted=publicRows([row],time).accepted;
assert.equal(accepted.length,1);
assert.equal(accepted[0].properties.updatedAt,'2026-12-22T12:53:00.000Z');
assert.equal(accepted[0].properties.reportedAt,'2026-12-22T09:30:00.000Z');
assert.equal(publicRows([{...row,updated:{date:'2026-12-22 12:53:00',timezone:'Unknown'}}],time).invalid,1);
assert.deepEqual(accepted[0].geometry.coordinates,[-7.324,39.123]);
assert.deepEqual(Object.keys(accepted[0].properties),['id','status','statusLabel','kind','locationType','reportedAt','updatedAt']);
assert.doesNotMatch(JSON.stringify(accepted),/Must not leak|third-party|4335/);
assert.equal(publicRows([{...row,updated:'2026-12-22 12:53:00'}],time).invalid,1);
assert.equal(publicRows([{...row,updated:'2026-12-22T00:53:00Z'}],time).invalid,1);
const mem={storage:{get:async()=>mem.snap,put:async(k,v)=>{assert.equal(k,'fogos-active-rural-v1');mem.snap=v;}}};
const env={FOGOS_PT_ENABLED:'on',FOGOS_PT_API_KEY:'synthetic-fixture-key'};
const calls=[];let phase='prevention';
const fixture=(data,page=1,totalPages=1,totalItems=data.length)=>Response.json({success:true,
 paginator:{currentPage:page,totalPages,totalItems,perPage:1000,next:'https://third-party.invalid/file'},data});
const fetcher=async (u,o)=>{
 calls.push(u);assert.equal(o.method,'GET');assert.equal(o.redirect,'error');
 assert.equal(o.headers['X-API-Key'],'synthetic-fixture-key');assert.equal(o.headers['User-Agent'],'IGNISPYRO-Drive');
 assert.ok([base,base+'?page=2',base+'?page=3'].includes(u));
 if(phase==='prevention')return fixture([prevention]);
 if(phase==='down')return new Response('Must not leak',{status:401});
 return u===base?fixture([row],1,2,2):fixture([{...row,id:'qa-2',status:'Em resolução'}],2,2,2);
};
const run=r=>new Request('https://quota.internal/fire-fogos-v1',{method:r});
const snap=createOfficialFireSnapshot(mem,env,{fetcher,now:()=>time});
assert.equal((await snap(run('POST'))).status,405);
const [a,b]=await Promise.all([snap(run('GET')),snap(run('GET'))]);
assert.equal(a.status,200);assert.equal(b.status,200);assert.equal(calls.length,1);
assert.deepEqual((await a.json()).features,[]);
phase='good';time+=179000;
assert.deepEqual((await (await snap(run('GET'))).json()).features,[]);assert.equal(calls.length,1);
time+=1000;
const paged=await (await snap(run('GET'))).json();assert.equal(paged.status,'available');
assert.equal(paged.features.length,2);
assert.deepEqual(calls,[base,base,base+'?page=2']);
assert.equal(paged.sources.confirmedIgnitions.status,'unavailable');
assert.equal(paged.sources.activeBurnedAreas.status,'unavailable');
assert.equal(paged.sources.associatedConfirmedRoadClosures.status,'unavailable');
time+=180000;phase='down';
const stale=await snap(run('GET'));assert.equal(stale.status,503);
assert.equal((await stale.clone().json()).status,'stale');assert.doesNotMatch(await stale.text(),/qa-only|Must not leak|synthetic-fixture/);
const host='https://drive.ignispyro.pt';
const r=(path,method='GET')=>new Request(host+path,{method,headers:{'CF-Connecting-IP':'192.0.2.1'}});
const configured={...env,PUBLIC_ORIGIN:host,DRIVE_CLIENT_RATE:{limit:async()=>({success:true})},
 DRIVE_QUOTA:{idFromName:n=>n,get:n=>({fetch:async r=>{
  assert.equal(n,'drive-fogos-active-v1-only');
  assert.equal(r.headers.get('CF-Connecting-IP'),null);assert.equal(r.headers.get('X-API-Key'),null);
  return Response.json({status:'proxy-mocked'});
 }})}};
const w=createWorker({fetcher:()=>{throw Error('No external test requests');}});
assert.equal((await w.fetch(r('/api/fires/official'),{})).status,503);
assert.equal((await w.fetch(r('/api/fires/official?lat=38'),configured)).status,422);
assert.equal((await w.fetch(r('/api/fires/official','POST'),configured)).status,405);
assert.equal((await w.fetch(r('/api/fires/official'),configured)).status,200);
assert.ok(time>start);
console.log('PASS Fogos.pt: rural codes, prevention excluded, private fields redacted, TTL, bounded same-host pagination, stale and gated API.');
