export const avatarPath='/api/profile/avatar',internalAvatarPath='/internal/profile-avatar-v1';
const values=new Set(['compass','flame','mountain','driver','fox','night']);
const valid=value=>typeof value==='string'&&values.has(value);
const routes=new Set(['GET','PUT','DELETE']);
const json=(status,data)=>Response.json(data,{status,headers:{
 'Cache-Control':'private, no-store','Referrer-Policy':'no-referrer','X-Content-Type-Options':'nosniff'
}});
const fail=(s,error)=>json(s,{error});
async function operation(req){
 if(req.method!=='PUT')return !req.body?{method:req.method}:null;
 if(!/^application\/json(?:\s*;|$)/i.test(req.headers.get('Content-Type')??''))return null;
 const r=req.body?.getReader();if(!r)return null;
 const dec=new TextDecoder('utf-8',{fatal:true});let n=0,s='';
 try{
  while(true){const {value,done}=await r.read();if(done)break;n+=value.length;
   if(n>128){void r.cancel();return null;}s+=dec.decode(value,{stream:true});}
  const doc=JSON.parse(s+dec.decode());
  return Boolean(doc&&typeof doc==='object'&&!Array.isArray(doc)&&Object.keys(doc).join(',')==='avatar'&&valid(doc.avatar))?{method:'PUT',avatar:doc.avatar}:null;
 }catch{return null;}finally{r.releaseLock();}
}
export function avatarAccountEdge({enabled,auth,origin,accountStore}={}){
 return async req=>{
  const u=new URL(req.url);
  if(!enabled||!auth||!accountStore||u.pathname!==avatarPath)return fail(404,'not_available');
  if(u.origin!==origin||u.search)return fail(403,'origin');
  if(!routes.has(req.method))return fail(405,'method');
  const session=await auth.getSession(req,req.method!=='GET');
  if(session.status!==200)return fail(session.status,'not_authenticated');
  if(!/^[a-f0-9]{64}$/.test(session.account))return fail(503,'unavailable');
  try{const op=await operation(req);return op?await accountStore(session.account,op):fail(400,'invalid_avatar');}
  catch{return fail(503,'unavailable');}
 };
}
export function avatarAccountDO(binding){
 return (account,{method,avatar})=>{
  const object=binding.get(binding.idFromName('drive-profile-avatar-v1:'+account));
  const options=method==='PUT'?{method,headers:{'Content-Type':'application/json'},body:JSON.stringify({avatar})}:{method};
  return object.fetch('https://favorites.internal'+internalAvatarPath,options);
 };
}
export function createAvatarAccountStorage(storage){
 return async req=>{
  if(new URL(req.url).pathname!==internalAvatarPath||!routes.has(req.method))return fail(404,'not_available');
  const op=await operation(req);if(!op)return fail(400,'invalid_avatar');
  try{
   if(op.method==='DELETE'){await storage.delete('profile_avatar');return json(200,{avatar:null});}
   if(op.method==='PUT'){await storage.put('profile_avatar',op.avatar);return json(200,{avatar:op.avatar});}
   const stored=await storage.get('profile_avatar');return json(200,{avatar:valid(stored)?stored:null});
  }catch{return fail(503,'unavailable');}
 };
}
