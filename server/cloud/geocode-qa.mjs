import assert from 'node:assert/strict';
import {createWorker} from './worker.mjs';
const origin='https://drive.example.org';
let calls=0,mode='available',rate=true,budget=true;
const env={PUBLIC_ORIGIN:origin,GEOCODE_PROVIDER:'tomtom',TOMTOM_API_KEY:'fake-only',
 DRIVE_CLIENT_RATE:{limit:async({key})=>{assert.equal(key,'geocode:192.0.2.1');return {success:rate};}},
 DRIVE_QUOTA:{idFromName:name=>{assert.equal(name,'geocode');return name;},get:()=>({fetch:async(url)=>{assert.equal(new URL(url).pathname,'/geocode');return new Response(null,{status:budget?204:429});}})}
};
const w=createWorker({fetcher:async(url,opts)=>{
 calls++;
 const u=new URL(url);
 assert.equal(u.origin,'https://api.tomtom.com');
 assert.equal(decodeURIComponent(u.pathname),'/search/2/geocode/Rua fictícia, Lisboa.json');
 assert.deepEqual([...u.searchParams],[['key','fake-only'],['limit','5'],['countrySet','PT,ES'],['language','en-GB']]);
 assert.deepEqual(opts.headers,{'Accept':'application/json'});
 assert.equal(opts.redirect,'error');
 if(mode==='blocked')return new Response('Do not return this internal detail',{status:401});
 if(mode==='empty')return Response.json({results:[]});
 return Response.json({results:[
  {position:{lon:-9.14,lat:38.72},address:{countryCode:'PT',freeformAddress:'Rua fictícia',private:'do not return'}},
  {position:{lon:0,lat:0},address:{countryCode:'FR',freeformAddress:'Ignored'}}
 ]});
}});
const req=(body={query:'Rua fictícia, Lisboa',language:'en-GB'},method='POST',browserOrigin)=>w.fetch(new Request(origin+'/api/geocode',{method,headers:{'CF-Connecting-IP':'192.0.2.1','Content-Type':'application/json',...(browserOrigin?{Origin:browserOrigin}:{})},...(method==='POST'?{body:JSON.stringify(body)}:{})}),env);
assert.equal((await req(null,'GET')).status,405);
assert.equal((await req({},'POST','https://foreign.example')).status,403);
assert.equal((await req({query:'abc',lat:38.7})).status,400);
assert.equal((await req({query:'a'.repeat(1025)})).status,400);
assert.equal(calls,0);
const valid=await req();
assert.equal(valid.status,200);assert.equal(valid.headers.get('Cache-Control'),'no-store');
assert.deepEqual(await valid.json(),{provider:'tomtom',results:[{label:'Rua fictícia',lon:-9.14,lat:38.72}]});
mode='empty';assert.deepEqual((await (await req()).json()).results,[]);
mode='blocked';const unavailable=await req();
assert.equal(unavailable.headers.get('X-Drive-Geocode'),'provider-authorization');
assert.deepEqual(await unavailable.json(),{error:'unavailable'});
rate=false;assert.equal((await req()).status,429);
rate=true;budget=false;assert.equal((await req()).status,429);
assert.equal(calls,3);
console.log('PASS POST geocode: validation, same origin/native, fixed TomTom API, no GPS, no-store, quota, redaction, empty results');
