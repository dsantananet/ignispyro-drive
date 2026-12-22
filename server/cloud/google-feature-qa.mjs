import assert from 'node:assert/strict';
import {generateKeyPair,exportJWK,SignJWT,createLocalJWKSet} from 'jose';
import {createWorker} from './worker.mjs';
import {createGoogleTokenVerifier} from './google-drive-auth.mjs';
import {googleDriveFeature,createOwnerGooglePanel} from './google-drive-feature.mjs';
const web='465315846016-qkuhav25c50qjlgnisarnclp00a2aijn.apps.googleusercontent.com',android='465315846016-d0vlrcmfnfvbdj7lvoaki8u3der78bqk.apps.googleusercontent.com';
const origin='https://drive.example.org',request=p=>new Request(origin+p);
const env={PUBLIC_ORIGIN:origin,GOOGLE_DRIVE_TEST_ONLY:'on',DRIVE_GOOGLE_WEB_CLIENT_ID:web,DRIVE_GOOGLE_ANDROID_CLIENT_ID:android,
 GOOGLE_DRIVE_AUTH_STORE:{},GOOGLE_DRIVE_FAVORITES_STORE:{},GOOGLE_AUTH_RATE:{},DRIVE_GOOGLE_ACCOUNT_HMAC:'test-hmac-value-for-fixture-only-0123456789-abcdef',DRIVE_GOOGLE_RATE_HMAC:'test-rate-hmac-value-for-fixture-only-0123456789-abcdef'};
for(const p of ['/api/auth/google/config','/api/favorites','/admin/drive-feedback']){
 assert.equal((await createWorker().fetch(request(p),{...env,GOOGLE_FAVORITES_ENABLED:'off'})).status,404);
 assert.equal((await createWorker().fetch(request(p),{...env,GOOGLE_FAVORITES_ENABLED:'on'})).status,404); // No test users
}
let r=await googleDriveFeature({...env,GOOGLE_FAVORITES_ENABLED:'on',DRIVE_GOOGLE_TESTER_EMAILS:'owner@example.org,qa@example.org'})(request('/api/auth/google/config'));
assert.equal(r.status,200);assert.deepEqual(await r.json(),{enabled:true,webClientId:web});
const now=Date.now(),kp=await generateKeyPair('RS256',{extractable:true}),publicJwk=await exportJWK(kp.publicKey);
const jwks=createLocalJWKSet({keys:[{...publicJwk,kid:'qa',alg:'RS256'}]});
const testerEmails=new Set(['owner@example.org','qa@example.org']),nonce='A'.repeat(43);
const verify=createGoogleTokenVerifier({webClientId:web,androidClientId:android,testerEmails,jwks,now:()=>now});
const sign=(email,verified=true)=>new SignJWT({email,email_verified:verified,azp:android,nonce}).setProtectedHeader({alg:'RS256',kid:'qa'})
 .setIssuer('https://accounts.google.com').setSubject('anonymous-fixture-sub').setAudience(web)
 .setIssuedAt(Math.floor(now/1000)).setExpirationTime(Math.floor(now/1000)+60).sign(kp.privateKey);
assert.equal(await verify(await sign('other@example.org'),{client:'android',nonce}),null);
assert.equal(await verify(await sign('owner@example.org',false),{client:'android',nonce}),null);
const person=await verify(await sign('qa@example.org'),{client:'android',nonce});
assert.deepEqual(person,{issuer:'https://accounts.google.com',subject:'anonymous-fixture-sub'});
let session={status:200,client:'web',account:'owner'},summaryReads=0;
const panel=createOwnerGooglePanel({enabled:true,origin,auth:{getSession:async()=>session},ownerAccount:Promise.resolve('owner'),loadSummary:async()=>{
 summaryReads++;return {count:0,windowDays:90,ratings:Object.fromEntries(['interface','gps','navigation','alerts','overall'].map(k=>[k,{count:0,average:null}])),suggestions:['never return this']};
}});
session={status:200,client:'android',account:'owner'};assert.equal((await panel(request('/admin/drive-feedback'))).status,404);
session={status:200,client:'web',account:'other'};assert.equal((await panel(request('/admin/drive-feedback'))).status,404);assert.equal(summaryReads,0);
session={status:200,client:'web',account:'owner'};r=await panel(request('/admin/drive-feedback'));assert.equal(r.status,200);
assert.match(await r.text(),/Não há avaliações registadas/);assert.equal(summaryReads,1);
console.log('PASS production flag off; staging tester allowlist; exact OAuth IDs; verified tester metadata ignored; manager panel blocked for others/native');
