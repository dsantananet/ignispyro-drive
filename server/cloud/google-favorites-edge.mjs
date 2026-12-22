import {readOperation} from './favorites-sync.mjs';
const fail=(s,error)=>Response.json({error},{status:s,headers:{'Cache-Control':'private, no-store'}});
export function googleFavoritesEdge({enabled=false,auth,accountStore,origin}={}){
 return async req=>{
  const u=new URL(req.url);
  if(!enabled||!auth||!accountStore||u.pathname!=='/api/favorites')return fail(404,'not_available');
  if(u.origin!==origin||u.search)return fail(403,'origin');
  if(!['GET','PUT','DELETE'].includes(req.method))return fail(405,'method');
  const owner=await auth.getSession(req,req.method!=='GET');
  if(owner.status!==200)return fail(owner.status,'not_authenticated');
  let op;try{op=await readOperation(req);}catch{}
  if(!op)return fail(400,'invalid_favorites');
  if(!/^[a-f0-9]{64}$/.test(owner.account))return fail(503,'unavailable');
  try{return await accountStore(owner.account,op);}catch{return fail(503,'unavailable');}
 };
}
