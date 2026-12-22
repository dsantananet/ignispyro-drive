import {geocodeUnavailable,limitedJson,publicStreetOrPlace} from './geocode.mjs';
const dateMonth=t=>new Date(t).toISOString().slice(0,7);
const response=(status,doc)=>Response.json(doc,{status,headers:{'Cache-Control':'no-store'}});
const LIMIT=1500, MIN_GAP=2000, LEASE=12000, CACHE_TTL=12*60*60*1000;
const result=results=>response(200,{results,provider:'osm',license:'ODbL',attribution:'© OpenStreetMap contributors'});
export function makeSQLPublicGeocodeStore(storage,sql){
 sql.exec('CREATE TABLE IF NOT EXISTS geocode_cache (id TEXT PRIMARY KEY, expires INTEGER NOT NULL, data TEXT NOT NULL)');
 sql.exec('CREATE TABLE IF NOT EXISTS geocode_guard (id INTEGER PRIMARY KEY, next_ms INTEGER NOT NULL, lease_ms INTEGER NOT NULL)');
 return {
  gate(id,t){
   return storage.transactionSync(()=>{
    sql.exec('DELETE FROM geocode_cache WHERE expires<=?',t);
    const cached=[...sql.exec('SELECT data FROM geocode_cache WHERE id=?',id)][0];
    if(cached)return {hit:JSON.parse(cached.data)};
    const guard=[...sql.exec('SELECT next_ms,lease_ms FROM geocode_guard WHERE id=1')][0];
    if(guard&&(t<guard.next_ms||t<guard.lease_ms))return {blocked:true};
    const month=dateMonth(t);
    sql.exec('DELETE FROM counter WHERE month < ?',month);
    const row=[...sql.exec('INSERT INTO counter(month,used) VALUES (?,1) ON CONFLICT(month) DO UPDATE SET used=used+1 WHERE used < ? RETURNING used',month,LIMIT)][0];
    if(!row)return {blocked:true};
    const lease=t+LEASE;
    sql.exec('INSERT OR REPLACE INTO geocode_guard(id,next_ms,lease_ms) VALUES(1,?,?)',t+MIN_GAP,lease);
    return {lease};
   });
  },
  done(id,lease,data,t,providerRateLimited=false){
   storage.transactionSync(()=>{
    if(data!==null)sql.exec('INSERT OR REPLACE INTO geocode_cache(id,expires,data) VALUES(?,?,?)',id,t+CACHE_TTL,JSON.stringify(data));
    sql.exec('UPDATE geocode_guard SET lease_ms=0,next_ms=MAX(next_ms,?) WHERE id=1 AND lease_ms=?',providerRateLimited?t+300000:0,lease);
   });
  }
 };
}
export function createPublicGeocodeData({store,fetcher=fetch,now=Date.now}){
 let inFlight=false;
 return async function(req){
  let lease=null,id='',results=null,providerRateLimited=false;
  try{
   if(req.method!=='POST')return response(405,{error:'method'});
   const b=await limitedJson(req,1024),q=b?.query,language=b?.language;
   if(typeof q!=='string'||q.length<3||q.length>160||!publicStreetOrPlace(q)||!['pt-PT','en-GB'].includes(language))return response(400,{error:'public_search_only'});
   const normalized=q.replace(/\s+/gu,' ').toLowerCase();
   id=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(language+'|'+normalized))),a=>a.toString(16).padStart(2,'0')).join('');
   if(inFlight)return response(429,{error:'quota'});
   const gate=store.gate(id,now());
   if(gate.hit)return result(gate.hit);
   if(gate.blocked)return response(429,{error:'quota'});
   if(!Number.isFinite(gate.lease))return geocodeUnavailable('safeguard');
   lease=gate.lease;inFlight=true;
   const url=new URL('https://nominatim.openstreetmap.org/search');
   url.search=new URLSearchParams({q,format:'jsonv2',countrycodes:'pt,es',limit:'5',addressdetails:'0'});
   const res=await fetcher(url.href,{redirect:'error',headers:{
    'User-Agent':'IGNISPYRO Drive Beta (+https://drive.ignispyro.pt/; contact: geral@ignispyro.pt)',
    'Referer':'https://drive.ignispyro.pt/','Accept':'application/json','Accept-Language':language
   },signal:AbortSignal.timeout(6000)});
   if(res.status===429){providerRateLimited=true;return response(429,{error:'quota'});}
   if(!res.ok)return geocodeUnavailable('provider-response');
   const doc=await limitedJson(res,32768);
   if(!Array.isArray(doc))return geocodeUnavailable('provider-format');
   results=doc.slice(0,5).flatMap(a=>{
    const lon=Number(a?.lon),lat=Number(a?.lat),level=String(a?.addresstype||a?.type||'');
    const label=typeof a?.display_name==='string'?a.display_name.trim().slice(0,200):'';
    if(typeof a?.lon!=='string'||typeof a?.lat!=='string'||!Number.isFinite(lon)||!Number.isFinite(lat)||lon< -32||lon>5||lat<27||lat>45||!label||/house|residential|apartments/i.test(level))return [];
    return [{label,lon,lat}];
   });
   // Never cache a partial result or failures; empty matches are cacheable.
   store.done(id,lease,results,now());lease=null;
   return result(results);
  }catch{return geocodeUnavailable('safeguard');}
  finally{
   if(lease!==null){try{store.done(id,lease,null,now(),providerRateLimited);}catch{}}
   if(lease!==null||results!==null)inFlight=false;
  }
 };
}
