import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';
import {createWorker} from './worker.mjs';
import {makeFeedbackData,validateFeedback} from './feedback.mjs';
const hosted='https://drive.example.org',db=new DatabaseSync(':memory:');
const sql={exec(q,...args){const s=db.prepare(q);return /^SELECT/i.test(q)?s.all(...args):(s.run(...args),[]);}};
let ticks=Date.UTC(2026,11,22),alarm=null,permit=true,kv=new Map();
const storage={
 transactionSync(fn){db.exec('BEGIN');try{const p=fn();db.exec('COMMIT');return p;}catch(e){db.exec('ROLLBACK');throw e;}},
 async put(k,v){kv.set(k,v);},async getAlarm(){return alarm;},async setAlarm(t){alarm=t;}
};
const data=makeFeedbackData({storage},sql,{now:()=>ticks});
const worker=createWorker({fetcher:async()=>{throw Error('unexpected network');}});
const base={ratings:{interface:4,gps:null,navigation:4,alerts:null,overall:5},suggestion:'Melhorar o contraste.',client:'android',version:'0.3.17-beta.1',submissionId:'bf25f29b-4c0f-44ec-bc71-ac62a78e4464'};
const env={PUBLIC_ORIGIN:hosted,FEEDBACK_ENABLED:'on',
 FEEDBACK_WRITE_RATE:{async limit({key}){assert.match(key,/^[a-f0-9]{64}$/);return {success:permit};}},
 DRIVE_QUOTA:{idFromName(name){assert.equal(name,'private-feedback');return name;},get(){return {async fetch(url,opts){
  if(new URL(url).pathname==='/internal/private-feedback-summary'){
   assert.equal(opts.headers.Authorization,undefined);return data.summary(new Request(url,opts));
  }
  assert.equal(new URL(url).pathname,'/internal/private-feedback');
  assert.equal(opts.headers['CF-Connecting-IP'],undefined);
  assert.deepEqual(Object.keys(JSON.parse(opts.body)).sort(),Object.keys(base).sort());
  return data.collect(new Request(url,opts));
 }}}}
};
const req=(value=base,opt={})=>worker.fetch(new Request(hosted+(opt.path||'/api/feedback'),{method:opt.method||'POST',headers:{'Content-Type':'application/json','CF-Connecting-IP':'192.0.2.52',...(opt.origin?{Origin:opt.origin}:{})},...(opt.method==='GET'?{}:{body:JSON.stringify(value)})}),opt.env||env);
for(const v of [{...base,ratings:{...base.ratings,overall:null}},{...base,ratings:{...base.ratings,gps:6}},{...base,coords:[1,2]},
 {...base,suggestion:'email@example.com'},{...base,suggestion:'Ligar 912 345 678'},{...base,suggestion:'38.716255,-9.438927'},
 {...base,suggestion:'x'.repeat(501)}]){assert.equal(validateFeedback(v),null);assert.equal((await req(v)).status,400);}
assert.equal((await req(base,{method:'GET'})).status,405);assert.equal((await req(base,{path:'/api/feedback/export',method:'GET'})).status,404);
assert.equal((await req(base,{path:'/internal/private-feedback',method:'GET'})).status,404);
assert.equal((await req(base,{origin:'https://other.example'})).status,403);
assert.equal((await req(base,{env:{...env,FEEDBACK_ENABLED:'off'}})).status,503);
let r=await req();assert.equal(r.status,201);assert.deepEqual(await r.json(),{status:'accepted'});assert.equal(r.headers.get('Cache-Control'),'no-store');
r=await req();assert.equal(r.status,200);assert.deepEqual(await r.json(),{status:'accepted',duplicate:true});
permit=false;assert.equal((await req()).status,429);permit=true;
const rows=sql.exec('SELECT * FROM feedback');
assert.equal(rows.length,1);assert.deepEqual(Object.keys(rows[0]),['id','day','ratings','suggestion','client','version']);assert.equal(rows[0].suggestion,base.suggestion);
assert.ok(alarm>ticks);assert.equal(kv.get('private_feedback_store'),true);
const token='only-used-in-tested-fixture-1234567890abcde';
const summary=(auth,hasSecret=true,payload={})=>worker.fetch(new Request(hosted+'/api/admin/feedback/summary',{method:'POST',
 headers:{'Content-Type':'application/json',Authorization:'Bearer '+auth},body:JSON.stringify(payload)}),{...env,...(hasSecret?{FEEDBACK_ADMIN_TOKEN:token}:{})});
assert.equal((await summary(token,false)).status,404);
assert.equal((await summary('wrong')).status,404);
r=await summary(token);assert.equal(r.status,200);const aggregate=await r.json();
assert.deepEqual(aggregate.ratings.overall,{count:1,average:5});
assert.deepEqual(aggregate.ratings.gps,{count:0,average:null});
assert.equal(aggregate.suggestions,undefined);
assert.deepEqual((await (await summary(token,true,{includeSuggestions:true})).json()).suggestions,[base.suggestion]);
assert.doesNotMatch(JSON.stringify(aggregate),new RegExp(base.submissionId));
const today=Math.floor(ticks/86400000);
for(let n=0;n<99;n++)sql.exec('INSERT INTO feedback VALUES(?,?,?,?,?,?)','test_'+n,today,'{}','','web','0.3.17-beta.1');
assert.equal((await req({...base,submissionId:'30db1559-1baf-4e31-b467-3ca51ba8147e'})).status,429);
ticks+=90*86400000;await data.expire();assert.equal(sql.exec('SELECT * FROM feedback').length,0);
console.log('PASS feedback: explicit POST, ratings enum, input redaction, no public inspection, quota, opt-out, UUID replay, private persistence and retention.');
