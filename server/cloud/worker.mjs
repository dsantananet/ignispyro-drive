import {handleRoute} from './route-adapter.mjs';
import {createTrafficHandler} from './tomtom-traffic.mjs';

const limits={routes:18000,traffic:180000};
const serviceError=status=>new Response(null,{status,headers:{'Cache-Control':'no-store'}});
export class DriveQuota {
  constructor(ctx){this.ctx=ctx;this.sql=ctx.storage.sql;
    this.sql.exec('CREATE TABLE IF NOT EXISTS counter (month TEXT PRIMARY KEY, used INTEGER NOT NULL)');
  }
  async fetch(req){
    const type=new URL(req.url).pathname.slice(1);
    if(req.method!=='POST'||!Object.hasOwn(limits,type)) return serviceError(404);
    const month=new Date().toISOString().slice(0,7);
    this.sql.exec('DELETE FROM counter WHERE month < ?',month);
    const row=[...this.sql.exec('INSERT INTO counter(month,used) VALUES (?,1) ON CONFLICT(month) DO UPDATE SET used=used+1 WHERE used < ? RETURNING used',month,limits[type])][0];
    return serviceError(row?204:429);
  }
}
async function reserve(env,name) {
  const b=env.DRIVE_QUOTA;
  const r=await b.get(b.idFromName(name)).fetch('https://quota.internal/'+name,{method:'POST'});
  if(r.status===204) return true;
  if(r.status===429) return false;
  throw Error('Quota unavailable');
}
const traffic=createTrafficHandler();
export function createWorker({fetcher=fetch,cache=()=>globalThis.caches?.default}={}){
 return {async fetch(req,env,ctx){
  const u=new URL(req.url);
  if(u.pathname!=='/api/route'&&!u.pathname.startsWith('/api/traffic/')) {
   return u.pathname.startsWith('/api/')?serviceError(404):env.ASSETS?.fetch(req)??serviceError(404);
  }
  if(!env.PUBLIC_ORIGIN||!env.DRIVE_QUOTA||!env.DRIVE_CLIENT_RATE) return serviceError(503);
  if(u.protocol!=='https:'||u.origin!==env.PUBLIC_ORIGIN) return serviceError(403);
  const ip=req.headers.get('CF-Connecting-IP');
  if(!ip) return serviceError(503);
  const rate=prefix=>env.DRIVE_CLIENT_RATE.limit({key:prefix+':'+ip});
  if(u.pathname==='/api/route'){
   if(!env.OSRM_BASE||!env.OSRM_ACCESS_TOKEN) return serviceError(503);
   let configuration;
   try {configuration=new URL(env.OSRM_BASE);} catch {return serviceError(503);}
   if(configuration.origin===u.origin) return serviceError(503);
   const answer=await handleRoute(req,{
    PUBLIC_ORIGIN:env.PUBLIC_ORIGIN,OSRM_BASE:configuration.href,
    ROUTE_RATE:{limit:()=>rate('route')},ROUTE_GLOBAL_RATE:{limit:async()=>({success:await reserve(env,'routes')})}
   },(url,options)=>fetcher(url,{...options,headers:{...options.headers,Authorization:'Bearer '+env.OSRM_ACCESS_TOKEN}}));
   return answer;
  }
  return traffic(req,{
    TOMTOM_TRAFFIC_API_KEY:env.TOMTOM_TRAFFIC_API_KEY,TOMTOM_EDGE_CACHE:env.TOMTOM_EDGE_CACHE,
    trafficLimit:async()=>Boolean((await rate('flow')).success),
    trafficBudget:()=>reserve(env,'traffic'),
    trafficCache:cache(),trafficWaitUntil:promise=>ctx?.waitUntil(promise)
  },fetcher);
 }};
}
export default createWorker();
