const CATEGORIES = new Set(['road_obstruction','road_closure','poor_visibility','smoke_seen']);
const MAX_BODY_BYTES = 512;
const UUID = /^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i;
const AUD = /^[a-f0-9]{64}$/i;
const PUBLIC_ENDPOINT = '/api/community/incidents';
const SUBMIT_ENDPOINT = '/api/community/reports';
const MOD_PREFIX = '/api/community/moderation/';
const SEC_HEADERS = {
  'Cache-Control':'no-store',
  'Content-Type':'application/json; charset=utf-8',
  'X-Content-Type-Options':'nosniff',
  'Referrer-Policy':'no-referrer',
  'Content-Security-Policy':"default-src 'none'; frame-ancestors 'none'",
};
const reply=(status,data,extra={})=>new Response(JSON.stringify(data),{status,headers:{...SEC_HEADERS,...extra}});
const fail=(status,error,extra)=>reply(status,{error},extra);
const ISO=t=>new Date(t*1000).toISOString();
const hour=t=>Math.floor(t/3600);
function originValid(value){
  try{const u=new URL(value);return u.protocol==='https:'&&u.origin===value;}catch{return false;}
}
function active(env){
  return env.COMMUNITY_ENABLED==='on'&&env.DB?.prepare&&originValid(env.COMMUNITY_ORIGIN)&&
    AUD.test(env.REPORT_AUD??'')&&AUD.test(env.MODERATOR_AUD??'')&&env.REPORT_AUD!==env.MODERATOR_AUD&&
    typeof env.RATE_HMAC_SECRET==='string'&&env.RATE_HMAC_SECRET.length>=32;
}
async function identity(ctx,audience){
  const access=ctx?.access;
  if(!access||typeof access.getIdentity!=='function')return null;
  const aud=Array.isArray(access.aud)?access.aud:[access.aud];
  // Runtime object supplied by Cloudflare Access alone. No client headers, emails, cookies,
  // unverified token payloads, query params or DEV auth fallbacks influence this decision.
  if(aud.length!==1||aud[0]!==audience)return null;
  try {
    const verified=await access.getIdentity();
    const id=verified?.user_uuid;
    return typeof id==='string'&&UUID.test(id)?id.toLowerCase():null;
  }catch{return null;}
}
async function rateDigest(secret,actor,currentHour){
  const encoder=new TextEncoder();
  const key=await crypto.subtle.importKey('raw',encoder.encode(secret),{name:'HMAC',hash:'SHA-256'},false,['sign']);
  const sig=await crypto.subtle.sign('HMAC',key,encoder.encode('ignispyro-community-v1\u0000'+currentHour+'\u0000'+actor));
  return [...new Uint8Array(sig)].map(x=>x.toString(16).padStart(2,'0')).join('');
}
async function readJson(req){
  if(!/^application\/json(?:\s*;\s*charset=utf-8)?$/i.test(req.headers.get('Content-Type')??''))return {error:415};
  const stated=req.headers.get('Content-Length');
  if(stated!==null&&(!/^\d+$/.test(stated)||Number(stated)>MAX_BODY_BYTES))return {error:413};
  if(!req.body)return {error:400};
  const reader=req.body.getReader();
  const bytes=new Uint8Array(MAX_BODY_BYTES);
  let length=0;
  try{
    while(true){
      const {value,done}=await reader.read();
      if(done)break;
      if(length+value.length>MAX_BODY_BYTES){try{await reader.cancel();}catch{}return {error:413};}
      bytes.set(value,length);length+=value.length;
    }
    const value=JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(bytes.subarray(0,length)));
    if(!value||typeof value!=='object'||Array.isArray(value))return {error:400};
    return {value};
  }catch{return {error:400};}
  finally{reader.releaseLock();}
}
const dataError={400:'invalid_json',413:'body_too_large',415:'json_required'};
const exact=(value,keys)=>Object.keys(value).length===keys.length&&keys.every(k=>Object.hasOwn(value,k));
function normalize(value){
  if(!exact(value,['category','lat','lon'])||!CATEGORIES.has(value.category)||
    !Number.isFinite(value.lat)||!Number.isFinite(value.lon)||
    value.lat<36.70||value.lat>42.20||value.lon< -9.80||value.lon> -6.10)return null;
  return {category:value.category,lat:Math.round(value.lat*100),lon:Math.round(value.lon*100)};
}
function show(row,moderator=false){
  return {id:row.id,category:row.category,lat:row.lat_cell/100,lon:row.lon_cell/100,
    expiresAt:ISO(row.expires_at),source:'community',
    ...(moderator?{submittedAt:ISO(row.submitted_at),state:'pending'}:{status:'moderated'})};
}
async function prune(env,now){
  // Conservative retention: scheduled hourly; queries hide expired rows even if cron fails.
  await env.DB.batch([
    env.DB.prepare('DELETE FROM incidents WHERE expires_at<=?').bind(now),
    env.DB.prepare('DELETE FROM admission_rate WHERE hour<?').bind(hour(now)-1),
  ]);
}
export function makeWorker({clock=()=>Math.floor(Date.now()/1000),uuid=()=>crypto.randomUUID()}={}){
 return {
  async fetch(req,env,ctx){
   const url=new URL(req.url);
   const p=url.pathname;
   const isPublic=p===PUBLIC_ENDPOINT;
   const submission=p===SUBMIT_ENDPOINT;
   const queue=p===MOD_PREFIX+'queue';
   const candidate=p.startsWith(MOD_PREFIX)?p.slice(MOD_PREFIX.length):'';
   const decision=UUID.test(candidate);
   if(!isPublic&&!submission&&!queue&&!decision)return fail(404,'not_found');
   if(!active(env))return fail(503,'community_unavailable');
   if(url.search)return fail(400,'unexpected_query');
   if(req.method!==(isPublic||queue?'GET':'POST'))return fail(405,'method_not_allowed',{Allow:isPublic||queue?'GET':'POST'});
   const now=clock();
   try{
    if(isPublic){
      const {results}=await env.DB.prepare(
        'SELECT id,category,lat_cell,lon_cell,expires_at FROM incidents WHERE state=\'approved\' AND expires_at>? ORDER BY moderated_at DESC,id LIMIT 60'
      ).bind(now).all();
      return reply(200,{items:results.map(x=>show(x)),advisory:true});
    }
    const actor=await identity(ctx,submission?env.REPORT_AUD:env.MODERATOR_AUD);
    if(!actor)return fail(403,'verified_access_required');
    if(queue){
      const {results}=await env.DB.prepare(
        'SELECT id,category,lat_cell,lon_cell,submitted_at,expires_at FROM incidents WHERE state=\'pending\' AND expires_at>? ORDER BY submitted_at,id LIMIT 60'
      ).bind(now).all();
      return reply(200,{items:results.map(x=>show(x,true))});
    }
    if(req.headers.get('Origin')!==env.COMMUNITY_ORIGIN)return fail(403,'origin_not_allowed');
    const data=await readJson(req);
    if(data.error)return fail(data.error,dataError[data.error]);
    if(submission){
      const v=normalize(data.value);
      if(!v)return fail(422,'invalid_report');
      const id=uuid();
      const rateKey=await rateDigest(env.RATE_HMAC_SECRET,actor,hour(now));
      const saved=await env.DB.prepare(
        'INSERT INTO incident_intake(id,category,lat_cell,lon_cell,submitted_at,rate_key) VALUES (?,?,?,?,?,?) RETURNING id'
      ).bind(id,v.category,v.lat,v.lon,now,rateKey).first();
      if(!saved)return fail(429,'report_limit_reached',{'Retry-After':String(3600-now%3600)});
      return reply(202,{id,state:'pending',expiresAt:ISO(now+3600)});
    }
    if(!exact(data.value,['decision'])||!['approve','reject'].includes(data.value.decision))return fail(422,'invalid_decision');
    const state=data.value.decision==='approve'?'approved':'rejected';
    const result=await env.DB.prepare(
      'UPDATE incidents SET state=?,moderated_at=? WHERE id=? AND state=\'pending\' AND expires_at>? RETURNING id'
    ).bind(state,now,candidate.toLowerCase(),now).first();
    return result?reply(200,{id:result.id,state}):fail(409,'report_not_pending_or_expired');
   }catch{return fail(503,'community_unavailable');}
  },
  async scheduled(_event,env,ctx){if(active(env))ctx.waitUntil(prune(env,clock()));},
 };
}
export default makeWorker();
