const endpoint='https://api.fogos.pt/v2/incidents/active';
const interval=3*60_000, byteLimit=1_000_000, maxPages=3, reportCap=180;
const key='fogos-active-rural-v1', publicPath='/api/fires/official', internalPath='/fire-fogos-v1';
const pt=[[-9.6,36.9,-6.1,42.2],[-31.6,36.7,-24.4,40.1],[-17.5,32.2,-16,33.3]];
export const isOfficialFire=path=>path===publicPath;
export const isOfficialFireInternal=path=>path===internalPath;
const iso=t=>new Date(t).toISOString();
const compact=text=>typeof text==='string'?text.trim().normalize('NFD').replace(/[\u0300-\u036f]/g,'').replace(/\s+/g,' ').toLowerCase():'';
const statuses=new Map([
 ['despacho de 1o alerta',['dispatched','Despacho de 1.º alerta']],['despacho de 1º alerta',['dispatched','Despacho de 1.º alerta']],
 ['despacho de 1.º alerta',['dispatched','Despacho de 1.º alerta']],
 ['chegada ao to',['on_scene','Chegada ao TO']],
 ['em curso',['in_progress','Em curso']],
 ['em resolucao',['resolving','Em resolução']],
 ['em conclusao',['concluding','Em conclusão']],
 ['vigilancia',['surveillance','Vigilância']]
]);
const closed=new Set(['encerrada','encerrado','falso alarme','falso alerta','finalizada','finalizado']);
const rural=new Set(['3101','3102','3103','3104','3105','3106']);
const asResponse=(body,code=200)=>Response.json(body,{status:code,headers:{'cache-control':'no-store','x-content-type-options':'nosniff'}});
const disabled={status:'unavailable',reason:'Não existe fonte autorizada ligada para esta categoria'};
const yes=v=>v===true||v===1||v==='1'||v==='true';
const no=v=>v===false||v===0||v==='0'||v==='false';
function number(v){return typeof v==='number'?v:typeof v==='string'&&/^-?\d+(?:\.\d+)?$/.test(v.trim())?Number(v):NaN;}
const zones=new Set(['UTC','Etc/UTC','Europe/Lisbon','Atlantic/Madeira','Atlantic/Azores']);
function parseStamp(value){
 if(value&&typeof value==='object'&&!Array.isArray(value)){
  const text=value.date, zone=value.timezone;
  if(typeof text!=='string'||text.length>35||typeof zone!=='string')return NaN;
  if(/(?:Z|[+-]\d{2}:?\d{2})$/i.test(text))return parseStamp(text);
  if(!zones.has(zone))return NaN;
  const local=text.replace(' ','T').match(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d{1,6})?$/)?.[0];
  if(!local)return NaN;
  const n=Date.parse(local+'Z');if(!Number.isFinite(n))return NaN;
  if(zone==='UTC'||zone==='Etc/UTC')return iso(n).slice(0,19)===local.slice(0,19)?n:NaN;
  const f=new Intl.DateTimeFormat('en-CA',{timeZone:zone,year:'numeric',month:'2-digit',day:'2-digit',hour:'2-digit',minute:'2-digit',second:'2-digit',hourCycle:'h23'});
  const matches=[-2,-1,0,1,2].map(h=>n+h*3600000).filter(t=>{
   const p=Object.fromEntries(f.formatToParts(t).map(x=>[x.type,x.value]));
   return p.year+'-'+p.month+'-'+p.day+'T'+p.hour+':'+p.minute+':'+p.second===local.slice(0,19);
  });
  // Repeated or skipped civil hours around daylight-saving transitions are not guessed.
  return matches.length===1?matches[0]:NaN;
 }
 if(typeof value!=='string'||value.length>35||!/^\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}(?::\d{2}(?:\.\d{1,6})?)?(?:Z|[+-]\d{2}:?\d{2})$/i.test(value))return NaN;
 return Date.parse(value.replace(' ','T'));
}
const oneTime=(value,now)=>{
 const n=parseStamp(value);return Number.isFinite(n)&&n<=now+5*60_000?iso(n):null;
};
const location=row=>{
 const lon=number(row.lng),lat=number(row.lat);
 if(!(Number.isFinite(lon)&&Number.isFinite(lat)&&pt.some(([w,s,e,n])=>lon>=w&&lon<=e&&lat>=s&&lat<=n)))return null;
 return [Number(lon.toFixed(3)),Number(lat.toFixed(3))];
};
const idValue=v=>(typeof v==='number'&&Number.isSafeInteger(v)&&v>=0||typeof v==='string'&&/^[A-Za-z0-9_-]{1,48}$/.test(v))?String(v):null;
export function publicRows(rows,now){
 const accepted=[];let invalid=0;
 for(const row of rows){
  if(!row||typeof row!=='object'||Array.isArray(row)){invalid++;continue;}
  if(no(row.active)||no(row.isFire)||closed.has(compact(row.status)))continue;
  if(!yes(row.active)||!yes(row.isFire)){invalid++;continue;}
  const nature=typeof row.naturezaCode==='string'?row.naturezaCode.trim():Number.isInteger(row.naturezaCode)?String(row.naturezaCode):null;
  if(!nature||!/^\d{4}$/.test(nature)){invalid++;continue;}
  if(!rural.has(nature))continue;
  if(/prevenc|queimad|edific|urbano/.test(compact(row.natureza))){invalid++;continue;}
  const updated=oneTime(row.updated,now);
  if(updated===null||now-Date.parse(updated)>6*3600000){invalid++;continue;}
  const id=idValue(row.id),point=location(row);
  if(!id||!point){invalid++;continue;}
  const [status,statusLabel]=statuses.get(compact(row.status))||['unclassified','Estado por confirmar'];
  accepted.push({type:'Feature',geometry:{type:'Point',coordinates:point},properties:{
   id,status,statusLabel,kind:'reported_rural_fire',locationType:'reported_incident_location',
   reportedAt:oneTime(row.dateTime,now),updatedAt:updated
  }});
 }
 return {accepted,invalid};
}
const smallInt=(v,min=0)=>Number.isInteger(v)&&v>=min&&v<=10000?v:null;
function pageMeta(p,pn,size){
 if(!p||typeof p!=='object')return null;
 const current=smallInt(p.current_page??p.currentPage??p.page,1);
 const last=smallInt(p.last_page??p.lastPage??p.total_pages??p.totalPages,1);
 const total=smallInt(p.totalItems??p.total);
 const limit=smallInt(p.per_page??p.perPage??p.pageSize??p.limit,1);
 if(current!==null&&current!==pn)return null;
 if(last!==null&&last>=pn)return {hasMore:pn<last,total};
 if(total!==null&&limit!==null)return {hasMore:pn*limit<total,total};
 if(pn===1&&total===size)return {hasMore:false,total};
 return null;
}
async function boundedJSON(res){
 if(Number(res.headers.get('content-length'))>byteLimit)throw Error('Resposta demasiado grande');
 const reader=res.body?.getReader();if(!reader)throw Error('Feed sem corpo');
 const dec=new TextDecoder('utf-8',{fatal:true});let s='',n=0;
 for(;;){const {done,value}=await reader.read();if(done)break;n+=value.length;
  if(n>byteLimit){await reader.cancel();throw Error('Resposta demasiado grande');}
  s+=dec.decode(value,{stream:true});
 }return JSON.parse(s+dec.decode());
}
async function collect(secret,now,fetcher,signal){
 const stored=new Map();let partial=false,rowCount=0,invalid=0,expectedTotal=null;
 for(let p=1;p<=maxPages;p++){
  try{
   const url=new URL(endpoint);if(p>1)url.searchParams.set('page',String(p));
   const res=await fetcher(url.href,{method:'GET',redirect:'error',signal,headers:{
    Accept:'application/json','X-API-Key':secret,'User-Agent':'IGNISPYRO-Drive'
   }});
   if(!res.ok||!/^application\/json(?:;|$)/i.test(res.headers.get('content-type')||''))throw Error('Fonte indisponível');
   const body=await boundedJSON(res);
   if(body?.success!==true||!Array.isArray(body.data)||body.data.length>1000)throw Error('Resposta inválida');
   rowCount+=body.data.length;
   const {accepted,invalid:bad}=publicRows(body.data,now);invalid+=bad;
   for(const f of accepted){
    const id=f.properties.id,prev=stored.get(id);
    if(!prev||(prev.properties.updatedAt??'')<(f.properties.updatedAt??''))stored.set(id,f);
   }
   const page=pageMeta(body.paginator,p,body.data.length);
   if(!page){partial=true;break;}
   if(expectedTotal!==null&&page.total!==null&&page.total!==expectedTotal)partial=true;
   expectedTotal=page.total;
   if(!page.hasMore){if(expectedTotal!==null&&rowCount<expectedTotal)partial=true;break;}
   if(p===maxPages||stored.size>=reportCap){partial=true;break;}
  }catch{
   if(p===1)return {checkedAt:now,state:'unavailable',features:[]};
   partial=true;break;
  }
 }
 const features=[...stored.values()];
 features.sort((a,b)=>(b.properties.updatedAt??b.properties.reportedAt??'').localeCompare(a.properties.updatedAt??a.properties.reportedAt??''));
 return {checkedAt:now,state:partial||invalid>0||features.length>reportCap?'partial':'available',features:features.slice(0,reportCap)};
}
function output(snapshot,statusCode){
 const available=['available','partial'].includes(snapshot.state);
 return asResponse({
  type:'FeatureCollection',status:snapshot.state,checkedAt:snapshot.checkedAt===null?null:iso(snapshot.checkedAt),validForMinutes:3,
  attribution:'Fogos.pt',source:'https://fogos.pt/',
  disclaimer:'Localização publicada aproximada da ocorrência, não é uma ignição confirmada. Uma ocorrência ativa não implica propagação nem fecho de estrada. Não usar como fonte única de emergência.',
  sources:{activeIncidents:{status:snapshot.state,provider:'Fogos.pt'},confirmedIgnitions:disabled,activeBurnedAreas:disabled,associatedConfirmedRoadClosures:disabled},
  features:available?snapshot.features:[]
 },statusCode??(available?200:503));
}
export function createOfficialFireSnapshot(ctx,env,{fetcher=fetch,now=()=>Date.now()}={}){
 let flight=null;
 return async req=>{
  if(req.method!=='GET')return output({checkedAt:null,state:'unavailable'},405);
  const secret=env?.FOGOS_PT_API_KEY;
  if(env?.FOGOS_PT_ENABLED!=='on'||!secret)return output({checkedAt:null,state:'unavailable'});
  const time=now(),old=await ctx.storage.get(key);
  if(old&&time>=old.checkedAt&&time-old.checkedAt<interval)return output(old);
  if(!flight){
   flight=(async()=>{
    let next=await collect(secret,time,fetcher,AbortSignal.timeout(8500));
    if(next.state==='unavailable'&&old&&old.state!=='unavailable')next={...next,state:'stale'};
    await ctx.storage.put(key,next);return next;
   })().finally(()=>{flight=null;});
  }
  return output(await flight);
 };
}
export async function officialFireEdge(req,env){
 const unavailable=(code=503)=>output({checkedAt:null,state:'unavailable'},code);
 if(req.method!=='GET')return unavailable(405);
 const url=new URL(req.url);
 if(url.search)return unavailable(422);
 if(env?.FOGOS_PT_ENABLED!=='on'||!env.FOGOS_PT_API_KEY||!env.DRIVE_QUOTA||!env.DRIVE_CLIENT_RATE)return unavailable();
 if(url.protocol!=='https:'||url.origin!==env.PUBLIC_ORIGIN||
    req.headers.has('origin')&&req.headers.get('origin')!==url.origin)return unavailable(403);
 const ip=req.headers.get('cf-connecting-ip');if(!ip)return unavailable();
 try{
  if(!(await env.DRIVE_CLIENT_RATE.limit({key:'fogos-active:'+ip})).success||
     !(await env.DRIVE_CLIENT_RATE.limit({key:'fogos-active:edge-total'})).success)return unavailable(429);
  const scope=env.DRIVE_QUOTA,object=scope.get(scope.idFromName('drive-fogos-active-v1-only'));
  return await object.fetch(new Request('https://quota.internal'+internalPath,{method:'GET'}));
 }catch{return unavailable();}
}
