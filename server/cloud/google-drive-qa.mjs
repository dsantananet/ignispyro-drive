import assert from 'node:assert/strict';
import {generateKeyPair,exportJWK,SignJWT,createLocalJWKSet} from 'jose';
import {DatabaseSync} from 'node:sqlite';
import {createGoogleTokenVerifier,googleAuthService} from './google-drive-auth.mjs';
import {googleFavoritesEdge} from './google-favorites-edge.mjs';
import {createAccountKey,createFavoritesStorage,favoritesDO} from './favorites-sync.mjs';
const hosted='https://drive.example.org',webClientId='600-testing-web.apps.googleusercontent.com',androidClientId='600-testing-android.apps.googleusercontent.com';
let now=Date.now(),rate=true;
const keys=await generateKeyPair('RS256',{extractable:true}),jwk=await exportJWK(keys.publicKey);
const jwks=createLocalJWKSet({keys:[{...jwk,kid:'fixture-key',alg:'RS256',use:'sig'}]});
const verify=createGoogleTokenVerifier({webClientId,androidClientId,jwks,now:()=>now});
const store=new Map();
const adapter={
 async create(kind,k,v){assert.match(k,/^[a-f0-9]{64}$/);assert(!store.has(kind+k));store.set(kind+k,v);},
 async read(kind,k){return store.get(kind+k);},async revoke(kind,k){store.delete(kind+k);},
 async consumeChallenge(k,c){const v=store.get('challenge'+k);if(!v||v.client!==c.client||v.binding!==c.binding||v.exp<=c.now)return null;store.delete('challenge'+k);return {nonce:v.nonce};}
};
const config={enabled:true,origin:hosted,webClientId,androidClientId,verify,store:adapter,rate:async()=>rate,accountKey:createAccountKey('synthetic_32_byte_approved_compatibility_fixture_key'),now:()=>now};
const auth=googleAuthService(config),vapid=new Map();
const binding={idFromName(x){assert.match(x,/^drive-favorites-v1:[0-9a-f]{64}$/);return x;},get(x){
 if(!vapid.has(x)){
  const db=new DatabaseSync(':memory:'),sql={exec(q,...args){const s=db.prepare(q);return /^SELECT/i.test(q)?s.all(...args):(s.run(...args),[]);}};
  const ctx={storage:{transactionSync(fn){db.exec('BEGIN');try{const v=fn();db.exec('COMMIT');return v;}catch(e){db.exec('ROLLBACK');throw e;}}}};
  vapid.set(x,createFavoritesStorage(ctx,sql,{now:()=>now}));
 }
 return {fetch(url,op){return vapid.get(x)(new Request(url,op));}};
}};
const fav=googleFavoritesEdge({enabled:true,origin:hosted,auth,accountStore:favoritesDO(binding)});
const sign=(sub,client,nonce,over={})=>new SignJWT({nonce,azp:client==='web'?webClientId:androidClientId,...over})
 .setProtectedHeader({alg:'RS256',kid:'fixture-key'}).setIssuer('https://accounts.google.com')
 .setAudience(over.aud??webClientId).setSubject(sub).setIssuedAt(Math.floor(now/1000))
 .setExpirationTime(over.exp??Math.floor(now/1000)+180).sign(keys.privateKey);
const request=(path,{web,token,cookie,csrf,body,method='POST',origin}={})=>new Request(hosted+path,{method,headers:{
 ...(web?{Origin:origin||hosted,'Sec-Fetch-Site':'same-origin'}:{}),...(token?{Authorization:'Bearer '+token}:{}),...(cookie?{Cookie:cookie}:{}),
 ...(csrf?{'X-Drive-CSRF':csrf}:{}),...(body===undefined?{}:{'Content-Type':'application/json'})
 },...(body===undefined?{}:{body:JSON.stringify(body)})});
const base='/api/auth/google';
const cookieAt=(r,key)=>r.headers.getSetCookie().find(c=>c.startsWith(key+'='))?.split(';')[0];
async function start(client){const web=client==='web';const r=await auth.route(request(base+'/challenge',{web,body:{client}}));assert.equal(r.status,201);return {challenge:await r.json(),binding:cookieAt(r,'__Host-igdrive_signin')};}
async function finish(client,sub,{over,badin=null}={}){
 const {challenge,binding}=await start(client),idToken=await sign(sub,client,challenge.nonce,over);
 const init={web:client==='web',cookie:badin||binding,body:{client,challengeId:challenge.challengeId,idToken}};
 const result=await auth.route(request(base+'/session',init));return {result,init};
}
assert.equal((await googleAuthService({...config,enabled:false}).route(request(base+'/config',{method:'GET'}))).status,404);
assert.equal((await auth.route(request(base+'/challenge',{web:true,origin:'https://other.example',body:{client:'web'}}))).status,403);
assert.equal((await finish('web','process-a',{badin:'__Host-igdrive_signin='+'A'.repeat(43)})).result.status,401);
assert.equal((await finish('web','process-a',{over:{aud:'fake.apps.googleusercontent.com'}})).result.status,401);
assert.equal((await finish('android','process-a',{over:{azp:webClientId}})).result.status,401);
assert.equal((await finish('web','process-a',{over:{nonce:'B'.repeat(43)}})).result.status,401);
assert.equal((await finish('web','process-a',{over:{exp:Math.floor(now/1000)-61}})).result.status,401);
const pair=await finish('web','person-A');assert.equal(pair.result.status,201);
const webCookie=cookieAt(pair.result,'__Host-igdrive_session'),webBody=await pair.result.json();
assert.ok(webCookie);assert.equal(webBody.accessToken,undefined);
assert.match(pair.result.headers.getSetCookie()[0],/Secure; HttpOnly; SameSite=Strict; Path=\//);
assert.equal((await auth.route(request(base+'/session',pair.init))).status,401);
const androidA=await (await finish('android','person-A')).result.json(),androidB=await (await finish('android','person-B')).result.json();
assert.equal(androidA.tokenType,'Bearer');assert.equal(androidA.expiresAt-Math.floor(now/1000),1800);
const place={slot:0,name:'Ponto fictício',lat:40.12,lon:-7.52};
const put=body=>fav(request('/api/favorites',{web:true,cookie:webCookie,csrf:webBody.csrfToken,method:'PUT',body}));
assert.equal((await fav(request('/api/favorites',{web:true,cookie:webCookie,method:'PUT',body:{revision:0,slots:[place],consent:true}}))).status,403);
assert.equal((await put({revision:0,slots:[place]})).status,400);
assert.deepEqual(await (await put({revision:0,slots:[place],consent:true})).json(),{revision:1,slots:[place]});
const view=async token=>(await fav(request('/api/favorites',{method:'GET',token}))).json();
assert.deepEqual(await view(androidA.accessToken),{revision:1,slots:[place]});
assert.deepEqual(await view(androidB.accessToken),{revision:0,slots:[]});
const deleted=await fav(request('/api/favorites',{token:androidA.accessToken,method:'DELETE',body:{revision:1}}));
assert.deepEqual(await deleted.json(),{revision:2,slots:[]});
assert.equal((await put({revision:1,slots:[place],consent:true})).status,409);
assert.equal((await auth.route(request(base+'/logout',{web:true,cookie:webCookie}))).status,403);
assert.equal((await auth.route(request(base+'/logout',{web:true,cookie:webCookie,csrf:webBody.csrfToken}))).status,200);
assert.equal((await auth.route(request(base+'/status',{method:'GET',cookie:webCookie}))).status,401);
assert.deepEqual(await view(androidA.accessToken),{revision:2,slots:[]});
assert.equal((await auth.route(request(base+'/logout',{token:androidA.accessToken}))).status,200);
assert.equal((await fav(request('/api/favorites',{token:androidA.accessToken,method:'GET'}))).status,401);
rate=false;assert.equal((await auth.route(request(base+'/challenge',{body:{client:'android'}}))).status,429);rate=true;
now+=1800001;assert.equal((await fav(request('/api/favorites',{token:androidB.accessToken,method:'GET'}))).status,401);
assert([...store.keys()].every(k=>!k.includes('person-')));
console.log('PASS Google signed fixtures, audience/azp/expiry/nonce, single-use, browser bind/CSRF, secure cookies vs bearer, quota, cross-platform account isolation, stale delete, logout and expiry');
