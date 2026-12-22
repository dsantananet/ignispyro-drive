import {coverage} from './route-adapter.mjs';
const mime = 'application/vnd.mapbox-vector-tile';
const unavailable = (status) => new Response(null,{status,headers:{'Cache-Control':'no-store'}});
export function createTrafficHandler({fetcher=fetch}={}) {
  return async (r, env, requestProvider=fetcher) => {
    const url = new URL(r.url);
    const m = /^\/api\/traffic\/(flow|incidents)\/(\d{1,2})\/(\d{1,7})\/(\d{1,7})\.pbf$/.exec(url.pathname);
    if (!m || url.search) return unavailable(404);
    if (r.method!=='GET') return unavailable(405);
    if ((r.headers.has('Origin') && r.headers.get('Origin')!==url.origin) ||
        (r.headers.has('Sec-Fetch-Site') && r.headers.get('Sec-Fetch-Site')!=='same-origin')) return unavailable(403);
    const [,kind,zs,xs,ys]=m, z=Number(zs),x=Number(xs),y=Number(ys),n=2**z;
    if(z<7 || z>17 || x>=n || y>=n) return unavailable(404);
    const lon=x=>x/n*360-180, lat=y=>Math.atan(Math.sinh(Math.PI*(1-2*y/n)))*180/Math.PI;
    const inBounds=([w,s,e,n])=>lon(x+1)>w && lon(x)<e && lat(y)>s && lat(y+1)<n;
    if(!coverage.some(inBounds)) return unavailable(404);
    if(!env.TOMTOM_TRAFFIC_API_KEY || !env.trafficBudget || !env.trafficLimit) return unavailable(503);
    try {
      const rate=await env.trafficLimit(kind);
      if(!rate) return unavailable(429);
      const edgeKey=new Request(url.origin+'/api/traffic/'+kind+'/'+z+'/'+x+'/'+y+'.pbf');
      let cached;
      try { cached=await env.trafficCache?.match(edgeKey); } catch {}
      if(cached) {
        const headers=new Headers(cached.headers);headers.set('Cache-Control','private, no-store');
        return new Response(cached.body,{headers});
      }
      // Must reserve from an atomic monthly counter before making the outbound API call.
      if(!await env.trafficBudget(kind)) return unavailable(429);
      const upstream=await requestProvider('https://api.tomtom.com/maps/orbis/traffic/'+kind+'/vector/tile/'+z+'/'+x+'/'+y,{
        headers:{Accept:mime,'TomTom-Api-Version':'2','TomTom-Api-Key':env.TOMTOM_TRAFFIC_API_KEY,Attributes:kind==='flow'?'tags(relative_speed,road_closure,road_category)':'tags(id,icon_category,description,magnitude_of_delay,delay_in_seconds,start_time,end_time,last_report_time),timeValidity(present)'},
        redirect:'error',signal:AbortSignal.timeout(6000),
      });
      if(upstream.status===429) return unavailable(429);
      if(!upstream.ok || upstream.headers.get('content-type')?.split(';')[0]!==mime) return unavailable(502);
      const raw=upstream.headers.get('cache-control')||'';
      const maxAge=/\bmax-age=(\d+)\b/i.exec(raw);
      const cache=maxAge && !/(?:no-store|no-cache)/i.test(raw) ? 'private, max-age='+Math.min(60,Number(maxAge[1])) : 'no-store';
      const h={'Content-Type':mime,'Cache-Control':cache,'Cross-Origin-Resource-Policy':'same-origin','X-Content-Type-Options':'nosniff'};
      const reply=new Response(upstream.body,{headers:h});
      if(env.trafficCache && env.trafficWaitUntil && maxAge && Number(maxAge[1])>0 &&
         !/(?:private|no-store|no-cache)/i.test(raw) && env.TOMTOM_EDGE_CACHE==='granted'){
        const copy=reply.clone();
        h['Cache-Control']='public, max-age='+Math.min(60,Number(maxAge[1]));
        env.trafficWaitUntil(env.trafficCache.put(edgeKey,new Response(copy.body,{headers:h})).catch(()=>{}));
      }
      return reply;
    } catch { return unavailable(503); }
  };
}
