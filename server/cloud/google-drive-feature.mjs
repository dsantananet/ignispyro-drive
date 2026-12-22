import {createAccountKey,createFavoritesStorage,favoritesDO} from './favorites-sync.mjs';
import {createGoogleTokenVerifier,googleAuthService} from './google-drive-auth.mjs';
import {GoogleDriveAuthDO,googleAuthDOStore} from './google-drive-store.mjs';
import {googleFavoritesEdge} from './google-favorites-edge.mjs';
import {avatarPath,internalAvatarPath,avatarAccountEdge,avatarAccountDO,createAvatarAccountStorage} from './google-avatar.mjs';
export {GoogleDriveAuthDO};
const favoritePath='/api/favorites',authPrefix='/api/auth/google/',ownerPath='/admin/drive-feedback';
const internal='/internal/favorites-v1';
export const isGoogleDrivePath=p=>p===favoritePath||p===avatarPath||p.startsWith(authPrefix)||p===ownerPath;
const no=()=>new Response('Não encontrado.',{status:404,headers:{'Cache-Control':'private, no-store','X-Content-Type-Options':'nosniff'}});
const entity={'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'};
const esc=s=>String(s).replace(/[&<>"']/g,x=>entity[x]);
const fmt=new Intl.NumberFormat('pt-PT',{maximumFractionDigits:2});
const labels={interface:'Facilidade de utilização',gps:'Localização e GPS',navigation:'Navegação e rotas',alerts:'Utilidade dos alertas e trânsito',overall:'Avaliação global'};
export class GoogleFavoritesDO{
 constructor(ctx){this.ctx=ctx;}
 fetch(req){
  const path=new URL(req.url).pathname;
  if(path===internal){this.readwrite??=createFavoritesStorage(this.ctx,this.ctx.storage.sql);return this.readwrite(req);}
  if(path===internalAvatarPath){this.avatar??=createAvatarAccountStorage(this.ctx.storage);return this.avatar(req);}
  return no();
 }
}
function rateFunction(env){
 // Platform counter receives only a keyed daily digest; neither IP nor digest crosses into favorites storage.
 const encoder=new TextEncoder();
 let keyPromise=null;
 return async (r,purpose)=>{
  const ip=r.headers.get('CF-Connecting-IP');
  if(typeof ip!=='string'||ip.length>45||!/^[a-f0-9:.]+$/i.test(ip))return false;
  keyPromise??=crypto.subtle.importKey('raw',encoder.encode(env.DRIVE_GOOGLE_RATE_HMAC),{name:'HMAC',hash:'SHA-256'},false,['sign']);
  const day=Math.floor(Date.now()/86400000);
  const bytes=new Uint8Array(await crypto.subtle.sign('HMAC',await keyPromise,encoder.encode(day+'|'+ip)));
  const hash=Array.from(bytes,x=>x.toString(16).padStart(2,'0')).join('');
  return Boolean((await env.GOOGLE_AUTH_RATE.limit({key:(purpose==='/validate'?'v:':'s:')+hash})).success);
 };
}
export function createOwnerGooglePanel({enabled=false,origin,auth,ownerAccount,loadSummary}){
 return async req=>{
  const u=new URL(req.url);
  if(!enabled||!ownerAccount||!auth||!loadSummary||u.pathname!==ownerPath||u.origin!==origin||u.search||req.method!=='GET')return no();
  const s=await auth.getSession(req);
  if(s.status!==200||s.client!=='web'||s.account!==await ownerAccount)return no();
  let view='<p>Não foi possível consultar os resultados.</p>',status=503;
  try{
   const data=await loadSummary();
   if(!Number.isSafeInteger(data?.count)||data.count<0||data.windowDays!==90)throw Error('summary');
   const entries=Object.entries(labels).map(([k,label])=>{
    const v=data.ratings?.[k];
    if(!Number.isSafeInteger(v?.count)||v.count<0||v.count>data.count||(v.count===0?v.average!==null:(!Number.isFinite(v.average)||v.average<1||v.average>5)))throw Error('row');
    return '<tr><th scope="row">'+esc(label)+'</th><td>'+fmt.format(v.count)+'</td><td>'+(v.average===null?'—':fmt.format(v.average))+'</td></tr>';
   }).join('');
   view=data.count?'<p>'+fmt.format(data.count)+' avaliações nos últimos 90 dias.</p><table><thead><tr><th>Pergunta</th><th>N</th><th>Média / 5</th></tr></thead><tbody>'+entries+'</tbody></table>':'<p>Não há avaliações registadas nos últimos 90 dias.</p>';
   status=200;
  }catch{}
  return new Response('<!doctype html><html lang="pt-PT"><meta charset="utf-8"><title>Avaliações privadas IGNISPYRO Drive</title><main><h1>Avaliações privadas IGNISPYRO Drive</h1>'+view+'<p>Sem nomes, sugestões, coordenadas ou respostas individuais.</p><a href="/">Voltar ao Drive</a></main></html>',
   {status,headers:{'Content-Type':'text/html;charset=utf-8','Cache-Control':'private, no-store','Referrer-Policy':'no-referrer','X-Content-Type-Options':'nosniff','X-Robots-Tag':'noindex, nofollow, noarchive','Content-Security-Policy':"default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'"}});
 };
}
export function googleDriveFeature(env){
 const enabled=env?.GOOGLE_FAVORITES_ENABLED==='on';
 if(!enabled||!env.GOOGLE_DRIVE_AUTH_STORE||!env.GOOGLE_DRIVE_FAVORITES_STORE||!env.GOOGLE_AUTH_RATE||
    typeof env.DRIVE_GOOGLE_RATE_HMAC!=='string'||env.DRIVE_GOOGLE_RATE_HMAC.length<43||env.DRIVE_GOOGLE_RATE_HMAC.length>160)return async()=>no();
 // Development builds add an explicit verified-email allowlist; it is not an account key and is never stored.
 const testOnly=env.GOOGLE_DRIVE_TEST_ONLY!=='off';
 const testers=testOnly?new Set(String(env.DRIVE_GOOGLE_TESTER_EMAILS||'').toLowerCase().split(',').map(s=>s.trim()).filter(x=>/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(x))):null;
 if(testOnly&&(!testers||testers.size===0||testers.size>10))return async()=>no();
 const creds={webClientId:env.DRIVE_GOOGLE_WEB_CLIENT_ID,androidClientId:env.DRIVE_GOOGLE_ANDROID_CLIENT_ID,testerEmails:testers};
 const verify=createGoogleTokenVerifier(creds),accountKey=createAccountKey(env.DRIVE_GOOGLE_ACCOUNT_HMAC);
 if(!verify||!accountKey)return async()=>no();
 const auth=googleAuthService({enabled,origin:env.PUBLIC_ORIGIN,...creds,verify,store:googleAuthDOStore(env.GOOGLE_DRIVE_AUTH_STORE),rate:rateFunction(env),accountKey});
 const favorite=googleFavoritesEdge({enabled,auth,origin:env.PUBLIC_ORIGIN,accountStore:favoritesDO(env.GOOGLE_DRIVE_FAVORITES_STORE)});
 const avatarOn=env.GOOGLE_PROFILE_AVATAR_ENABLED==='on';
 const avatar=avatarAccountEdge({enabled:avatarOn,auth,origin:env.PUBLIC_ORIGIN,accountStore:avatarAccountDO(env.GOOGLE_DRIVE_FAVORITES_STORE)});
 const ownerOn=env.GOOGLE_FEEDBACK_OWNER_ENABLED==='on'&&typeof env.DRIVE_GOOGLE_ADMIN_SUB==='string'&&/^[A-Za-z0-9._-]{1,255}$/.test(env.DRIVE_GOOGLE_ADMIN_SUB)&&env.DRIVE_QUOTA;
 const panel=createOwnerGooglePanel({enabled:ownerOn,origin:env.PUBLIC_ORIGIN,auth,ownerAccount:ownerOn?accountKey({issuer:'https://accounts.google.com',subject:env.DRIVE_GOOGLE_ADMIN_SUB}):null,
  loadSummary:async()=>{
   const r=await env.DRIVE_QUOTA.get(env.DRIVE_QUOTA.idFromName('private-feedback')).fetch('https://quota.internal/internal/private-feedback-summary',{method:'POST',headers:{'Content-Type':'application/json'},body:'{}'});
   if(!r.ok)throw Error('summary');return r.json();
  }});
 return req=>{
  const path=new URL(req.url).pathname;
  if(path===avatarPath)return avatar(req);
  if(avatarOn&&path===authPrefix+'config')return auth.route(req).then(async r=>r.status===200?Response.json({...await r.json(),avatarSync:true},{headers:r.headers}):r);
  return path===favoritePath?favorite(req):path===ownerPath?panel(req):auth.route(req);
 };
}
