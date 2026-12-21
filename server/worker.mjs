// Merge into the Cloudflare Worker serving the PWA; env.OSRM_BASE is YOUR approved production origin.
const time = (ms)=>AbortSignal.timeout(ms);
const json=(data,status)=>Response.json(data,{status,headers:{'cache-control':'no-store','referrer-policy':'no-referrer'}});
const usable = p => Array.isArray(p)&&p.length===2&&p.every(Number.isFinite)&&p[0]>=-32&&p[0]<=5&&p[1]>=27&&p[1]<=45;
function acceptableBase(raw) {
 try{
  const x=new URL(raw);
  if(x.protocol!=='https:'||x.username||x.password||x.search||x.hash||['router.project-osrm.org','routing.openstreetmap.de','valhalla1.openstreetmap.de'].includes(x.hostname))return null;
  return x;
 }catch{return null;}
}
export async function handleRoute(req,env,fetcher=fetch){
 if(req.method!=='POST')return json({error:'Método inválido'},405);
 if(req.headers.get('origin')!==env.PUBLIC_ORIGIN)return json({error:'Origem não autorizada'},403);
 if(!(req.headers.get('content-type')||'').includes('application/json'))return json({error:'Formato inválido'},415);
 const base=acceptableBase(env.OSRM_BASE);
 if(!base||!env.ROUTE_RATE||!env.ROUTE_GLOBAL_RATE)return json({error:'Serviço indisponível'},503);
 const declared=Number(req.headers.get('content-length'));if(declared>256)return json({error:'Pedido demasiado grande'},413);
 try{
  const reader=req.body?.getReader();if(!reader)return json({error:'Pedido inválido'},400);
  const dec=new TextDecoder();
  let body='',n=0;
  while(true){const {value,done}=await reader.read();if(done)break;n+=value.length;if(n>256){await reader.cancel();return json({error:'Pedido demasiado grande'},413);}body+=dec.decode(value,{stream:true});} body+=dec.decode();
  let data;try{data=JSON.parse(body);}catch{return json({error:'Pedido inválido'},400);}
  if(!usable(data?.start)||!usable(data?.end))return json({error:'Coordenadas inválidas'},400);
  const k=req.headers.get('cf-connecting-ip');if(!k)return json({error:'Serviço indisponível'},503);
  const [per,total]=await Promise.all([env.ROUTE_RATE.limit({key:k}),env.ROUTE_GLOBAL_RATE.limit({key:'driving'})]);
  if(!per?.success||!total?.success)return json({error:'Limite temporário'},429);
  const coords=[data.start,data.end].map(p=>p.map(x=>x.toFixed(5)).join(',')).join(';');
  const u=new URL(base);u.pathname=u.pathname.replace(/\/$/,'')+'/route/v1/driving/'+coords;
  u.search='overview=full&steps=true&geometries=geojson&alternatives=false';
  const upstream=await fetcher(u,{signal:time(10000),redirect:'error',headers:{'accept':'application/json','user-agent':'IGNISPYRO Drive route service'}});
  if(!upstream.ok)return json({error:'Motor temporariamente indisponível'},502);
  const cap=5*1024*1024;
  if(Number(upstream.headers.get('content-length'))>cap)return json({error:'Itinerário demasiado detalhado'},422);
  const ur=upstream.body?.getReader();if(!ur)return json({error:'Motor temporariamente indisponível'},502);
  let length=0,txt='';const decoder=new TextDecoder();
  while(true){const {value,done}=await ur.read();if(done)break;length+=value.length;if(length>cap){await ur.cancel();return json({error:'Itinerário demasiado detalhado'},422);}txt+=decoder.decode(value,{stream:true});}
  const out=JSON.parse(txt+decoder.decode());
  if(out.code==='NoRoute'||out.code==='NoSegment')return json({error:'Sem itinerário'},422);
  if(out.code!=='Ok'||!Array.isArray(out.routes)||!out.routes[0])return json({error:'Motor temporariamente indisponível'},502);
  return json({code:'Ok',routes:[out.routes[0]]},200);
 }catch{return json({error:'Motor temporariamente indisponível'},502);}
}
export default{fetch(req,env){return new URL(req.url).pathname==='/api/route'?handleRoute(req,env):env.ASSETS.fetch(req);}};
