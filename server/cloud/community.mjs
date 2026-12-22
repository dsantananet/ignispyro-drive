const Types=new Set(['accident','closure','hazard','jam','slow','shoulder_vehicle']);
const box=[-32,27,5,45];
const regions=[[-10,35.8,5,44.5],[-31.6,36.7,-24.4,40.1],[-17.5,32.2,-16,33.3],[-18.4,27.3,-13.1,29.7]];
const path='/api/community/reports', internal='/community-v1';
const ttl=3600000, cap=400;
const inBox=(lon,lat,[w,s,e,n])=>lon>=w&&lon<=e&&lat>=s&&lat<=n;
const clean=(o,keys)=>o&&typeof o==='object'&&!Array.isArray(o)&&Object.keys(o).every(k=>keys.includes(k));
const bounds=q=>{
 if(typeof q!=='string'||q.length>96)return null;
 const x=q.split(',');if(x.length!==4||!x.every(n=>/^-?\d+(?:\.\d+)?$/.test(n.trim())))return null;
 const [w,s,e,n]=x.map(Number);
 return w<e&&s<n&&inBox(w,s,box)&&inBox(e,n,box)?[w,s,e,n]:null;
};
const uuid=/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/;
const reply=(body,status=200)=>Response.json(body,{status,headers:{
 'Cache-Control':'no-store','Content-Security-Policy':"default-src 'none'",'X-Content-Type-Options':'nosniff'
}});
const fail=(status,error)=>reply({error},status);
const unavailable=()=>fail(503,'Serviço comunitário indisponível');
const limited=()=>fail(429,'Limite temporário de alertas');
async function read(r){
 const declared=r.headers.get('content-length');if(declared&&Number(declared)>384)throw 413;
 if(!(r.headers.get('content-type')||'').toLowerCase().startsWith('application/json'))throw 415;
 const reader=r.body?.getReader();if(!reader)throw 422;
 let s='',n=0;const decoder=new TextDecoder();
 for(;;){const {value,done}=await reader.read();if(done)break;n+=value.length;
  if(n>384){await reader.cancel();throw 413;}s+=decoder.decode(value,{stream:true});
 }try{return JSON.parse(s+decoder.decode())}catch{throw 422;}
}
async function normalize(r,u,admin){
 if(r.method==='GET'){
  if([...u.searchParams.keys()].join()!=='bbox')return null;
  const bbox=bounds(u.searchParams.get('bbox'));
  return bbox?{kind:'list',bbox}:null;
 }
 if(u.search)return null;
 const data=await read(r);
 if(r.method==='DELETE'){
  if(!clean(data,['id','deleteToken'])||!uuid.test(data.id)||!admin&&!uuid.test(data.deleteToken))return null;
  return {kind:'delete',id:data.id,deleteToken:data.deleteToken,admin};
 }
 if(!clean(data,['type','lon','lat','consent'])||data.consent!==true||!Types.has(data.type)||
   !Number.isFinite(data.lon)||!Number.isFinite(data.lat)||!regions.some(b=>inBox(data.lon,data.lat,b)))return null;
 return {kind:'post',type:data.type,lon:Number(data.lon.toFixed(4)),lat:Number(data.lat.toFixed(4))};
}
export function isCommunity(p){return p===path;}
export function isCommunityInternal(p){return p===internal;}
export async function communityEdge(r,env){
 const u=new URL(r.url);
 if(env.COMMUNITY_REPORTS_ENABLED!=='on'||!env.DRIVE_QUOTA||!env.DRIVE_CLIENT_RATE||!env.COMMUNITY_WRITE_RATE)return unavailable();
 if(!['GET','POST','DELETE'].includes(r.method))return fail(405,'Método inválido');
 const origin=r.headers.get('origin');
 if(u.protocol!=='https:'||u.origin!==env.PUBLIC_ORIGIN||
    origin!==null&&origin!==u.origin||r.method!=='GET'&&origin!==u.origin||
    r.headers.has('sec-fetch-site')&&r.headers.get('sec-fetch-site')!=='same-origin')
   return fail(403,'Origem não autorizada');
 const ip=r.headers.get('cf-connecting-ip');if(!ip)return unavailable();
 try{
  const rate=r.method==='GET'?env.DRIVE_CLIENT_RATE:env.COMMUNITY_WRITE_RATE;
  if(!(await rate.limit({key:'community-v1:'+r.method+':'+ip})).success)return limited();
  if(!(await env.DRIVE_CLIENT_RATE.limit({key:'community-v1:edge-total'})).success)return limited();
  const admin=r.method==='DELETE'&&Boolean(env.COMMUNITY_MODERATION_TOKEN)&&r.headers.get('authorization')==='Bearer '+env.COMMUNITY_MODERATION_TOKEN;
  const payload=await normalize(r,u,admin);if(!payload)return fail(422,'Alerta ou área inválida');
  const scope=env.DRIVE_QUOTA, object=scope.get(scope.idFromName('drive-community-v1-only'));
  return await object.fetch(new Request('https://quota.internal'+internal,{
   method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify(payload)
  }));
 }catch(e){if(e===413||e===415||e===422)return fail(e,'Pedido inválido');return unavailable();}
}
const asPublic=row=>({id:row.id,type:row.type,lon:row.lon,lat:row.lat,status:'unconfirmed',
 createdAt:new Date(row.created_at).toISOString(),expiresAt:new Date(row.expires_at).toISOString()});
export function init(sql){
 sql.exec('CREATE TABLE IF NOT EXISTS community_reports (id TEXT PRIMARY KEY, type TEXT NOT NULL, lon REAL NOT NULL, lat REAL NOT NULL, created_at INTEGER NOT NULL, expires_at INTEGER NOT NULL, removal BLOB NOT NULL)');
 sql.exec('CREATE INDEX IF NOT EXISTS community_expiry ON community_reports(expires_at)');
}
const one=(sql,q,...p)=>[...sql.exec(q,...p)][0];
const deleteExpired=(sql,now)=>sql.exec('DELETE FROM community_reports WHERE expires_at <= ?',now);
export async function cleanupCommunity(ctx,sql,now=Date.now()){
 init(sql);deleteExpired(sql,now);
 const next=one(sql,'SELECT MIN(expires_at) AS next FROM community_reports')?.next;
 if(next!=null)await ctx.storage.setAlarm(Math.max(Date.now()+100,next));
}
const hashed=async token=>new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(token)));
const equal=(a,b)=>a?.length===b?.length&&a.reduce((d,x,i)=>d|(x^b[i]),0)===0;
export async function communityData(r,ctx,sql,now=Date.now()){
 if(r.method!=='POST')return fail(405,'Método inválido');
 const item=await r.json();
 init(sql);
 if(item.kind==='list'){
  const [w,s,e,n]=item.bbox;
  const rows=[...sql.exec('SELECT id,type,lon,lat,created_at,expires_at FROM community_reports WHERE expires_at > ? AND lon BETWEEN ? AND ? AND lat BETWEEN ? AND ? ORDER BY created_at DESC LIMIT 101',now,w,e,s,n)];
  return reply({reports:rows.slice(0,100).map(asPublic),truncated:rows.length>100});
 }
 if(item.kind==='delete'){
  const row=one(sql,'SELECT removal FROM community_reports WHERE id=? AND expires_at > ?',item.id,now);
  if(!row||!item.admin&&!equal(new Uint8Array(row.removal),await hashed(item.deleteToken)))return fail(404,'Alerta não encontrado');
  sql.exec('DELETE FROM community_reports WHERE id=?',item.id);
  return new Response(null,{status:204,headers:{'cache-control':'no-store'}});
 }
 if(item.kind!=='post')return fail(404,'Pedido desconhecido');
 const id=crypto.randomUUID(),deleteToken=crypto.randomUUID(),removal=await hashed(deleteToken);
 const alarm=await ctx.storage.getAlarm();
 if(alarm===null||alarm>now+ttl)await ctx.storage.setAlarm(now+ttl);
 deleteExpired(sql,now);
 const {type,lon,lat}=item;
 // Roughly 85–112 m, same type; a duplicate does not prolong the lifetime.
 const near=one(sql,'SELECT id,type,lon,lat,created_at,expires_at FROM community_reports WHERE type=? AND expires_at > ? AND ABS(lon - ?) <= .001 AND ABS(lat - ?) <= .001 ORDER BY created_at DESC LIMIT 1',type,now,lon,lat);
 if(near)return reply({report:asPublic(near),duplicate:true});
 if(one(sql,'SELECT COUNT(*) AS n FROM community_reports').n>=cap)return limited();
 const exp=now+ttl;
 sql.exec('INSERT INTO community_reports VALUES (?,?,?,?,?,?,?)',id,type,lon,lat,now,exp,removal.buffer);
 return reply({report:asPublic({id,type,lon,lat,created_at:now,expires_at:exp}),deleteToken},201);
}
