import assert from 'node:assert/strict';
import {normalizeOSRM,navigationFix,fetchRoute,formattedDistance} from '../dist/routing.mjs';
import {handleRoute} from './worker.mjs';
const a=[-7.5,39.82],b=[-7.495,39.823],c=[-7.49,39.828];
const mock={code:'Ok',routes:[{distance:1200,duration:210,geometry:{type:'LineString',coordinates:[a,b,c]},legs:[{steps:[
 {distance:500,name:'Rua A',maneuver:{type:'depart',location:a}},
 {distance:700,name:'Rua B',maneuver:{type:'roundabout',exit:2,location:b}},
 {distance:0,maneuver:{type:'arrive',location:c}}
]}]}]};
const route=normalizeOSRM(mock);
assert.match(route.steps[1].text,/2\.ª saída/);
assert.equal(navigationFix(route,a,12).state,'on');
assert.equal(navigationFix(route,c,12).state,'not-start');
assert.equal(navigationFix(route,[-7.4,39.86],12,0,20).state,'off');
assert.equal(navigationFix(route,b,100,0,40).state,'weak');
assert.equal(navigationFix(route,c,10,1,route.cum[1]).state,'arrived');
assert.equal(formattedDistance(49),'50 m');
assert.throws(()=>normalizeOSRM({code:'NoRoute'}));
const env={PUBLIC_ORIGIN:'https://example.test',OSRM_BASE:'https://osrm.example.test',ROUTE_RATE:{limit:async()=>({success:true})},ROUTE_GLOBAL_RATE:{limit:async()=>({success:true})}};
const req=(coords={start:a,end:c},origin=env.PUBLIC_ORIGIN)=>new Request('https://example.test/api/route',{method:'POST',headers:{origin,'content-type':'application/json','cf-connecting-ip':'192.0.2.1'},body:JSON.stringify(coords)});
assert.equal((await handleRoute(req(), {...env,OSRM_BASE:'https://routing.openstreetmap.de/routed-car'})).status,503);
assert.equal((await handleRoute(req(), {...env,ROUTE_RATE:null})).status,503);
assert.equal((await handleRoute(req(undefined,'https://unrelated.test'),env)).status,403);
assert.equal((await handleRoute(req({start:[999,90],end:a}),env)).status,400);
assert.equal((await handleRoute(req(),{...env,ROUTE_GLOBAL_RATE:{limit:async()=>({success:false})}})).status,429);
const proxyMock=async url=>{
 assert.equal(url.origin,'https://osrm.example.test');
 assert.equal(url.pathname,'/route/v1/driving/-7.50000,39.82000;-7.49000,39.82800');
 assert.equal(url.searchParams.get('steps'),'true');
 return Response.json(mock);
};
assert.deepEqual((await (await handleRoute(req(),env,proxyMock)).json()).routes[0].geometry.coordinates,[a,b,c]);
assert.equal((await handleRoute(req(),env,async()=>Response.json({code:'NoRoute'}))).status,422);
const result=await fetchRoute(a,c,{fetcher:async(url,settings)=>{
 assert.equal(url,'/api/route');assert.equal(settings.method,'POST');
 assert.equal(settings.cache,'no-store');
 return handleRoute(req(),env,proxyMock);
}});
assert.equal(result.distance,1200);
await assert.rejects(()=>fetchRoute(a,c,{fetcher:async()=>new Response('<html>',{headers:{'content-type':'text/html'}})}),/ainda não está/);
console.log('PASS parser, Portuguese instructions, GPS, proxy safeguards, frontend request and unavailable fallback');
