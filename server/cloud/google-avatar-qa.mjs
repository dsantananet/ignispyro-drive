import assert from 'node:assert/strict';
import {avatarAccountDO,avatarAccountEdge,createAvatarAccountStorage} from './google-avatar.mjs';
const a='a'.repeat(64),b='b'.repeat(64),origin='https://drive.example.test';
const partitions=new Map();
const binding={idFromName:id=>id,get(id){
 if(!partitions.has(id))partitions.set(id,new Map());
 const m=partitions.get(id),storage={get:k=>m.get(k),put:(k,v)=>m.set(k,v),delete:k=>m.delete(k)};
 return {fetch:(u,init)=>createAvatarAccountStorage(storage)(new Request(u,init))};
}};
const auth={getSession:async(req,mutation)=>{
 const isWeb=req.headers.get('Cookie')==='fixture-web=A',isB=req.headers.get('Authorization')==='Bearer fixture-b';
 if(!isWeb&&!isB)return {status:401};
 if(mutation&&isWeb&&(req.headers.get('Origin')!==origin||req.headers.get('X-Drive-CSRF')!=='fixture'))return {status:403};
 return {status:200,account:isWeb?a:b};
}};
const edge=avatarAccountEdge({enabled:true,origin,auth,accountStore:avatarAccountDO(binding)});
const req=async(method,body,viewer='a',csrf='fixture',url=origin+'/api/profile/avatar')=>{
 const headers={'Content-Type':'application/json'};
 if(viewer==='a'){headers.Cookie='fixture-web=A';headers.Origin=origin;headers['X-Drive-CSRF']=csrf;}
 if(viewer==='b')headers.Authorization='Bearer fixture-b';
 const r=await edge(new Request(url,{method,headers,body:body===undefined?undefined:JSON.stringify(body)}));
 assert.equal(r.headers.get('Cache-Control'),'private, no-store');return [r.status,await r.json()];
};
assert.deepEqual(await req('GET',undefined,'none'),[401,{error:'not_authenticated'}]);
assert.deepEqual(await req('GET'),[200,{avatar:null}]);
assert.equal((await req('PUT',{avatar:'fox'},'a','wrong'))[0],403);
for(const body of [{avatar:'url:https://x'},{avatar:null},{avatar:'fox',account:'b'},{avatar:'toString'},{avatar:'night',note:'x'.repeat(500)}])assert.equal((await req('PUT',body))[0],400);
assert.deepEqual(await req('PUT',{avatar:'fox'}),[200,{avatar:'fox'}]);
assert.deepEqual(await req('GET',undefined,'b'),[200,{avatar:null}]);
assert.deepEqual(await req('PUT',{avatar:'night'},'b'),[200,{avatar:'night'}]);
assert.deepEqual(await req('GET'),[200,{avatar:'fox'}]);
assert.equal((await req('GET',undefined,'a','fixture',origin+'/api/profile/avatar?account='+b))[0],403);
assert.deepEqual(await req('DELETE'),[200,{avatar:null}]);
assert.deepEqual(await req('GET',undefined,'b'),[200,{avatar:'night'}]);
assert.deepEqual([...partitions.keys()],['drive-profile-avatar-v1:'+a,'drive-profile-avatar-v1:'+b]);
assert.deepEqual([...partitions.get('drive-profile-avatar-v1:'+b)], [['profile_avatar','night']]);
const disabled=avatarAccountEdge({enabled:false,origin,auth,accountStore:avatarAccountDO(binding)});
assert.equal((await disabled(new Request(origin+'/api/profile/avatar'))).status,404);
console.log('PASS profile avatar: authenticated, CSRF, exact six enums, no store, no account ID from client, separate per-account objects, clearing one leaves second unchanged, default disabled');
