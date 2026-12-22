const answer=(status,value)=>Response.json(value,{status,headers:{'Cache-Control':'private, no-store'}});
const internal='/internal/google-drive-auth-v1';
const epoch=()=>Math.floor(Date.now()/1000);
const hashes=/^[a-f0-9]{64}$/;
export class GoogleDriveAuthDO{
 constructor(ctx){this.kv=ctx.storage;}
 async fetch(req){
  if(new URL(req.url).pathname!==internal||req.method!=='POST')return answer(404,{error:'not_found'});
  try{
   const {op,kind,value}=await req.json();
   if(!['session','challenge'].includes(kind))return answer(400,{error:'invalid'});
   if(op==='create'){
    if(!value||!Number.isInteger(value.exp)||value.exp<=epoch())return answer(400,{error:'invalid'});
    const created=await this.kv.transaction(async tx=>{
     if(await tx.get(kind))return false;
     await tx.put(kind,value);await tx.setAlarm(value.exp*1000);return true;
    });
    return answer(created?201:409,{ok:created});
   }
   if(op==='read'&&kind==='session'){
    const s=await this.kv.get(kind);return answer(200,{value:s?.exp>epoch()?s:null});
   }
   if(op==='revoke'&&kind==='session'){await this.kv.delete(kind);return answer(200,{ok:true});}
   if(op==='consume'&&kind==='challenge'){
    const result=await this.kv.transaction(async tx=>{
     const v=await tx.get(kind);
     if(!v||v.exp<=epoch()||v.exp<=value.now||v.client!==value.client||v.binding!==value.binding)return null;
     await tx.delete(kind);return {nonce:v.nonce};
    });
    return answer(200,{value:result});
   }
   return answer(400,{error:'invalid'});
  }catch{return answer(503,{error:'unavailable'});}
 }
 async alarm(){
  const records=await this.kv.get(['session','challenge']);
  let next=Infinity;
  for(const [k,v] of records){
   if(v.exp<=epoch())await this.kv.delete(k);
   else next=Math.min(next,v.exp);
  }
  if(Number.isFinite(next))await this.kv.setAlarm(next*1000);
 }
}
export function googleAuthDOStore(binding){
 const call=async(kind,key,op,value)=>{
  if(!['session','challenge'].includes(kind)||!hashes.test(key))throw Error('invalid partition');
  const stub=binding.get(binding.idFromName('drive-google-'+kind+':'+key));
  const r=await stub.fetch('https://google-drive-auth.internal'+internal,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({kind,op,value})});
  if(!r.ok)throw Error('auth storage unavailable');
  return r.json();
 };
 return {
  create:async(kind,key,value)=>{const r=await call(kind,key,'create',value);if(!r.ok)throw Error('duplicate');},
  read:async(kind,key)=>(await call(kind,key,'read')).value,
  revoke:async(kind,key)=>{await call(kind,key,'revoke');},
  consumeChallenge:async(key,value)=>(await call('challenge',key,'consume',value)).value
 };
}
