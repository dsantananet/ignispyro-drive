const publicPath='/api/fires/satellite', internalPath='/fire-satellite-v1';
const nasa='https://firms.modaps.eosdis.nasa.gov/data/active_fire/';
export const sources=Object.freeze({
 'NOAA-20':nasa+'noaa-20-viirs-c2/csv/J1_VIIRS_C2_Europe_24h.csv',
 'NOAA-21':nasa+'noaa-21-viirs-c2/csv/J2_VIIRS_C2_Europe_24h.csv'
});
const minute=60_000,hour=60*minute,day=24*hour,interval=30*minute;
const key='nasa-firms-europe-v1';
const dataLimit=2_000_000, featureCap=600;
const clip=[[-10,35.8,5,44.5],[-31.6,36.7,-24.4,40.1],[-17.5,32.2,-16,33.3],[-18.4,27.3,-13.1,29.7]];
const inside=(lon,lat)=>Number.isFinite(lon)&&Number.isFinite(lat)&&clip.some(([w,s,e,n])=>lon>=w&&lon<=e&&lat>=s&&lat<=n);
const iso=n=>new Date(n).toISOString();
const asResponse=(body,code=200)=>Response.json(body,{status:code,headers:{'cache-control':'no-store','x-content-type-options':'nosniff'}});
const failure=(msg,status=503)=>asResponse({status:status===429?'limited':'unavailable',error:msg},status);
export const isFireSatellite=path=>path===publicPath;
export const isFireSatelliteInternal=path=>path===internalPath;

function detected(date,time){
 if(!/^\d{4}-\d{2}-\d{2}$/.test(date)||!/^\d{1,4}$/.test(time))return NaN;
 const t=time.padStart(4,'0'),h=t.slice(0,2),m=t.slice(2);
 if(Number(h)>23||Number(m)>59)return NaN;
 const parsed=Date.parse(date+'T'+h+':'+m+':00Z');
 return Number.isFinite(parsed)&&iso(parsed).slice(0,10)===date?parsed:NaN;
}
export function normalizeFirms(csv,satellite,now){
 if(!Object.hasOwn(sources,satellite))throw Error('Fonte desconhecida');
 const rows=csv.replace(/^\ufeff/,'').trimEnd().split(/\r?\n/);
 const fields=rows.shift().split(',').map(s=>s.trim());
 const required=['latitude','longitude','acq_date','acq_time','confidence','frp'];
 const col=Object.fromEntries(required.map(n=>[n,fields.indexOf(n)]));
 if(required.some(n=>col[n]<0||fields.indexOf(n)!==fields.lastIndexOf(n)))throw Error('Cabeçalho CSV inválido');
 const seen=new Set(),features=[];
 for(const text of rows){
  if(!text.trim())continue;
  const r=text.split(',');
  if(r.length!==fields.length)continue;
  const time=detected(r[col.acq_date],r[col.acq_time]);
  if(!Number.isFinite(time)||time<now-day||time>now+5*minute)continue;
  const numeric=n=>{const s=r[col[n]]?.trim();return s&&/^-?\d+(?:\.\d+)?$/.test(s)?Number(s):NaN;};
  const lon=numeric('longitude'),lat=numeric('latitude'),frp=numeric('frp'),quality=r[col.confidence].trim().toLowerCase();
  if(!inside(lon,lat)||!Number.isFinite(frp)||frp<0||!['n','h','nominal','high'].includes(quality))continue;
  const p=[Number(lon.toFixed(5)),Number(lat.toFixed(5))],id=satellite+'|'+time+'|'+p.join(',');
  if(seen.has(id))continue;seen.add(id);
  features.push({type:'Feature',geometry:{type:'Point',coordinates:p},properties:{
   kind:'satellite_thermal_detection',provider:'NASA FIRMS',satellite,observedAt:iso(time),frpMW:frp,
   confidence:['h','high'].includes(quality)?'high':'nominal',confirmedIgnition:false
  }});
 }
 features.sort((a,b)=>b.properties.observedAt.localeCompare(a.properties.observedAt));
 return {features:features.slice(0,featureCap),truncated:features.length>featureCap};
}
async function bounded(res){
 if(Number(res.headers.get('content-length'))>dataLimit)throw Error('Resposta demasiado grande');
 const read=res.body?.getReader();if(!read)throw Error('Resposta sem corpo');
 const dec=new TextDecoder('utf-8',{fatal:true});let text='',n=0;
 for(;;){const {done,value}=await read.read();if(done)break;n+=value.length;
  if(n>dataLimit){await read.cancel();throw Error('Resposta demasiado grande');}
  text+=dec.decode(value,{stream:true});
 }return text+dec.decode();
}
async function provider(satellite,fetcher,now){
 try{
  const res=await fetcher(sources[satellite],{method:'GET',redirect:'error',signal:AbortSignal.timeout(8000),headers:{Accept:'text/csv'}});
  if(res.status!==200||!/^text\/csv(?:;|$)/i.test(res.headers.get('content-type')||''))throw Error('Fonte indisponível');
  const modified=Date.parse(res.headers.get('last-modified')||'');
  if(!Number.isFinite(modified)||modified>now+5*minute)throw Error('Sem data da edição');
  if(now-modified>2*hour)return {state:'stale',modified,features:[],truncated:false};
  const parsed=normalizeFirms(await bounded(res),satellite,now);
  return {...parsed,state:'available',modified};
 }catch{return {state:'unavailable',modified:null,features:[],truncated:false};}
}
const visible=(snapshot,now)=>{
 const feeds=Object.entries(snapshot.feeds);
 const src=feeds.map(([id,item])=>({
  satellite:id,provider:'NASA FIRMS',source:sources[id],
  status:item.state==='available'&&now-item.modified>2*hour?'stale':item.state,
  fileModifiedAt:item.modified===null?null:iso(item.modified),truncated:item.truncated
 }));
 const features=feeds.flatMap(([,f],i)=>src[i].status==='available'?
  f.features.filter(p=>Date.parse(p.properties.observedAt)>=now-day):[]);
 features.sort((a,b)=>b.properties.observedAt.localeCompare(a.properties.observedAt));
 const working=src.filter(x=>x.status==='available').length;
 return asResponse({
  type:'FeatureCollection',status:working===2?'available':working===1?'partial':'unavailable',
  scope:'NASA FIRMS Europe CSV, recortado à Península Ibérica e arquipélagos portugueses e espanhóis',
  coverageNote:'A extensão do ficheiro Europe e as passagens satélite podem não cobrir todas as ilhas. Sem deteções não significa ausência de incêndio.',
  product:'VIIRS NRT 375 m, deteções térmicas com FRP em MW; não são ignições confirmadas, áreas ardidas ou prova de incêndios ativos.',
  attribution:'NASA FIRMS / NASA EOSDIS LANCE, VIIRS NOAA-20 e NOAA-21',
  checkedAt:iso(snapshot.checkedAt),validForMinutes:30,
  sources:src,truncated:features.length>featureCap||src.some(x=>x.truncated),features:features.slice(0,featureCap)
 },working?200:503);
};
export function createSatelliteSnapshot(ctx,{fetcher=fetch,now=()=>Date.now()}={}){
 let flight=null;
 return async r=>{
  if(r.method!=='GET')return failure('Método inválido',405);
  const old=await ctx.storage.get(key),time=now();
  if(old&&time-old.checkedAt>=0&&time-old.checkedAt<interval)return visible(old,time);
  if(!flight){
   flight=(async()=>{
    const feeds=Object.fromEntries(await Promise.all(Object.keys(sources).map(async sat=>[sat,await provider(sat,fetcher,time)])));
    const snap={feeds,checkedAt:time};
    await ctx.storage.put(key,snap);
    return snap;
   })().finally(()=>{flight=null;});
  }
  return visible(await flight,now());
 };
}
export async function satelliteEdge(req,env){
 const u=new URL(req.url);
 if(env.SATELLITE_FRP_ENABLED!=='on'||!env.DRIVE_QUOTA||!env.DRIVE_CLIENT_RATE)return failure('Deteções satélite indisponíveis');
 if(req.method!=='GET')return failure('Método inválido',405);
 if(u.search)return failure('O serviço não aceita parâmetros ou localização do utilizador',422);
 if(u.protocol!=='https:'||u.origin!==env.PUBLIC_ORIGIN||
    req.headers.has('origin')&&req.headers.get('origin')!==u.origin)return failure('Origem não autorizada',403);
 const ip=req.headers.get('cf-connecting-ip');if(!ip)return failure('Deteções satélite indisponíveis');
 try{
  if(!(await env.DRIVE_CLIENT_RATE.limit({key:'satellite-firms:'+ip})).success||
     !(await env.DRIVE_CLIENT_RATE.limit({key:'satellite-firms:edge-total'})).success)return failure('Limite temporário',429);
  const scope=env.DRIVE_QUOTA,object=scope.get(scope.idFromName('drive-firms-frp-noaa-v1-only'));
  return await object.fetch(new Request('https://quota.internal'+internalPath,{method:'GET'}));
 }catch{return failure('Deteções satélite indisponíveis');}
}
