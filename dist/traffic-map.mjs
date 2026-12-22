import {tomtomKinds} from './incident-icons.mjs';
export const trafficAttribution='<a href="https://www.tomtom.com/legal/" target="_blank" rel="noopener">© TomTom</a>';
const closure=['==',['get','road_closure'],true];
const speed=['number',['get','relative_speed'],-1];
const filter=['any',closure,['>=',speed,0]];
export function trafficStyle(origin) {
  const tiles=[new URL('/api/traffic/flow/',origin).href+'{z}/{x}/{y}.pbf'];
  const source={type:'vector',tiles,attribution:trafficAttribution,minzoom:7,maxzoom:17};
  const common={type:'line',source:'drive-traffic','source-layer':'Traffic flow',filter,layout:{'line-cap':'round','line-join':'round'}};
  const color=['case',closure,'#111827',['step',speed,'#fa4040',0.15,'#ff8600',0.35,'#ffd522',0.75,'#58ee79']];
  return {source,layers:[
    {...common,id:'drive-traffic-outline',paint:{'line-color':['case',closure,'#f8fafc',color],'line-width':6,'line-opacity':0.57,'line-blur':1}},
    {...common,id:'drive-traffic-flow',paint:{'line-color':color,'line-width':3}}
  ]};
}
export function incidentStyle(origin){
 const source={type:'vector',tiles:[new URL('/api/traffic/incidents/',origin).href+'{z}/{x}/{y}.pbf'],
  attribution:trafficAttribution,minzoom:7,maxzoom:17};
 return {source,layers:[{id:'drive-incident-points',source:'drive-incidents','source-layer':'Traffic incident points',
  type:'symbol',minzoom:7,layout:{
   'icon-image':['match',['get','icon_category_0'],...Object.keys(tomtomKinds).filter(k=>k!=='unknown').flatMap(k=>[k,'drive-incident-'+k]),'drive-incident-unknown'],
   'icon-allow-overlap':true,'icon-ignore-placement':true,'icon-size':0.9}}]};
}
