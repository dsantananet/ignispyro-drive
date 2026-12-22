import test from 'node:test';
import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';
import {readFileSync} from 'node:fs';
import {makeWorker} from '../src/worker.mjs';

const user='0f328c9d-cac1-4b9d-9e03-59b82acf543a';
const user2='4b047f20-3fe6-445a-a1c8-893abb0f0060';
const mod='a21782fd-0999-48c6-85a3-27bb7176b813';
const origin='https://drive.example.com';
const report='/api/community/reports';
const incidents='/api/community/incidents';
const queue='/api/community/moderation/queue';
const A='a'.repeat(64),B='b'.repeat(64);
const known={category:'road_obstruction',lat:39.822941,lon:-7.491221};
const migration=readFileSync(new URL('../migrations/0001_incidents.sql',import.meta.url),'utf8');

function fixture(){
 const db=new DatabaseSync(':memory:');
 db.exec(migration);
 const adapter = {
  prepare(sql){return {bind(...args){const stmt=db.prepare(sql);return {
   async first(){return stmt.get(...args)??null;},async all(){return {results:stmt.all(...args)};},
   execute(){return stmt.run(...args);},
  };}};},
  async batch(statements){db.exec('BEGIN');try{
   const r=statements.map(x=>x.execute());db.exec('COMMIT');return r;
  }catch(e){db.exec('ROLLBACK');throw e;}},
 };
 let now=3600*499999+123;
 const env={COMMUNITY_ENABLED:'on',DB:adapter,COMMUNITY_ORIGIN:origin,REPORT_AUD:A,MODERATOR_AUD:B,RATE_HMAC_SECRET:'test-only-not-a-real-secret-EXACTLY'};
 const worker=makeWorker({clock:()=>now});
 const ctx=(aud,id)=>({access:{aud,getIdentity:async()=>({user_uuid:id,email:'metadata-not-for-persistence@example.com'})}});
 const userCtx=ctx(A,user),moderator=ctx(B,mod);
 function send(path,{body,method=body===undefined?'GET':'POST',type='application/json',auth={},headers={},url=origin}={}){
  return worker.fetch(new Request(url+path,{method,headers:{Origin:origin,'Content-Type':type,...headers},
    body:body===undefined?undefined:typeof body==='string'?body:JSON.stringify(body)}),env,auth);
 }
 return {db,env,worker,send,userCtx,moderator,ctx,advance(seconds){now+=seconds;},now(){return now;}};
}

test('disabled and partial configuration fail closed',async()=>{
 const x=fixture();x.env.COMMUNITY_ENABLED='off';
 assert.equal((await x.send(incidents)).status,503);
 x.env.COMMUNITY_ENABLED='on';x.env.MODERATOR_AUD=A;
 assert.equal((await x.send(incidents)).status,503);
});
test('public read excludes pending, rejected and expired, exposes no exact position or identity',async()=>{
 const x=fixture();
 const r=await x.send(report,{body:known,auth:x.userCtx});assert.equal(r.status,202);
 const p=await r.json();assert.equal(p.state,'pending');
 assert.deepEqual((await (await x.send(incidents)).json()).items,[]);
 const q0=await x.send(queue,{auth:x.moderator});
 const pending=(await q0.json()).items[0];assert.equal(pending.lat,39.82);assert.equal(pending.lon,-7.49);
 const yes=await x.send('/api/community/moderation/'+p.id,{auth:x.moderator,body:{decision:'approve'}});
 assert.equal(yes.status,200);
 const feed=await x.send(incidents);
 assert.equal(feed.headers.get('Cache-Control'),'no-store');
 assert.equal(feed.headers.get('Access-Control-Allow-Origin'),null);
 const body=await feed.json();
 assert.deepEqual(body.items[0],{id:p.id,category:known.category,lat:39.82,lon:-7.49,
  expiresAt:p.expiresAt,source:'community',status:'moderated'});
 const raw=x.db.prepare('select * from incidents').get();
 assert.equal('reporter' in raw,false);assert.equal(JSON.stringify(raw).includes('39.822941'),false);
 assert.equal(x.db.prepare('select count(*) AS n from incident_intake').get().n,0);
 x.advance(3600);
 assert.deepEqual((await (await x.send(incidents)).json()).items,[]);
 assert.equal((await x.send('/api/community/moderation/'+p.id,{auth:x.moderator,body:{decision:'reject'}})).status,409);
});
test('client headers and unsigned JWT-shaped inputs cannot authenticate and wrong audiences cannot moderate',async()=>{
 const x=fixture();
 assert.equal((await x.send(report,{body:known,headers:{'Cf-Access-Authenticated-User-Email':'admin@x.dev',
   'Cf-Access-Jwt-Assertion':'e30.e30.unsigned','X-User-Id':user}})).status,403);
 assert.equal((await x.send(report,{body:known,auth:x.ctx(B,user)})).status,403);
 assert.equal((await x.send(report,{body:known,auth:x.ctx([A,B],user)})).status,403);
 assert.equal((await x.send(report,{body:known,auth:x.ctx(A,'not-a-human-user-uuid')})).status,403);
 assert.equal((await x.send(queue,{auth:x.userCtx})).status,403);
 assert.equal((await x.send(queue,{auth:x.ctx(A,mod)})).status,403);
 assert.equal((await x.send(report,{body:known,auth:{access:{aud:A,getIdentity:async()=>{throw Error('provider')}}}})).status,403);
});
test('origin, methods, queries, allowlisted fields, size, parser and bounds',async()=>{
 const x=fixture();
 assert.equal((await x.send(report,{body:known,auth:x.userCtx,headers:{Origin:'https://other.invalid'}})).status,403);
 assert.equal((await x.send(report,{body:known,auth:x.userCtx,type:'text/plain'})).status,415);
 assert.equal((await x.send(report,{body:'{',auth:x.userCtx})).status,400);
 assert.equal((await x.send(report,{body:'{'+ 'a'.repeat(520),auth:x.userCtx})).status,413);
 assert.equal((await x.send(report,{body:known,auth:x.userCtx,headers:{'Content-Length':'99999'}})).status,413);
 for(const body of [{...known,message:'not admitted'}, {...known,category:'wildfire_confirmed'},
                    {...known,lat:'39.82'},{...known,lon:-110},{...known,lat:0}]){
  assert.equal((await x.send(report,{auth:x.userCtx,body})).status,422);
 }
 assert.equal((await x.send(incidents+'?dump=1')).status,400);
 const preflight=await x.send(report,{method:'OPTIONS'});
 assert.equal(preflight.status,405);assert.equal(preflight.headers.get('Allow'),'POST');
 assert.equal((await x.send('/health')).status,404);
});
test('admission is bounded per authenticated actor and UTC hour, across requests',async()=>{
 const x=fixture();
 const batch=await Promise.all(Array.from({length:8},()=>x.send(report,{body:known,auth:x.userCtx})));
 assert.deepEqual(batch.map(x=>x.status).sort(),[202,202,202,429,429,429,429,429]);
 assert.ok(Number(batch.find(x=>x.status===429).headers.get('Retry-After'))>0);
 assert.equal((await x.send(report,{body:known,auth:x.ctx(A,user2)})).status,202);
 const oldKey=x.db.prepare("select scope from admission_rate where scope!='global' limit 1").get().scope;
 assert.match(oldKey,/^[a-f0-9]{64}$/);assert.notEqual(oldKey,user);
 x.advance(3600);
 assert.equal((await x.send(report,{body:known,auth:x.userCtx})).status,202);
 assert.equal(x.db.prepare('select count(*) AS n from admission_rate where scope=?').get(oldKey).n,1);
});
test('aggregate cap applies even to different verified users',async()=>{
 const x=fixture();
 x.db.prepare('insert into admission_rate(hour,scope,used) values(?,?,120)').run(Math.floor(x.now()/3600),'global');
 assert.equal((await x.send(report,{body:known,auth:x.userCtx})).status,429);
 assert.equal(x.db.prepare('select count(*) AS n from incidents').get().n,0);
});
test('reject, replay and lifecycle cleanup do not leak public reports',async()=>{
 const x=fixture(),r=await x.send(report,{body:known,auth:x.userCtx});
 const id=(await r.json()).id, path='/api/community/moderation/'+id;
 assert.equal((await x.send(path,{body:{decision:'approve',state:'approved'},auth:x.moderator})).status,422);
 assert.equal((await x.send(path,{body:{decision:'reject'},auth:x.moderator})).status,200);
 assert.equal((await x.send(path,{body:{decision:'approve'},auth:x.moderator})).status,409);
 assert.deepEqual((await (await x.send(incidents)).json()).items,[]);
 assert.deepEqual((await (await x.send(queue,{auth:x.moderator})).json()).items,[]);
 x.advance(7300);let job;
 await x.worker.scheduled({},x.env,{waitUntil(p){job=p;}});await job;
 for(const table of ['incidents','incident_intake','admission_rate'])
  assert.equal(x.db.prepare('select count(*) AS n from '+table).get().n,0);
});
