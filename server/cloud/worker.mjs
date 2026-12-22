import {GoogleDriveAuthDO,GoogleFavoritesDO,isGoogleDrivePath,googleDriveFeature} from './google-drive-feature.mjs';
export {GoogleDriveAuthDO,GoogleFavoritesDO};
import {isFeedback,isFeedbackInternal,isFeedbackSummary,isFeedbackSummaryInternal,feedbackEdge,feedbackSummaryEdge,makeFeedbackData} from './feedback.mjs';
import {createPublicGeocodeData,makeSQLPublicGeocodeStore} from './osm-geocode.mjs';
import {handleGeocode} from './geocode.mjs';
import {isOfficialFire,isOfficialFireInternal,createOfficialFireSnapshot,officialFireEdge} from './fire-fogos.mjs';
import {isFireSatellite,isFireSatelliteInternal,createSatelliteSnapshot,satelliteEdge} from './fire-satellite.mjs';
import {isCommunity,isCommunityInternal,communityEdge,communityData,cleanupCommunity} from './community.mjs';
import {handleRoute} from './route-adapter.mjs';
import {createTrafficHandler} from './tomtom-traffic.mjs';

const limits={routes:18000,routes_osrm:18000,traffic:130000,incidents:50000,geocode:1500};
const serviceError=status=>new Response(null,{status,headers:{'Cache-Control':'no-store'}});
export class DriveQuota {
  constructor(ctx,env){this.ctx=ctx;this.sql=ctx.storage.sql;this.satellite=createSatelliteSnapshot(ctx);this.fogos=createOfficialFireSnapshot(ctx,env);
    this.sql.exec('CREATE TABLE IF NOT EXISTS counter (month TEXT PRIMARY KEY, used INTEGER NOT NULL)');
    this.geocodeEnabled=env?.GEOCODE_PROVIDER==='osm-public-beta';
    this.geocode=null;this.feedback=null;this.feedbackEnabled=env?.FEEDBACK_ENABLED==='on';this.feedbackSummaryEnabled=Boolean(env?.FEEDBACK_ADMIN_TOKEN||env?.GOOGLE_FEEDBACK_OWNER_ENABLED==='on'&&env?.GOOGLE_FAVORITES_ENABLED==='on'&&env?.DRIVE_GOOGLE_ADMIN_SUB);
  }
  async fetch(req){
    const pathname=new URL(req.url).pathname;
    if(isFeedbackSummaryInternal(pathname)&&this.feedbackSummaryEnabled){
     this.feedback??=makeFeedbackData(this.ctx,this.sql);
     return this.feedback.summary(req);
    }
    if(isFeedbackInternal(pathname)&&this.feedbackEnabled){
     this.feedback??=makeFeedbackData(this.ctx,this.sql);
     return this.feedback.collect(req);
    }
    if(pathname==='/internal/public-geocode'&&this.geocodeEnabled){
     this.geocode??=createPublicGeocodeData({store:makeSQLPublicGeocodeStore(this.ctx.storage,this.sql)});
     return this.geocode(req);
    }
    if(isOfficialFireInternal(pathname))return this.fogos(req);
    if(isFireSatelliteInternal(pathname))return this.satellite(req);
    if(isCommunityInternal(pathname))return communityData(req,this.ctx,this.sql);
    const type=pathname.slice(1);
    if(req.method!=='POST'||!Object.hasOwn(limits,type)) return serviceError(404);
    const month=new Date().toISOString().slice(0,7);
    this.sql.exec('DELETE FROM counter WHERE month < ?',month);
    const row=[...this.sql.exec('INSERT INTO counter(month,used) VALUES (?,1) ON CONFLICT(month) DO UPDATE SET used=used+1 WHERE used < ? RETURNING used',month,limits[type])][0];
    return serviceError(row?204:429);
  }
  async alarm(){
   if(await this.ctx.storage.get('private_feedback_store')){
    this.feedback??=makeFeedbackData(this.ctx,this.sql);
    return this.feedback.expire();
   }
   await cleanupCommunity(this.ctx,this.sql);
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
 const googleHandlers=new WeakMap();
 return {async fetch(req,env,ctx){
  const u=new URL(req.url);
  if(isGoogleDrivePath(u.pathname)){
   let handler=googleHandlers.get(env);if(!handler){handler=googleDriveFeature(env);googleHandlers.set(env,handler);}
   return handler(req);
  }
  if(isFeedback(u.pathname))return feedbackEdge(req,env);
  if(isFeedbackSummary(u.pathname))return feedbackSummaryEdge(req,env);
  if(isFireSatellite(u.pathname))return satelliteEdge(req,env);
  if(isOfficialFire(u.pathname))return officialFireEdge(req,env);
  if(isCommunity(u.pathname))return communityEdge(req,env);
  if(u.pathname!=='/api/route'&&u.pathname!=='/api/geocode'&&!u.pathname.startsWith('/api/traffic/')) {
   return u.pathname.startsWith('/api/')?serviceError(404):env.ASSETS?.fetch(req)??serviceError(404);
  }
  if(!env.PUBLIC_ORIGIN||!env.DRIVE_QUOTA||!env.DRIVE_CLIENT_RATE) return serviceError(503);
  if(u.protocol!=='https:'||u.origin!==env.PUBLIC_ORIGIN) return serviceError(403);
  const ip=req.headers.get('CF-Connecting-IP');
  if(!ip) return serviceError(503);
  const rate=prefix=>env.DRIVE_CLIENT_RATE.limit({key:prefix+':'+ip});
  if(u.pathname==='/api/geocode'){
   return handleGeocode(req,{origin:env.PUBLIC_ORIGIN,key:env.TOMTOM_API_KEY,provider:env.GEOCODE_PROVIDER||'disabled',rate:async()=>Boolean((await rate('geocode')).success),reserve:()=>reserve(env,'geocode'),
    osm:(query,language)=>env.DRIVE_QUOTA.get(env.DRIVE_QUOTA.idFromName('geocode')).fetch('https://quota.internal/internal/public-geocode',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({query,language})})},fetcher);
  }
  if(u.pathname==='/api/route'){
   return handleRoute(req,{
    PUBLIC_ORIGIN:env.PUBLIC_ORIGIN,
    TOMTOM_API_KEY:env.TOMTOM_API_KEY,
    OSRM_BASE:env.OSRM_BASE,OSRM_ACCESS_TOKEN:env.OSRM_ACCESS_TOKEN,OSRM_FALLBACK:env.OSRM_FALLBACK,
    routeLimit:async()=>Boolean((await rate('route')).success),
    reserve:name=>reserve(env,name)
   },fetcher);
  }

  return traffic(req,{
    TOMTOM_TRAFFIC_API_KEY:env.TOMTOM_TRAFFIC_API_KEY||env.TOMTOM_API_KEY,TOMTOM_EDGE_CACHE:env.TOMTOM_EDGE_CACHE,
    trafficLimit:async kind=>Boolean((await rate(kind)).success),
    trafficBudget:kind=>reserve(env,kind==='flow'?'traffic':'incidents'),
    trafficCache:cache(),trafficWaitUntil:promise=>ctx?.waitUntil(promise)
  },fetcher);
 }};
}
export default createWorker();
