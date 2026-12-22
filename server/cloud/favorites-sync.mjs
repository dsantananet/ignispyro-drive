const API='/api/favorites', INTERNAL='/internal/favorites-v1';
const privateJSON=(status,body)=>Response.json(body,{status,headers:{'Cache-Control':'private, no-store','Referrer-Policy':'no-referrer'}});
const deny=(status,error)=>privateJSON(status,{error});
const configuredURL=value=>{try{const u=new URL(value);return u.protocol==='https:'&&!u.username&&!u.password&&!u.search&&!u.hash?u:null;}catch{return null;}};
const MAX_TEXT=4096, WINDOW=60000, MAX_READS=60, MAX_WRITES=12;
const cleanName=s=>typeof s==='string'?s.normalize('NFC').trim():'';
function validRevision(r){return Number.isSafeInteger(r)&&r>=0;}
export function normalizeSlots(values){
 if(!Array.isArray(values)||values.length>5)return null;
 const result=[],used=new Set();
 for(const x of values){
  if(!x||typeof x!=='object'||Array.isArray(x)||Object.keys(x).sort().join(',')!=='lat,lon,name,slot'||!Number.isInteger(x.slot)||x.slot<0||x.slot>4||used.has(x.slot))return null;
  const name=cleanName(x.name);
  if(!name||Array.from(name).length>40||/[\x00-\x1f\x7f]/.test(name)||!Number.isFinite(x.lon)||!Number.isFinite(x.lat)||Math.abs(x.lon)>180||Math.abs(x.lat)>85)return null;
  used.add(x.slot);result.push({slot:x.slot,name,lon:Number(x.lon.toFixed(5)),lat:Number(x.lat.toFixed(5))});
 }return result.sort((a,b)=>a.slot-b.slot);
}
async function boundedJSON(m,max=MAX_TEXT){
 const stream=m.body?.getReader();if(!stream)throw Error('missing');
 const decoder=new TextDecoder('utf-8',{fatal:true});let text='',bytes=0;
 try{while(true){const {done,value}=await stream.read();if(done)break;bytes+=value.byteLength;
  if(bytes>max){void stream.cancel();throw Error('limit');}text+=decoder.decode(value,{stream:true});
 }return JSON.parse(text+decoder.decode());}finally{stream.releaseLock();}
}
const basic=(id,secret)=>'Basic '+btoa([id,secret].map(s=>new URLSearchParams([['',s]]).toString().slice(1)).join(':'));
export function createIntrospector(config,{fetcher=fetch,now=Date.now}={}){
 const issuer=configuredURL(config.issuer),endpoint=configuredURL(config.introspectionEndpoint);
 const clients=Array.isArray(config.clientIds)?config.clientIds.filter(x=>typeof x==='string'&&x):[];
 if(!issuer||!endpoint||issuer.origin!==endpoint.origin||!config.audience||!config.credentialsId||!config.credentialsSecret||clients.length===0)return null;
 return async token=>{
  const r=await fetcher(endpoint.href,{method:'POST',redirect:'error',headers:{
   'Content-Type':'application/x-www-form-urlencoded','Accept':'application/json','Authorization':basic(config.credentialsId,config.credentialsSecret)
  },body:new URLSearchParams({token,token_type_hint:'access_token'}),signal:AbortSignal.timeout(4200)});
  if(!r.ok)throw Error('identity_unavailable');
  const p=await boundedJSON(r,8192);
  if(p?.active!==true)return {status:401};
  const t=Math.floor(now()/1000),aud=Array.isArray(p.aud)?p.aud:[p.aud];
  if(p.iss!==config.issuer||!aud.includes(config.audience)||!clients.includes(p.client_id)||
    typeof p.sub!=='string'||p.sub.length<1||p.sub.length>255||
    !Number.isInteger(p.exp)||p.exp<=t||p.exp>t+900||
    p.nbf!==undefined&&(!Number.isInteger(p.nbf)||p.nbf>t)||
    String(p.token_type??'').toLowerCase()!=='bearer'||
    typeof p.scope!=='string'||!p.scope.split(/\s+/).includes('drive:favorites'))return {status:403};
  return {status:200,issuer:p.iss,subject:p.sub};
 };
}
export function createAccountKey(secret){
 if(typeof secret!=='string'||secret.length<43||secret.length>160)return null;
 const enc=new TextEncoder();
 let keyPromise=null;
 return async ({issuer,subject})=>{
  keyPromise??=crypto.subtle.importKey('raw',enc.encode(secret),{name:'HMAC',hash:'SHA-256'},false,['sign']);
  const digest=await crypto.subtle.sign('HMAC',await keyPromise,enc.encode(JSON.stringify([issuer,subject])));
  return Array.from(new Uint8Array(digest),n=>n.toString(16).padStart(2,'0')).join('');
 };
}
export async function readOperation(req){
 if(req.method==='GET')return req.body?null:{method:'GET'};
 if(!/^application\/json(?:\s*;|$)/i.test(req.headers.get('Content-Type')||''))return null;
 const v=await boundedJSON(req);
 if(!v||typeof v!=='object'||Array.isArray(v)||!validRevision(v.revision))return null;
 if(req.method==='DELETE'&&Object.keys(v).join(',')==='revision')return {method:'DELETE',revision:v.revision};
 if(req.method!=='PUT'||Object.keys(v).sort().join(',')!=='consent,revision,slots'||v.consent!==true)return null;
 const slots=normalizeSlots(v.slots);return slots===null?null:{method:'PUT',revision:v.revision,slots,consent:true};
}
export function createFavoritesEdge({enabled=false,origin,authenticate,accountKey,accountStore,rateBeforeAuth}={}){
 const canonical=configuredURL(origin);
 return async req=>{
  const u=new URL(req.url);
  if(u.pathname!==API||!enabled||!canonical||!authenticate||!accountKey||!accountStore||!rateBeforeAuth)return deny(404,'not_available');
  if(u.origin!==canonical.origin||u.search||req.headers.has('Origin')&&req.headers.get('Origin')!==canonical.origin)return deny(403,'origin');
  if(!['GET','PUT','DELETE'].includes(req.method))return deny(405,'method');
  const header=req.headers.get('Authorization')||'';
  if(!/^Bearer [A-Za-z0-9._~+\/-]{15,2048}={0,2}$/.test(header))return deny(401,'authentication_required');
  let op;try{op=await readOperation(req);}catch{}
  if(!op)return deny(400,'invalid_favorites');
  try{
   if(!await rateBeforeAuth(req))return deny(429,'rate_limit');
   const who=await authenticate(header.slice(7));
   if(who?.status===401)return deny(401,'authentication_required');
   if(who?.status!==200)return deny(403,'token_not_authorized');
   const key=await accountKey(who);
   if(!/^[a-f0-9]{64}$/.test(key))return deny(503,'unavailable');
   return await accountStore(key,op);
  }catch{return deny(503,'unavailable');}
 };
}
export function createFavoritesStorage(ctx,sql,{now=Date.now}={}){
 sql.exec('CREATE TABLE IF NOT EXISTS drive_favorite_record (id INTEGER PRIMARY KEY, revision INTEGER NOT NULL, slots TEXT NOT NULL)');
 sql.exec('CREATE TABLE IF NOT EXISTS drive_favorite_rate (id INTEGER PRIMARY KEY, window_start INTEGER NOT NULL, reads INTEGER NOT NULL, writes INTEGER NOT NULL)');
 return async req=>{
  if(new URL(req.url).pathname!==INTERNAL||!['GET','PUT','DELETE'].includes(req.method))return deny(404,'not_available');
  let op;try{op=await readOperation(req);}catch{}
  if(!op)return deny(400,'invalid_favorites');
  try{return ctx.storage.transactionSync(()=>{
   const t=Math.floor(now()/WINDOW),stored=[...sql.exec('SELECT window_start,reads,writes FROM drive_favorite_rate WHERE id=1')][0];
   let reads=stored?.window_start===t?stored.reads:0,writes=stored?.window_start===t?stored.writes:0;
   const mutation=op.method!=='GET';
   if(mutation?++writes>MAX_WRITES:++reads>MAX_READS)return deny(429,'rate_limit');
   sql.exec('INSERT OR REPLACE INTO drive_favorite_rate VALUES (1,?,?,?)',t,reads,writes);
   const v=[...sql.exec('SELECT revision,slots FROM drive_favorite_record WHERE id=1')][0];
   const current={revision:v?.revision??0,slots:v?JSON.parse(v.slots):[]};
   if(!mutation)return privateJSON(200,current);
   if(current.revision!==op.revision)return privateJSON(409,{error:'revision_conflict',...current});
   const result={revision:current.revision+1,slots:op.method==='DELETE'?[]:op.slots};
   if(!validRevision(result.revision))return deny(503,'unavailable');
   sql.exec('INSERT OR REPLACE INTO drive_favorite_record VALUES (1,?,?)',result.revision,JSON.stringify(result.slots));
   return privateJSON(200,result);
  });}catch{return deny(503,'unavailable');}
 };
}
export function favoritesDO(binding){
 return (account,op)=>{
  const stub=binding.get(binding.idFromName('drive-favorites-v1:'+account));
  if(op.method==='GET')return stub.fetch('https://favorites.internal'+INTERNAL,{method:'GET'});
  const {method,...body}=op;return stub.fetch('https://favorites.internal'+INTERNAL,{method,headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});
 };
}
