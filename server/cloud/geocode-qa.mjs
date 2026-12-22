import assert from 'node:assert/strict';
import {createWorker} from './worker.mjs';
const origin='https://drive.example.org';
let calls=0,mode='available',rate=true,budget=true;
const env={PUBLIC_ORIGIN:origin,TOMTOM_API_KEY:'fake-only',
 DRIVE_CLIENT_RATE:{limit:async({key})=>{assert.equal(key,'geocode:192.0.2.1');return {success:rate};}},
 DRIVE_QUOTA:{idFromName:name=>{assert.equal(name,'geocode');return name;},get:()=>({fetch:async(url)=>{assert.equal(new URL(url).pathname,'/geocode');return new Response(null,{status:budget?204:429});}})}
};
const w=createWorker({fetcher:async(url,opts)=>{
 calls++;
 const u=new URL(url);
 assert.equal(u.origin,'https://api.tomtom.com');
 assert.equal(u.pathname,'/maps/orbis/places/geocode');
 assert.deepEqual([...u.searchParams],[['query','Rua fictícia, Lisboa'],['maxResults','5'],['countryCodesIso2','PT,ES']]);
 assert.equal(opts.headers['TomTom-Api-Version'],'2');
 assert.equal(opts.headers['TomTom-Api-Key'],'fake-only');
 assert.equal(opts.headers['Accept-Language'],'en-GB');
 assert.equal(opts.headers.Attributes,'results');
 assert.equal(opts.redirect,'error');
 if(mode==='blocked')return new Response('Do not return this internal detail',{status:401});
 if(mode==='empty')return Response.json({results:[]});
 return Response.json({results:[
  {title:'Rua fictícia',position:{type:'Point',coordinates:[-9.14,38.72]},address:{countryCodeIso2:'PT',private:'do not return'}},
  {title:'Ignored',position:{type:'Point',coordinates:[0,0]},address:{countryCodeIso2:'FR'}}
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
