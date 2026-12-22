import assert from 'node:assert/strict';
import {pathToFileURL} from 'node:url';
import {resolve} from 'node:path';
import {createWorker,DriveQuota} from './worker.mjs';
import {normalizeTomTom} from './route-adapter.mjs';
const hosted='https://drive.example.org';
const start=[-7.5,39.8],turn=[-6.02,39.72],end=[-3.7,40.4];
const sample={routes:[{summary:{lengthInMeters:507000,travelDurationInSeconds:19400},
 legs:[{path:{type:'LineString',coordinates:[start,turn,end]}}],
 instructions:[{maneuver:'depart',routeOffsetInMeters:0,maneuverPoint:{longitude:start[0],latitude:start[1]}},
  {maneuver:'roundaboutRight',routeOffsetInMeters:138000,roundaboutExitNumber:2,
   maneuverPoint:{type:'Point',coordinates:turn},message:'Na rotunda, segunda saída.'},
  {maneuver:'arrive',routeOffsetInMeters:507000,maneuverPoint:{type:'Point',coordinates:end}}]}]};
let pulls=[],reservations=[],rateKeys=[],bucket=new Map(),storage=new Map(),waits=[];
let mode='ok', cacheControl='max-age=95',mime='application/vnd.mapbox-vector-tile';
let expectedLocale='pt-PT';
const mocks={
 fetcher:async (url,options)=>{
  const u=new URL(url);pulls.push(u.href);
  assert.equal(options.redirect,'error');
  if(u.hostname==='osrm.example.org'){
   assert.equal(options.headers.Authorization,'Bearer mock-backend');
   assert.equal(options.headers['TomTom-Api-Key'],undefined);
   return Response.json({code:'Ok',routes:[normalizeTomTom(sample)]});
  }
  assert.equal(u.hostname,'api.tomtom.com');
  assert.equal(u.search,'');assert.equal(options.headers['TomTom-Api-Key'],'mock-provider');
  assert.equal(options.headers.Authorization,undefined);
  if(u.pathname==='/maps/orbis/routing/routes/calculate'){
   assert.equal(options.headers['TomTom-Api-Version'],'3');
   assert.equal(options.headers['Accept-Language'],expectedLocale);
   assert.equal(options.headers.Attributes,'routes');
   assert.equal(options.method,'POST');
   assert.deepEqual(JSON.parse(options.body),{routePlanningLocations:{origin:{type:'Point',coordinates:start},
    destination:{type:'Point',coordinates:end}},traffic:'live',travelMode:'car',routeType:'fast',guidance:'instructions',instructionPhonetics:'ipa'});
   if(mode==='throw')throw Error('sensitive provider detail');
   if(mode==='limit')return new Response(null,{status:429});
   if(mode==='no-route')return Response.json({detailedError:{code:'NO_ROUTE_FOUND',message:'sensitive provider detail'}},{status:400});
   if(mode==='no-segment')return Response.json({detailedError:{code:'MAP_MATCHING_FAILURE'}},{status:400});
   if(mode==='broken')return Response.json({routes:[]});
   if(expectedLocale==='en-GB'){const english=structuredClone(sample);english.routes[0].instructions[1].message='At the roundabout, take the second exit.';return Response.json(english);}
   return Response.json(sample);
  }
  assert.equal(options.headers['TomTom-Api-Version'],'2');
  const kind=u.pathname.split('/')[4];
  assert.ok(['flow','incidents'].includes(kind));
  assert.equal(options.headers.Attributes,kind==='flow'?'tags(relative_speed,road_closure,road_category)':'tags(id,icon_category,description,magnitude_of_delay,delay_in_seconds,start_time,end_time,last_report_time),timeValidity(present)');
  return new Response(new Uint8Array([0x1a,0x00]),{headers:{'content-type':mime,'cache-control':cacheControl}});
 },
 cache:()=>({match:async r=>storage.get(r.url)?.clone(),put:async(r,reply)=>{storage.set(r.url,reply)}})
};
const b={idFromName:n=>n,get:n=>({fetch:async()=>{reservations.push(n);return new Response(null,{status:bucket.get(n)||204});}})};
const env={DRIVE_QUOTA:b,PUBLIC_ORIGIN:hosted,OSRM_BASE:'https://osrm.example.org',OSRM_ACCESS_TOKEN:'mock-backend',
 TOMTOM_API_KEY:'mock-provider',TOMTOM_EDGE_CACHE:'granted',DRIVE_CLIENT_RATE:{limit:async({key})=>{rateKeys.push(key);return {success:true};}}};
const ip={'CF-Connecting-IP':'192.0.2.1'};
const t=(kind='flow',url='12/1949/1571.pbf')=>new Request(hosted+'/api/traffic/'+kind+'/'+url,{headers:ip});
const r=(origin=hosted,coordinates={start,end})=>new Request(hosted+'/api/route',{method:'POST',headers:{Origin:origin,'Content-Type':'application/json',...ip},body:JSON.stringify(coordinates)});
const w=createWorker(mocks), ctx={waitUntil:p=>waits.push(p)};
assert.equal((await w.fetch(t(),{})).status,503);
assert.equal((await w.fetch(r(),{...env,TOMTOM_API_KEY:''})).status,503);
assert.equal((await w.fetch(t('incidents'),{...env,TOMTOM_API_KEY:''})).status,503);
assert.equal((await w.fetch(r('https://other.example'),env)).status,403);
assert.equal((await w.fetch(r(hosted,{start:[-99,40],end}),env)).status,400);
assert.equal((await w.fetch(r(hosted,{start,end,large:'x'.repeat(300)}),env)).status,413);
assert.equal((await w.fetch(t('other'),env)).status,404);
assert.equal((await w.fetch(t('incidents','12/0/0.pbf'),env)).status,404);
assert.equal(pulls.length,0);
for(const k of ['flow','incidents']){
 const tile=await w.fetch(t(k),env,ctx);assert.equal(tile.status,200);assert.equal(tile.headers.get('content-type'),mime);
 assert.deepEqual([...new Uint8Array(await tile.arrayBuffer())],[0x1a,0x00]);
 await Promise.all(waits);
 assert.equal(storage.get(t(k).url).headers.get('cache-control'),'public, max-age=60');
 assert.equal((await w.fetch(t(k),env)).headers.get('cache-control'),'private, no-store');
}
assert.equal(pulls.length,2);
assert.deepEqual(reservations,['traffic','incidents']);
assert.ok(rateKeys.some(k=>k.startsWith('flow:'))&&rateKeys.some(k=>k.startsWith('incidents:')));
storage.clear();
bucket.set('incidents',429);
assert.equal((await w.fetch(t('incidents'),env)).status,429);
cacheControl='no-store';
assert.equal((await w.fetch(t(),env,ctx)).headers.get('cache-control'),'no-store');
assert.equal(storage.size,0);
mime='text/html';
assert.equal((await w.fetch(t(),env)).status,502);
mime='application/vnd.mapbox-vector-tile';bucket.delete('incidents');
const answer=await w.fetch(r(),env);
assert.equal(answer.status,200);assert.equal(answer.headers.get('cache-control'),'no-store');
const dto=await answer.json();
assert.equal(dto.provider,'tomtom');assert.equal(dto.liveTraffic,true);assert.equal(dto.guidanceLanguage,'pt-PT');
const languageRequest=language=>new Request(hosted+'/api/route',{method:'POST',
 headers:{Origin:hosted,'Content-Type':'application/json',...ip},body:JSON.stringify({start,end,language})});
let lengths=[pulls.length,reservations.length,rateKeys.length];
for(const invalid of ['fr-FR','en-US','en-gb','pt-PT\r\nX-Foo: bar',null,{},9]){
 assert.equal((await w.fetch(languageRequest(invalid),env)).status,400);
}
assert.deepEqual([pulls.length,reservations.length,rateKeys.length],lengths);
expectedLocale='en-GB';
const en=await (await w.fetch(languageRequest('en-GB'),env)).json();
assert.equal(en.guidanceLanguage,'en-GB');
assert.match(en.routes[0].legs[0].steps[1].instruction,/second exit/);
assert.deepEqual(en.routes[0].geometry.coordinates,dto.routes[0].geometry.coordinates);
assert.equal(en.routes[0].legs[0].steps[1].maneuver.exit,2);
expectedLocale='pt-PT';
assert.deepEqual(dto.routes[0].geometry.coordinates,[start,turn,end]);
assert.equal(dto.routes[0].legs[0].steps[1].maneuver.exit,2);
assert.equal(dto.routes[0].legs[0].steps[1].distance,369000);
assert.equal(dto.routes[0].legs[0].steps.at(-1).distance,0);
assert.ok(!JSON.stringify(dto).includes('mock-provider'));
const clientPath=process.env.DRIVE_ROUTE_CLIENT;
if(clientPath){
 const {fetchRoute}=await import(pathToFileURL(resolve(clientPath)));
 const normalized=await fetchRoute(start,end,{fetcher:(uri,opts)=>w.fetch(new Request(hosted+uri,{...opts,headers:{...opts.headers,Origin:hosted,...ip}}),env)});
 assert.equal(normalized.distance,507000);assert.equal(normalized.duration,19400);
 assert.match(normalized.steps[1].text,/(?:2\.ª|segunda) saída/);
 console.log('PASS actual PWA fetchRoute through Worker fetch and mock provider');
}
const fallback={...env,OSRM_FALLBACK:'enabled'};
for(const outcome of ['no-route','no-segment']){
 mode=outcome;let before=pulls.length;
 const response=await w.fetch(r(),fallback);assert.equal(response.status,422);assert.equal(pulls.length,before+1);
 assert.ok(!(await response.text()).includes('sensitive provider detail'));
}
mode='throw';assert.equal((await w.fetch(r(),env)).status,502);
const backup=await (await w.fetch(r(),fallback)).json();
assert.equal(backup.provider,'osrm');assert.equal(backup.liveTraffic,false);assert.equal(backup.guidanceLanguage,null);
for(const forbidden of ['https://router.project-osrm.org','https://routing.openstreetmap.de.','https://valhalla1.openstreetmap.de',hosted]){
 assert.equal((await w.fetch(r(),{...fallback,TOMTOM_API_KEY:'',OSRM_BASE:forbidden})).status,503);
}
bucket.set('routes',429);
let before=pulls.length;
assert.equal((await w.fetch(r(),fallback)).status,429);assert.equal(pulls.length,before);
bucket.delete('routes');
mode='limit';assert.equal((await w.fetch(r(),env)).status,429);
mode='broken';assert.equal((await w.fetch(r(),env)).status,502);
const ctxSQL={storage:{sql:{exec:(statement,month,limit)=>statement.startsWith('INSERT')?(assert.ok([18000,130000,50000].includes(limit)),[{used:limit}]):[]}}};
const quota=new DriveQuota(ctxSQL);
for(const k of ['routes','routes_osrm','traffic','incidents'])
 assert.equal((await quota.fetch(new Request('https://quota.internal/'+k,{method:'POST'}))).status,204);
assert.equal((await quota.fetch(new Request('https://quota.internal/foo',{method:'POST'}))).status,404);
console.log('PASS Worker route + traffic entry points; guidance shape; auth headers; caps/rates; opt-in/no-store cache; isolated quotas; failover rules and redaction');
