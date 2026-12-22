import assert from 'node:assert/strict';
import {createGoogleFavoritesWeb} from '../dist/google-favorites-web.mjs';
let calls=[],config,listener,local=[{slot:0,name:'Ponto local',lat:40,lon:-7}],copied=0,sessionKey='test-csrf';
const cloud=[{slot:0,name:'Ponto cloud',lat:39,lon:-7},{slot:1,name:'Ponto comum',lat:38,lon:-8}];
const fetcher=async(url,input)=>{
 calls.push([url,input.method,input.body&&JSON.parse(input.body),input.headers]);
 if(url.endsWith('/config'))return Response.json({enabled:true,webClientId:'fixture.apps.googleusercontent.com'});
 if(url.endsWith('/challenge'))return Response.json({challengeId:'test-challenge',nonce:'test-nonce'},{status:201});
 if(url.endsWith('/session'))return Response.json({authenticated:true,csrfToken:'test-csrf'},{status:201});
 if(url.endsWith('/status'))return Response.json({authenticated:true,csrfToken:sessionKey});
 if(url.endsWith('/logout'))return Response.json({signedOut:true});
 if(url==='/api/favorites'){
  if(input.method==='GET')return Response.json({revision:2,slots:cloud});
  if(input.method==='PUT')return Response.json({revision:3,slots:JSON.parse(input.body).slots});
  if(input.method==='DELETE')return Response.json({revision:3,slots:[]});
 }
 throw Error('unexpected');
};
const ui=createGoogleFavoritesWeb({fetcher,readLocal:()=>structuredClone(local),replaceLocal:places=>{copied++;local=places;},doc:{},google:()=>({accounts:{id:{
 initialize(c){config=c;listener=c.callback;},renderButton(){},disableAutoSelect(){}
}}})});
assert.equal(calls.length,0);
await ui.beginLogin({replaceChildren(){}},()=>{});
assert.equal(config.nonce,'test-nonce');assert.equal(config.auto_select,false);
assert.equal(calls.length,2);
await listener({credential:'fixture-Google-ID-token'});
assert.equal(calls.length,3);assert.equal(copied,0);assert(!calls.some(([url])=>url==='/api/favorites'));
let result=await ui.preview();assert.equal(result.plan.conflicts.length,1);
assert.deepEqual(await ui.saveToCloud({0:'cloud'}),{status:400});assert.equal(calls.length,5);
assert.deepEqual(await ui.saveToCloud({}, {consent:true}),{status:409,requiresChoice:true});assert.equal(calls.length,5);
assert.equal((await ui.saveToCloud({0:'local'},{consent:true})).status,200);
assert.deepEqual(calls.at(-1)[2],{revision:2,slots:[local[0],cloud[1]],consent:true});
assert.equal(calls.at(-1)[3]['X-Drive-CSRF'],'test-csrf');assert.equal(copied,0);
await ui.preview();assert(ui.copyMergedToDevice({0:'local'},true));assert.equal(copied,1);assert.equal(local.length,2);
await ui.preview();assert.equal((await ui.deleteCloud(false)).status,400);
assert.equal((await ui.deleteCloud(true)).status,200);assert.equal(local.length,2);
let copyReview=await ui.preview();assert.equal(copyReview.status,200);
assert.equal((await ui.copyFavoriteToDevice(0)).status,400);
assert.deepEqual(await ui.copyFavoriteToDevice(0,{confirmed:true}),{status:409,requiresReplace:true});
const writes=()=>calls.filter(([url,method])=>url==='/api/favorites'&&method!=='GET').length;
const before=writes();
assert.equal((await ui.copyFavoriteToDevice(0,{confirmed:true,replaceConfirmed:true})).status,200);
assert.equal(local[0].name,cloud[0].name);assert.equal(local[1].name,cloud[1].name);assert.equal(writes(),before);
await ui.preview();sessionKey='different-account';
assert.equal((await ui.copyFavoriteToDevice(1,{confirmed:true})).status,401);
assert.equal(writes(),before);assert.equal((await ui.preview()).status,401);
sessionKey='test-csrf';await ui.restore();
assert.equal((await ui.logout()).status,200);
assert.equal((await ui.preview()).status,401);
assert(!calls.some(([url])=>url.includes('gmail')||url.includes('drive.google')));
console.log('PASS mock GIS callback, no sync on login, explicit upload and merge conflicts, CSRF, local copy only, cloud deletion separates local, logout');
