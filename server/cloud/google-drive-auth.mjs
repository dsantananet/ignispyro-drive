import {createRemoteJWKSet,jwtVerify} from 'jose';
const canonicalIssuer='https://accounts.google.com';
const issuers=[canonicalIssuer,'accounts.google.com'];
const auth='/api/auth/google';
const sessionName='__Host-igdrive_session',challengeName='__Host-igdrive_signin';
const challengeTTL=5*60,sessionTTL=30*60;
const cookie=(key,value,max)=>key+'='+value+'; Max-Age='+max+'; Secure; HttpOnly; SameSite=Strict; Path=/';
const tokenShape=/^[A-Za-z0-9_-]{43}$/;
const configuredId=x=>typeof x==='string'&&/^[a-z0-9-]+\.apps\.googleusercontent\.com$/.test(x);
export const randomToken=()=>btoa(String.fromCharCode(...crypto.getRandomValues(new Uint8Array(32)))).replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/g,'');
const digest=async s=>Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(s))),n=>n.toString(16).padStart(2,'0')).join('');
const sameCookies=req=>Object.fromEntries((req.headers.get('Cookie')||'').split(';').map(x=>x.trim().split('=',2)).filter(([k,v])=>v&&[sessionName,challengeName].includes(k)));
function response(status,body,cookies=[]){
 const headers=new Headers({'Cache-Control':'private, no-store','Referrer-Policy':'no-referrer'});
 cookies.forEach(x=>headers.append('Set-Cookie',x));
 return Response.json(body,{status,headers});
}
const fail=(s,error)=>response(s,{error});
async function bodyJSON(req,max=7000){
 if(!/^application\/json(?:\s*;|$)/i.test(req.headers.get('Content-Type')||''))throw Error('type');
 const reader=req.body?.getReader();if(!reader)throw Error('body');
 const decoder=new TextDecoder('utf-8',{fatal:true});let text='',n=0;
 try{while(true){const {done,value}=await reader.read();if(done)break;n+=value.byteLength;
  if(n>max){void reader.cancel();throw Error('length');}text+=decoder.decode(value,{stream:true});
 }return JSON.parse(text+decoder.decode());}finally{reader.releaseLock();}
}
export function createGoogleTokenVerifier({webClientId,androidClientId,jwks,testerEmails=null,now=Date.now}){
 if(!configuredId(webClientId)||!configuredId(androidClientId)||webClientId===androidClientId)return null;
 const keys=jwks??createRemoteJWKSet(new URL('https://www.googleapis.com/oauth2/v3/certs'),{timeoutDuration:4000,cooldownDuration:30000,cacheMaxAge:600000});
 return async (token,{client,nonce})=>{
  if(typeof token!=='string'||token.length>6200||!tokenShape.test(nonce))return null;
  try{
   const {payload:p}=await jwtVerify(token,keys,{algorithms:['RS256'],issuer:issuers,audience:webClientId,
    requiredClaims:['iss','aud','exp','iat','sub','nonce'],clockTolerance:15,maxTokenAge:'5m',currentDate:new Date(now())});
   if(p.aud!==webClientId||p.nonce!==nonce||typeof p.sub!=='string'||!/^[A-Za-z0-9._-]{1,255}$/.test(p.sub))return null;
   // Android's authorized party must be the registered native client. Do not relax if live evidence differs.
   if(client==='web'?(p.azp!==undefined&&p.azp!==webClientId):client!=='android'||p.azp!==androidClientId)return null;
   if(testerEmails!==null&&(p.email_verified!==true||typeof p.email!=='string'||!testerEmails.has(p.email.toLowerCase())))return null;
   return {issuer:canonicalIssuer,subject:p.sub};
  }catch(e){
   if(['ERR_JWKS_TIMEOUT','ERR_JWKS_INVALID','ERR_JOSE_GENERIC'].includes(e?.code)||e instanceof TypeError)throw Error('google_unavailable');
   return null;
  }
 };
}
export function googleAuthService({enabled=false,origin,webClientId,androidClientId,verify,store,rate,accountKey,now=Date.now}={}){
 const ok=()=>enabled&&configuredId(webClientId)&&configuredId(androidClientId)&&webClientId!==androidClientId&&typeof origin==='string'&&origin.startsWith('https://')&&verify&&store&&rate&&accountKey;
 function webRequest(req){return req.headers.get('Origin')===origin;}
 function nativeRequest(req){return !req.headers.has('Origin')&&!req.headers.has('Sec-Fetch-Site')&&!req.headers.has('Cookie');}
 const epoch=()=>Math.floor(now()/1000);
 async function getSession(req,mutation=false){
  if(!ok())return {status:404};
  const u=new URL(req.url);
  if(u.origin!==origin||u.search||req.headers.has('Origin')&&!webRequest(req))return {status:403};
  const cookieToken=sameCookies(req)[sessionName],bearer=req.headers.get('Authorization')||'';
  const client=bearer?'android':'web',token=bearer.startsWith('Bearer ')?bearer.slice(7):cookieToken;
  if(!tokenShape.test(token??'')||client==='android'&&(!nativeRequest(req)||cookieToken))return {status:401};
  try{
   if(!await rate(req,'/validate'))return {status:429};
   const hash=await digest(token),s=await store.read('session',hash);
   if(!s||s.client!==client||s.exp<=epoch())return {status:401};
   if(client==='web'&&mutation&&(!webRequest(req)||req.headers.get('X-Drive-CSRF')!==s.csrf))return {status:403};
   return {status:200,...s,hash};
  }catch{return {status:503};}
 }
 async function route(req){
  const u=new URL(req.url);
  if(!ok()||!u.pathname.startsWith(auth+'/'))return fail(404,'not_available');
  if(u.origin!==origin||u.search||req.headers.has('Origin')&&!webRequest(req))return fail(403,'origin');
  const path=u.pathname.slice(auth.length);
  if(path==='/config'&&req.method==='GET')return response(200,{enabled:true,webClientId});
  if(path==='/status'&&req.method==='GET'){
   const s=await getSession(req);return s.status===200?response(200,{authenticated:true,expiresAt:s.exp,...(s.client==='web'?{csrfToken:s.csrf}:{})}):fail(s.status,'authentication_required');
  }
  if(req.method!=='POST')return fail(405,'method');
  if(path==='/logout'){
   const s=await getSession(req,true);
   if(s.status===401)return response(200,{signedOut:true},[cookie(sessionName,'',0)]);
   if(s.status!==200)return fail(s.status,'signout_unavailable');
   try{await store.revoke('session',s.hash);return response(200,{signedOut:true},s.client==='web'?[cookie(sessionName,'',0)]:[]);}
   catch{return fail(503,'signout_unavailable');}
  }
  if(!['/challenge','/session'].includes(path))return fail(404,'not_available');
  let doc;try{doc=await bodyJSON(req);}catch{return fail(400,'invalid_request');}
  const client=doc?.client,web=client==='web';
  if(!doc||typeof doc!=='object'||Array.isArray(doc)||!['android','web'].includes(client)||web&&!webRequest(req)||!web&&!nativeRequest(req))return fail(403,'client');
  try{
   if(!await rate(req,path))return fail(429,'rate_limit');
   if(path==='/challenge'){
    if(Object.keys(doc).length!==1)return fail(400,'invalid_request');
    const challengeId=randomToken(),nonce=randomToken(),binding=web?randomToken():null,exp=epoch()+challengeTTL;
    await store.create('challenge',await digest(challengeId),{client,nonce,binding:binding?await digest(binding):null,exp});
    return response(201,{challengeId,nonce,expiresAt:exp},web?[cookie(challengeName,binding,challengeTTL)]:[]);
   }
   if(Object.keys(doc).sort().join(',')!=='challengeId,client,idToken'||!tokenShape.test(doc.challengeId??'')||typeof doc.idToken!=='string')return fail(400,'invalid_request');
   const id=await digest(doc.challengeId),binding=web?sameCookies(req)[challengeName]:null;
   if(web&&!tokenShape.test(binding??''))return fail(401,'challenge_expired');
   // Consumed atomically before verification; failed attempts require a fresh challenge.
   const c=await store.consumeChallenge(id,{client,binding:binding?await digest(binding):null,now:epoch()});
   if(!c)return fail(401,'challenge_expired');
   const person=await verify(doc.idToken,{client,nonce:c.nonce});
   if(!person)return fail(401,'invalid_google_credential');
   const account=await accountKey(person);
   if(!/^[a-f0-9]{64}$/.test(account))return fail(503,'unavailable');
   const token=randomToken(),exp=epoch()+sessionTTL,csrf=web?randomToken():null;
   if(web){
    const stale=sameCookies(req)[sessionName];
    if(tokenShape.test(stale??''))await store.revoke('session',await digest(stale));
   }
   await store.create('session',await digest(token),{account,client,exp,csrf});
   return response(201,{authenticated:true,expiresAt:exp,...(web?{csrfToken:csrf}:{accessToken:token,tokenType:'Bearer'})},
    web?[cookie(sessionName,token,sessionTTL),cookie(challengeName,'',0)]:[]);
  }catch{return fail(503,'unavailable');}
 }
 return {route,getSession};
}
