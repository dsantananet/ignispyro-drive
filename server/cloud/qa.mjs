import assert from 'node:assert/strict';
import {createWorker,DriveQuota} from './worker.mjs';
const hosted='https://drive.example.org', tile=hosted+'/api/traffic/flow/12/1949/1571.pbf';
let pulls=0, reservations=[], bucket=new Map(), stored, work;
const mocks={
 fetcher:async (url,options)=>{
  pulls++;
  if(new URL(url).hostname==='osrm.example.org'){
   assert.equal(options.headers.Authorization,'Bearer mock-backend');
   return Response.json({code:'Ok',routes:[{distance:12}]});
  }
  assert.equal(new URL(url).hostname,'api.tomtom.com');
  assert.equal(options.headers['TomTom-Api-Key'],'mock-provider');
  return new Response('MOCK_NOT_LIVE',{headers:{'content-type':'application/vnd.mapbox-vector-tile','cache-control':'max-age=95'}});
 },
 cache:()=>({match:async()=>stored?.clone(),put:async(_,r)=>{stored=r}})
};
const b={idFromName:n=>n,get:n=>({fetch:async()=>{reservations.push(n);return new Response(null,{status:bucket.get(n)||204});}})};
const env={DRIVE_QUOTA:b,PUBLIC_ORIGIN:hosted,OSRM_BASE:'https://osrm.example.org',OSRM_ACCESS_TOKEN:'mock-backend',
 TOMTOM_TRAFFIC_API_KEY:'mock-provider',TOMTOM_EDGE_CACHE:'granted',DRIVE_CLIENT_RATE:{limit:async()=>({success:true})}};
const t=()=>new Request(tile,{headers:{'CF-Connecting-IP':'192.0.2.1'}});
const r=(origin=hosted)=>new Request(hosted+'/api/route',{method:'POST',headers:{Origin:origin,'Content-Type':'application/json','CF-Connecting-IP':'192.0.2.1'},body:JSON.stringify({start:[-3.7,40.4],end:[-7.5,39.8]})});
const w=createWorker(mocks);
assert.equal((await w.fetch(t(),{})).status,503);
assert.equal((await w.fetch(r(),{...env,OSRM_ACCESS_TOKEN:''})).status,503);
assert.equal((await w.fetch(r('https://other.example'),env)).status,403);
assert.equal((await w.fetch(t(),env,{waitUntil:p=>{work=p;}})).status,200);
await work;
assert.equal(stored.headers.get('cache-control'),'public, max-age=60');
assert.equal((await w.fetch(t(),env)).headers.get('cache-control'),'private, no-store');
assert.equal(pulls,1);
assert.deepEqual(reservations,['traffic']);
assert.equal((await w.fetch(r(),env)).status,200);
bucket.set('routes',429);
assert.equal((await w.fetch(r(),env)).status,429);
assert.equal(pulls,2);
assert.deepEqual(reservations,['traffic','routes','routes']);
let writes=0;
const ctx={storage:{sql:{exec:(statement,month,limit)=>{
 if(statement.startsWith('INSERT')) {assert.equal(limit,18000);return ++writes<=limit?[{used:writes}]:[];}
 }}}};
const quota=new DriveQuota(ctx);
for(let i=0;i<18000;i++) assert.equal((await quota.fetch(new Request('https://quota.internal/routes',{method:'POST'}))).status,204);
assert.equal((await quota.fetch(new Request('https://quota.internal/routes',{method:'POST'}))).status,429);
assert.equal((await quota.fetch(new Request('https://quota.internal/foo',{method:'POST'}))).status,404);
console.log('PASS configuration, rate/quota failures, authenticated proxy, private response, opt-in edge cache and quota semantics (mock SQL)');
