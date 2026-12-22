const routeURL='https://api.tomtom.com/maps/orbis/routing/routes/calculate';
const json=(data,status)=>Response.json(data,{status,headers:{'cache-control':'no-store','referrer-policy':'no-referrer'}});
const globalPosition=p=>Array.isArray(p)&&p.length===2&&p.every(Number.isFinite)&&Math.abs(p[0])<=180&&Math.abs(p[1])<=90;
export const coverage=[[-10,35,5,45],[-32,36,-24,41],[-18,31,-15,34],[-19,27,-13,30]];
const usable=p=>globalPosition(p)&&coverage.some(([w,s,e,n])=>p[0]>=w&&p[0]<=e&&p[1]>=s&&p[1]<=n);
const coords=p=>[Number(p[0].toFixed(5)),Number(p[1].toFixed(5))];
const getPath=p=>p?.type==='LineString'&&Array.isArray(p.coordinates)&&p.coordinates.length>=2&&p.coordinates.length<=100000&&p.coordinates.every(globalPosition)?p.coordinates:null;
const point=p=>globalPosition(p?.coordinates)?p.coordinates:
  globalPosition([p?.longitude,p?.latitude])?[p.longitude,p.latitude]:null;
const nonneg=n=>Number.isFinite(n)&&n>=0;
const line=coordinates=>({type:'LineString',coordinates});
const text=v=>typeof v==='string'?v.replace(/[\x00-\x1f\x7f]/g,' ').trim().slice(0,300):'';
const modifier=code=>/SharpRight$/.test(code)?'sharp right':/SharpLeft$/.test(code)?'sharp left':/SlightRight$/.test(code)?'slight right':/SlightLeft$/.test(code)?'slight left':/Right$/.test(code)?'right':/Left$/.test(code)?'left':/Straight$/.test(code)?'straight':code==='makeUTurn'?'uturn':undefined;
function maneuver(code,location,exit){
 let type='notification';
 if(code==='depart') type='depart';
 else if(/^arrive/.test(code)) type='arrive';
 else if(/^turn|^makeUTurn$/.test(code)) type='turn';
 else if(/^keep/.test(code)) type='fork';
 else if(/^exitMotorway|^switchMotorway/.test(code)) type='off ramp';
 else if(/^roundabout/.test(code)) type='roundabout';
 else if(code==='exitRoundabout') type='exit roundabout';
 else if(code==='continueStraight') type='continue';
 const m={location,type};
 const direction=modifier(code);if(direction)m.modifier=direction;
 if(Number.isSafeInteger(exit)&&exit>0&&type==='roundabout')m.exit=exit;
 return m;
}
export function normalizeTomTom(doc) {
 const r=doc?.routes?.[0],distance=r?.summary?.lengthInMeters,duration=r?.summary?.travelDurationInSeconds;
 const geometry=getPath(r?.path)??(r?.legs?.length===1?getPath(r.legs[0]?.path):null);
 if(!geometry||!nonneg(distance)||distance===0||!nonneg(duration)||duration===0||!Array.isArray(r.instructions)||r.instructions.length<2||r.instructions.length>5000) return null;
 const entries=r.instructions;
 if(entries[0]?.maneuver!=='depart'||!/^arrive(?:Left|Right|Ahead)?$/.test(entries.at(-1)?.maneuver)) return null;
 const steps=[];
 for(let i=0;i<entries.length;i++){
  const item=entries[i],at=item?.routeOffsetInMeters,following=entries[i+1]?.routeOffsetInMeters??distance;
  const location=point(item?.maneuverPoint);
  if(!location||typeof item?.maneuver!=='string'||!nonneg(at)||!nonneg(following)||following<at||following>distance+5) return null;
  const name=text(item.nextRoadInformation?.roadNames?.[0]?.text??item.nextRoadInformation?.streetName?.text);
  const ref=text(item.nextRoadInformation?.roadNumbers?.[0]?.text);
  const instruction=text(item.message??item.instructionMessage);
  steps.push({maneuver:maneuver(item.maneuver,location,item.roundaboutExitNumber),name,ref,distance:Math.max(0,Math.min(distance,following)-Math.min(distance,at)),...(instruction?{instruction}:{})});
 }
 return {distance,duration,geometry:line(geometry),legs:[{distance,duration,steps}]};
}
export function acceptableBase(raw,publicOrigin){
 try{
  const x=new URL(raw);
  if(x.protocol!=='https:'||x.username||x.password||x.search||x.hash||x.origin===publicOrigin||
     ['router.project-osrm.org','routing.openstreetmap.de','valhalla1.openstreetmap.de','api.tomtom.com'].includes(x.hostname.toLowerCase().replace(/\.$/,'')))return null;
  return x;
 }catch{return null;}
}
async function boundedJSON(stream,bytes,max){
 if(Number(bytes)>max)throw new RangeError();
 const reader=stream?.getReader();
 if(!reader) throw Error();
 const decoder=new TextDecoder();
 let count=0,s='';
 while(true){
  const {value,done}=await reader.read();
  if(done)break;
  count+=value.length;
  if(count>max){await reader.cancel();throw new RangeError();}
  s+=decoder.decode(value,{stream:true});
 }
 return JSON.parse(s+decoder.decode());
}
async function result(fetcher,url,opt,provider) {
 try{
  const upstream=await fetcher(url,{...opt,signal:AbortSignal.timeout(10000),redirect:'error'});
  if(upstream.status===429)return {temporary:true,rate:true};
  if(upstream.ok||upstream.status===400||upstream.status===422){
   const out=await boundedJSON(upstream.body,upstream.headers.get('content-length'),5*1024*1024);
   if(provider==='tomtom'){
    if(['NO_ROUTE_FOUND','MAP_MATCHING_FAILURE'].includes(out?.detailedError?.code))return {noRoute:true};
    const route=upstream.ok&&normalizeTomTom(out);if(route)return {route};
   } else {
    if(['NoRoute','NoSegment'].includes(out?.code))return {noRoute:true};
    const r=out?.routes?.[0];
    if(upstream.ok&&out?.code==='Ok'&&getPath(r?.geometry)&&r?.legs?.length===1&&nonneg(r?.distance)&&nonneg(r?.duration)&&
       r?.legs?.[0]?.steps?.[0]?.maneuver?.type==='depart'&&r.legs[0].steps.at(-1)?.maneuver?.type==='arrive')return {route:r};
   }
  }
  return {temporary:true};
 }catch(e){return {temporary:true,tooLarge:e instanceof RangeError};}
}
export async function handleRoute(req,env,fetcher=fetch){
 if(req.method!=='POST')return json({error:'Método inválido'},405);
 if(req.headers.get('origin')!==env.PUBLIC_ORIGIN)return json({error:'Origem não autorizada'},403);
 if(req.headers.get('content-type')?.split(';')[0].trim().toLowerCase()!=='application/json')return json({error:'Formato inválido'},415);
 const base=env.OSRM_FALLBACK==='enabled'&&env.OSRM_ACCESS_TOKEN&&acceptableBase(env.OSRM_BASE,env.PUBLIC_ORIGIN);
 if(!env.TOMTOM_API_KEY&&!base)return json({error:'Serviço indisponível'},503);
 let data;
 try{data=await boundedJSON(req.body,req.headers.get('content-length'),256);}
 catch(e){return e instanceof RangeError?json({error:'Pedido demasiado grande'},413):json({error:'Pedido inválido'},400);}
 if(!usable(data?.start)||!usable(data?.end))return json({error:'Coordenadas inválidas'},400);
 // Use an explicit allowlist before a rate check or any provider/budget call.
 const requested=Object.hasOwn(data,'language')?data.language:'pt-PT';
 if(requested!=='pt-PT'&&requested!=='en-GB')return json({error:'Idioma inválido'},400);
 try {
  if(!await env.routeLimit())return json({error:'Limite temporário'},429);
  const [start,end]=[coords(data.start),coords(data.end)];
  let primary;
  if(env.TOMTOM_API_KEY){
   if(!await env.reserve('routes'))return json({error:'Limite temporário'},429);
   primary=await result(fetcher,routeURL,{method:'POST',
    headers:{Accept:'application/json','Content-Type':'application/json','Accept-Language':requested,'TomTom-Api-Version':'3','TomTom-Api-Key':env.TOMTOM_API_KEY,
     Attributes:'routes'},
    body:JSON.stringify({routePlanningLocations:{origin:{type:'Point',coordinates:start},destination:{type:'Point',coordinates:end}},
     travelMode:'car',routeType:'fast',traffic:'live',guidance:'instructions',instructionPhonetics:'ipa'})
   },'tomtom');
   if(primary.route){
    const hasText=primary.route.legs[0].steps.some(step=>step.instruction);
    return json({code:'Ok',routes:[primary.route],provider:'tomtom',liveTraffic:true,guidanceLanguage:hasText?requested:null},200);
   }
   if(primary.noRoute)return json({error:'Sem itinerário'},422);
  }
  if(base){
   if(!await env.reserve('routes_osrm'))return json({error:'Limite temporário'},429);
   const u=new URL(base);u.pathname=u.pathname.replace(/\/$/,'')+'/route/v1/driving/'+[start,end].map(p=>p.join(',')).join(';');
   u.search='overview=full&steps=true&geometries=geojson&alternatives=false';
   const alt=await result(fetcher,u,{headers:{Accept:'application/json',Authorization:'Bearer '+env.OSRM_ACCESS_TOKEN}},'osrm');
   if(alt.route)return json({code:'Ok',routes:[alt.route],provider:'osrm',liveTraffic:false,guidanceLanguage:null},200);
   if(alt.noRoute)return json({error:'Sem itinerário'},422);
   if(alt.tooLarge)return json({error:'Itinerário demasiado detalhado'},422);
   if(alt.rate)return json({error:'Limite temporário'},429);
  }
  if(primary?.tooLarge)return json({error:'Itinerário demasiado detalhado'},422);
  if(primary?.rate)return json({error:'Limite temporário'},429);
  return json({error:'Motor temporariamente indisponível'},502);
 }catch{return json({error:'Serviço indisponível'},503);}
}
