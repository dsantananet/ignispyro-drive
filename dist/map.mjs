import {createPOIMarker} from './local-pois.mjs';
import {createFavouriteMarker} from './favourites.mjs';
import {attachCommunityIcon,installIncidentIcons,tomtomDetails,tomtomPopup} from './incident-icons.mjs';
import {thermalMarker} from './fire-satellite.mjs';
import {officialMarker} from './fire-official.mjs';
import {trafficStyle,incidentStyle} from './traffic-map.mjs';
import {localPoint,regions} from './iberia.mjs';
export const BASE_PATH='./data/osm-liberty.json';
export const WMS='https://geo.dgterritorio.gov.pt/wms/ortos2025?SERVICE=WMS&VERSION=1.1.1&REQUEST=GetMap&LAYERS=Ortos2025-RGB&STYLES=&SRS=EPSG:3857&BBOX={bbox-epsg-3857}&WIDTH=256&HEIGHT=256&FORMAT=image/jpeg';
export const ROAD_DATA='./data/rede-rodoviaria-ip.geojson';
export const ES_ROAD_DATA='./data/rede-rodoviaria-es-rce.geojson';
const networks=[
 {id:'roads-pt',url:ROAD_DATA,credit:'Infraestruturas de Portugal, Rede Rodoviária Nacional · CC BY 4.0'},
 {id:'roads-es',url:ES_ROAD_DATA,credit:'Ministerio de Transportes y Movilidad Sostenible (España), HERMES · licencia de datos abiertos'}
];
function closePicker(){const menu=document.getElementById('map-picker');if(menu)menu.open=false;}
export const mapPoint=localPoint;
export const SENTINEL_TILES='https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless_3857/default/g/{z}/{y}/{x}.jpg';
const satellite={type:'raster',tileSize:256,tiles:[SENTINEL_TILES],maxzoom:14,attribution:'EOxCloudless · EOX IT Services GmbH (dados Copernicus Sentinel 2016 modificados), CC BY 4.0'};
const hybridSources={
 dgt:{base:'https://geo.dgterritorio.gov.pt/wms/ortos2025',layer:'Ortos2025-RGB',bounds:[-9.60,36.89,-6.14,42.23],attribution:'DGT, Ortofotos 2025 · CC BY 4.0',zoom:20},
 pnoa:{base:'https://www.ign.es/wms-inspire/pnoa-ma',layer:'OI.OrthoimageCoverage',bounds:[-18.25,27.5,4.6,44.1],attribution:'© Instituto Geográfico Nacional (Espanha), PNOA · CC BY 4.0',zoom:19},
 madeira:{base:'https://irig-sig.madeira.gov.pt/ows/pg/qwc_config/DIR_orto_mosaico',layer:'Ortos',bounds:[-17.35,32.35,-16.15,33.2],attribution:'DROTe / iRIG Madeira, Ortofotomapas RAM 2023',zoom:19}
};
export const imageryIds=['sentinel',...Object.keys(hybridSources)];
function configuredLayers(){
 return Object.fromEntries(Object.entries(hybridSources).map(([id,c])=>[id,{type:'raster',tileSize:256,tiles:[c.base+'?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap&LAYERS='+c.layer+'&STYLES=&CRS=EPSG:3857&BBOX={bbox-epsg-3857}&WIDTH=256&HEIGHT=256&FORMAT=image/png&TRANSPARENT=TRUE'],bounds:c.bounds,maxzoom:c.zoom,attribution:c.attribution}]));
}
const mapCaption='Híbrido: ortofotos em Portugal continental, Espanha e Madeira; Sentinel-2 nos Açores e onde não houver ortofoto.';
export function hybridStyle(base){
 const isOverlay=x=>['transportation','transportation_name','place','water_name'].includes(x['source-layer']);
 const overlays=base.layers.filter(isOverlay)
   .map(x=>x.type==='symbol'&&x.layout?.['text-field']?{...x,paint:{...x.paint,'text-color':'#ffffff','text-halo-color':'#102938','text-halo-width':1.4}}:x);
 return {...base,sources:{...base.sources,sentinel:satellite,...configuredLayers()},
 layers:[...base.layers.filter(x=>!isOverlay(x)),...imageryIds.map(id=>({id:'photo-'+id,type:'raster',source:id,paint:{'raster-fade-duration':0}})),...overlays]};
}
function reportMarker(title,draft=false,icon='!'){
 const el=document.createElement(draft?'span':'button');
 el.className='community-marker'+(draft?' is-draft':'');
 if(!draft){el.type='button';el.setAttribute('aria-label',title);}
 else el.setAttribute('aria-hidden','true');
 el.textContent=draft?'＋':icon;el.title=title;
 return el;
}
function reportPopup(title,expires){
 const box=document.createElement('div'), label=document.createElement('strong'), valid=document.createElement('div');
 label.textContent=title;valid.textContent=expires;box.append(label,valid);return box;
}
function communityHooks(el,map,makeMarker,pointFromClick,focus){
 let markers=[],thermal=[],official=[],favourites=[],localPOIs=[],draft=null;
 const api={
  setReports(reports){
   for(const marker of markers)marker.remove();markers=[];
   for(const report of reports){
    const title=report.title+' · Por confirmar';
    const node=reportMarker(title,false,report.icon);
    attachCommunityIcon(node,report.type);
    const popup=reportPopup(title,report.validUntil);
    if(Number.isFinite(report.created)){const t=document.createElement('div');t.textContent='Publicado: '+new Date(report.created).toISOString().slice(0,16).replace('T',' ')+' UTC';popup.append(t);}
    const source=document.createElement('div');source.textContent='Fonte: Comunidade IGNISPYRO · relato por confirmar';popup.append(source);
    markers.push(makeMarker([report.lon,report.lat],node,popup,false));
   }
  },
  setThermal(detections){
   for(const marker of thermal)marker.remove();thermal=[];
   for(const detection of detections){const {marker,popup}=thermalMarker(detection);thermal.push(makeMarker(detection.point,marker,popup,false));}
  },
  setOfficialFire(fires){
   for(const marker of official)marker.remove();official=[];
   for(const fire of fires){const {marker,popup}=officialMarker(fire);official.push(makeMarker(fire.point,marker,popup,false));}
  },
  setLocalPOIs(items,onPick){
   for(const marker of localPOIs)marker.remove();localPOIs=[];
   for(const item of items)localPOIs.push(makeMarker([item.lon,item.lat],createPOIMarker(item,onPick),null,false));
  },
  setFavourites(items,useDestination){
   for(const marker of favourites)marker.remove();favourites=[];
   for(const item of items){const {marker,popup}=createFavouriteMarker(item,useDestination);favourites.push(makeMarker(item.point,marker,popup,false));}
  },
  setDraft(point){
   draft?.remove();draft=null;
   if(point)draft=makeMarker(point,reportMarker('Ponto escolhido para o alerta',true),null,true);
  },
  focus,
  setPicking(flag){el.classList.toggle('community-picking',flag);},
  subscribe(onView,onPoint){
   const click=e=>onPoint(pointFromClick(e));
   map.on('moveend',onView);map.on('click',click);
   return ()=>{map.off('moveend',onView);map.off('click',click);};
  },
  view(){
   const b=map.getBounds(),c=map.getCenter();
   return {zoom:map.getZoom(),bbox:[b.getWest(),b.getSouth(),b.getEast(),b.getNorth()],center:[c.lng,c.lat]};
  }
 };
 return api;
}

const VEHICLE_MARKS={
 car:'M3 11l2-5h14l2 5v8h-3v-2H6v2H3zm3-1h12l-1-2H7zm0 3v2h3v-2zm9 0v2h3v-2z',
 motorcycle:'M6 20a4 4 0 1 1 3.9-5H11l1.5-3L11 9H8V7h5l3 5a4 4 0 1 1-1.6 1.4L14 12l-2 5h-2.1A4 4 0 0 1 6 20zm0-6a2 2 0 1 0 0 4 2 2 0 0 0 0-4zm12 0a2 2 0 1 0 0 4 2 2 0 0 0 0-4z',
 van:'M3 6h12l5 4 2 5v3h-2a3 3 0 0 1-6 0H9a3 3 0 0 1-6 0H2V7zm12 3v4h5l-1.4-2.2zm2 7a1 1 0 1 0 0 2 1 1 0 0 0 0-2zm-11 0a1 1 0 1 0 0 2 1 1 0 0 0 0-2z',
 truck:'M1 5h14v8h2V8h3l3 4v6h-3a3 3 0 0 1-6 0H8a3 3 0 0 1-6 0H1zm18 5v3h2l-1-3zm-2 6a1 1 0 1 0 0 2 1 1 0 0 0 0-2zm-12 0a1 1 0 1 0 0 2 1 1 0 0 0 0-2z'
};
function vehicleIcon(){
 const el=document.createElement('span'),body=document.createElement('span'),arrow=document.createElement('span');
 const ns='http://www.w3.org/2000/svg',svg=document.createElementNS(ns,'svg'),path=document.createElementNS(ns,'path');
 el.className='drive-live-vehicle';el.setAttribute('aria-hidden','true');
 body.className='drive-live-body';arrow.className='drive-live-heading';arrow.hidden=true;
 svg.setAttribute('viewBox','0 0 24 24');svg.append(path);body.append(svg);el.append(arrow,body);
 return {el,paint(vehicle,course,bearing){
  el.dataset.vehicle=vehicle;el.dataset.course=course===null?'':String(Math.round(course));
  path.setAttribute('d',VEHICLE_MARKS[vehicle]||VEHICLE_MARKS.car);
  arrow.hidden=course===null;
  if(course!==null)arrow.style.transform='rotate('+(course-bearing)+'deg)';
 }};
}
const gpsZoom=(accuracy,current,min)=>accuracy>65?Math.max(8,Math.min(14,Math.floor(Math.log2(2000000/accuracy)))):Math.max(min,current);
function freeGPSHooks(map,{position,focus,bearing=()=>0}){
 let marker=null,icon=null,fix=null;
 function paint(){if(fix&&icon){icon.paint(fix.vehicle,fix.course,bearing());icon.el.classList.toggle('free-gps-approximate',Boolean(fix.approximate));}}
 const manual=cb=>{map.on('dragstart',cb);return ()=>map.off('dragstart',cb);};
 if(typeof map.getBearing==='function')map.on('rotate',paint);
 return {show(next){
  fix=next;
  if(!next){marker?.remove();marker=null;icon=null;return;}
  if(!marker){icon=vehicleIcon();marker=position(next.point,icon.el);}
  else marker.move(next.point);
  paint();
 },focus,manual,position};
}

async function makeVectorMap(){
 const L=globalThis.maplibregl, el=document.getElementById('drive-map'), status=document.getElementById('map-status');
 if(!L){status.textContent='Mapa indisponível neste navegador; o planeador continua disponível.';return null;}
 L.setWorkerUrl(new URL('./vendor/maplibre-gl-csp-worker.js',import.meta.url).href);
 const reply=await fetch(BASE_PATH);if(!reply.ok)throw Error('Mapa base indisponível');
 const base=await reply.json(), hybrid=hybridStyle(base);
 const map=new L.Map({container:el,style:base,center:[-4.1,40.1],zoom:5.25,hash:false,renderWorldCopies:false,attributionControl:false});
 map.addControl(new L.AttributionControl({compact:true}),'bottom-right');
 const region=document.getElementById('view-region');
 function fitRegion(){map.fitBounds(regions[region.value]||regions.iberia,{padding:24,duration:0});}
 region.addEventListener('change',()=>{fitRegion();closePicker();});map.once('load',fitRegion);
 let pins=[],mode='streets',healthy=false;let failedImagery=false;
 let routePoints=null,navMarker=null;
 const trafficStatus=document.getElementById('traffic-status'), incidentStatus=document.getElementById('incident-status');
 const overlayList=[
  {id:'drive-traffic',control:document.getElementById('show-live-traffic'),output:trafficStatus,definition:trafficStyle(location.origin),label:'Trânsito'},
  {id:'drive-incidents',control:document.getElementById('show-live-incidents'),output:incidentStatus,definition:incidentStyle(location.origin),label:'Incidentes'}
 ];
 const failures=new Set();
 const incidentList=document.getElementById('visible-incident-list');
 let detailsPopup=null,detailsKey='';
 function openIncident(detail,point=detail.point,move=false){
  if(el.classList.contains('community-picking'))return;
  detailsPopup?.remove();
  if(move)map.easeTo({center:point,duration:0});
  detailsPopup=new L.Popup({offset:18}).setLngLat(point).setDOMContent(tomtomPopup(detail)).addTo(map);
 }
 function visibleIncidents(){
  const enabled=overlayList[1].control.checked&&map.getLayer('drive-incident-points');
  const current=enabled?map.queryRenderedFeatures({layers:['drive-incident-points']}):[];
  const byId=new Map();
  for(const candidate of current){
   const entry=tomtomDetails(candidate);if(!entry)continue;
   const key=entry.id||entry.category+':'+entry.point.map(n=>n.toFixed(5)).join(',');
   if(!byId.has(key)&&byId.size<10)byId.set(key,entry);
  }
  const key=JSON.stringify([...byId.values()]);if(key===detailsKey)return;detailsKey=key;
  incidentList.replaceChildren(...[...byId.values()].map(item=>{
   const li=document.createElement('li'),button=document.createElement('button');button.type='button';button.className='secondary';
   button.textContent=item.title;button.addEventListener('click',()=>openIncident(item,item.point,true));li.append(button);return li;
  }));
 }
 map.on('click','drive-incident-points',e=>{const d=tomtomDetails(e.features?.[0]);if(d)openIncident(d);});
 map.on('mouseenter','drive-incident-points',()=>{if(!el.classList.contains('community-picking'))map.getCanvas().style.cursor='pointer';});
 map.on('mouseleave','drive-incident-points',()=>{map.getCanvas().style.cursor='';});
 function write(x,kind,text){
  if(x.output.dataset.state!==kind){x.output.dataset.state=kind;x.output.textContent=text;}
 }
 function state(){
  visibleIncidents();
  for(const x of overlayList){
   if(x.id==='drive-incidents')x.output.hidden=!x.control.checked;
   if(!x.control.checked){write(x,'off',x.label+' desligado');continue;}
   if(map.getZoom()<7){write(x,'zoom','Aproxima para ver '+x.label.toLowerCase());continue;}
   const ids=x.definition.layers.map(l=>l.id).filter(id=>map.getLayer(id));
   const visible=ids.length&&map.queryRenderedFeatures({layers:ids}).length>0;
   if(visible){write(x,failures.has(x.id)?'partial':'visible',x.label+': dados '+(failures.has(x.id)?'parciais':'TomTom visíveis'));continue;}
   if(failures.has(x.id)){write(x,'unavailable',x.label+': feed indisponível nesta vista');continue;}
   if(!ids.length||!map.isSourceLoaded(x.id)){write(x,'pending',x.label+': a verificar dados…');continue;}
   write(x,'empty',x.label+': sem dados nesta vista');
  }
 }
 function insertTraffic(){
  for(const x of overlayList){
   if(!x.control.checked){
    for(const l of x.definition.layers)if(map.getLayer(l.id))map.removeLayer(l.id);
    if(map.getSource(x.id))map.removeSource(x.id);
    failures.delete(x.id);if(x.id==='drive-incidents')detailsPopup?.remove();continue;
   }
   if(map.getSource(x.id))continue;
   if(x.id==='drive-incidents')installIncidentIcons(map);
   map.addSource(x.id,x.definition.source);
   for(const layer of x.definition.layers)map.addLayer(layer,map.getLayer('drive-route-casing')?'drive-route-casing':undefined);
  }
  state();
 }
 for(const x of overlayList)x.control.addEventListener('change',()=>{if(map.getStyle()?.layers)insertTraffic()});
 map.on('idle',state);
 map.on('error',e=>{if(overlayList.some(x=>x.id===e.sourceId)){failures.add(e.sourceId);state()}});
 map.on('moveend',state);
 const buttons=['streets','hybrid'].map(id=>document.getElementById(id));
 function styleState(){
  const visible=document.getElementById('show-ip').checked?'visible':'none';
  for(const n of networks)for(const id of [n.id+'-casing',n.id+'-reference'])if(map.getLayer(id))map.setLayoutProperty(id,'visibility',visible);
 }
 function insert(){
  for(const n of networks){
   if(map.getSource(n.id))continue;
   map.addSource(n.id,{type:'geojson',data:n.url,attribution:n.credit});
   const layout={'line-cap':'round','line-join':'round'};
   map.addLayer({id:n.id+'-casing',type:'line',source:n.id,minzoom:5,layout,paint:{'line-color':'#143a57','line-width':['interpolate',['linear'],['zoom'],5,0.8,11,3.8,17,7.5],'line-opacity':.78}});
   map.addLayer({id:n.id+'-reference',type:'line',source:n.id,minzoom:5,layout,paint:{'line-color':'#a0dcff','line-width':['interpolate',['linear'],['zoom'],5,0.5,11,1.9,17,4.0],'line-opacity':.95}});
  }
  styleState();insertTraffic();syncRoute();
 }
 map.on('style.load',insert);
 map.on('idle',()=>{if(!healthy){healthy=true;status.textContent='Linhas azuis: rede oficial de estradas de Portugal e Espanha.'}});
 map.on('error',e=>{if(networks.some(n=>n.id===e.sourceId)&&document.getElementById('show-ip').checked)status.textContent='Uma camada da rede oficial não carregou. O mapa base continua disponível.';if(mode==='hybrid'&&e.sourceId==='sentinel'){failedImagery=true;status.textContent='Alguns mosaicos de satélite não carregaram. As ruas continuam disponíveis.'}});
 buttons.forEach(button=>button.addEventListener('click',()=>{closePicker();if(mode===button.id)return;mode=button.id;failedImagery=false;failures.clear();for(const b of buttons)b.setAttribute('aria-pressed',String(b.id===mode));map.setStyle(mode==='hybrid'?hybrid:base,{diff:false});status.textContent=mode==='hybrid'?mapCaption:'Ruas e nomes OpenStreetMap.'}));
 document.getElementById('show-ip').addEventListener('change',styleState);
 function markers(origin,dest){
  for(const p of pins)p.remove();pins=[];
  const data=[[mapPoint(origin),'Partida','start'],[mapPoint(dest),'Destino','end']].filter(x=>x[0]);
  for(const [point,text,type] of data){const e=document.createElement('span');e.className='drive-pin '+type;e.title=text;const p=new L.Marker({element:e}).setLngLat(point).setPopup(new L.Popup().setText(text)).addTo(map);pins.push(p)}
  if(data.length===2){map.fitBounds(new L.LngLatBounds(data[0][0],data[1][0]),{padding:48,maxZoom:14,duration:0});}
  else if(data.length===1){map.easeTo({center:data[0][0],zoom:11,duration:0});}
  if(!failedImagery)status.textContent=data.length?'Locais marcados.':'Este destino ainda não tem uma posição no mapa. Experimenta escrever coordenadas.';
 }

 function syncRoute(){
  const data={type:'FeatureCollection',features:routePoints?[{type:'Feature',geometry:{type:'LineString',coordinates:routePoints},properties:{}}]:[]};
  const source=map.getSource('drive-route');
  if(source){source.setData(data);return;}
  map.addSource('drive-route',{type:'geojson',data});
  const layout={'line-cap':'round','line-join':'round'};
  map.addLayer({id:'drive-route-casing',type:'line',source:'drive-route',layout,paint:{'line-color':'#fff','line-width':8}});
  map.addLayer({id:'drive-route-line',type:'line',source:'drive-route',layout,paint:{'line-color':'#7041ec','line-width':4}});
 }
 function setRoute(points){
  routePoints=points?.length>1?points:null;
  if(map.getSource('drive-route')||map.isStyleLoaded())syncRoute();
  if(routePoints){const b=new L.LngLatBounds();for(const point of routePoints)b.extend(point);map.fitBounds(b,{padding:48,maxZoom:15,duration:0});}
 }
 function setNavPosition(point){
  if(!point){navMarker?.remove();navMarker=null;return;}
  if(navMarker){navMarker.setLngLat(point);return;}
  const element=document.createElement('span');element.className='nav-gps';
  navMarker=new L.Marker({element}).setLngLat(point).addTo(map);
 }
 const community=communityHooks(el,map,(point,node,popup,draft)=>{
  const marker=new L.Marker({element:node,anchor:'center'}).setLngLat(point);
  if(popup){
   const detail=new L.Popup({offset:18}).setDOMContent(popup);
   marker.setPopup(detail);
   // A real button also supports keyboard activation.
   node.addEventListener('keydown',e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();marker.togglePopup();}});
  }
  return marker.addTo(map);
 },e=>[e.lngLat.lng,e.lngLat.lat],point=>map.easeTo({center:point,zoom:Math.max(12,map.getZoom()),duration:0}));
 const freeGPS=freeGPSHooks(map,{
  position(point,element){const marker=new L.Marker({element}).setLngLat(point).addTo(map);return {move:p=>marker.setLngLat(p),remove:()=>marker.remove()};},
  focus(point,accuracy){map.easeTo({center:point,zoom:gpsZoom(accuracy,map.getZoom(),14.5),duration:0});},
  bearing:()=>map.getBearing()
 });
 return {zoomBy:step=>map.setZoom(map.getZoom()+step),centerOnGPS:freeGPS.focus,pointAt:(x,y)=>{const p=map.unproject([x,y]);return [p.lng,p.lat];},markers,setRoute,setNavPosition,community,freeGPS,setThermal:community.setThermal,setOfficialFire:community.setOfficialFire,setFavourites:community.setFavourites,setLocalPOIs:community.setLocalPOIs};
}

export async function makeMap(){
 try {const v=await makeVectorMap();if(v)return v;}
 catch(e){console.warn('Mapa vetorial indisponível; a usar modo compatível.',String(e?.message||'erro gráfico'));}
 return makeFallback();
}
async function makeFallback(){
 const L=globalThis.L, el=document.getElementById('drive-map'), status=document.getElementById('map-status');
 if(!L)throw Error('Mapa compatível indisponível');
 el.replaceChildren();el.classList.remove('maplibregl-map');
 const map=L.map(el,{scrollWheelZoom:false,zoomControl:false});
 const region=document.getElementById('view-region');const fitRegion=()=>map.fitBounds((regions[region.value]||regions.iberia).map(([lon,lat])=>[lat,lon]),{padding:[10,10]});
 fitRegion();region.addEventListener('change',()=>{fitRegion();closePicker();});
 const streets=L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{attribution:'© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',maxZoom:19,keepBuffer:1}).addTo(map);
 map.createPane('satellite'); map.getPane('satellite').style.zIndex=235;
 map.createPane('aerial'); map.getPane('aerial').style.zIndex=250;
 const lower=L.tileLayer(SENTINEL_TILES,{attribution:satellite.attribution,maxNativeZoom:satellite.maxzoom,maxZoom:20,keepBuffer:1,pane:'satellite'});
 const orthos=Object.entries(hybridSources).map(([id,c])=>L.tileLayer.wms(c.base,{layers:c.layer,format:'image/png',transparent:true,version:'1.3.0',attribution:c.attribution,bounds:[[c.bounds[1],c.bounds[0]],[c.bounds[3],c.bounds[2]]],maxNativeZoom:c.zoom,maxZoom:20,keepBuffer:1,pane:'aerial'}));
 const states=networks.map(n=>({...n,layer:null,load:null}));
 const checkbox=document.getElementById('show-ip');
 function syncRoad(){
  for(const n of states){
   if(!checkbox.checked){if(n.layer&&map.hasLayer(n.layer))n.layer.remove();continue;}
   if(n.layer){if(!map.hasLayer(n.layer))n.layer.addTo(map);continue;}
   if(!n.load)n.load=fetch(n.url).then(r=>{if(!r.ok)throw Error('Rede oficial');return r.json();}).then(data=>{
    n.layer=L.geoJSON(data,{attribution:n.credit,interactive:false,style:{color:'#78c7f7',weight:2,opacity:.88}});
    if(checkbox.checked)n.layer.addTo(map);
   }).catch(()=>{n.load=null;if(checkbox.checked)status.textContent='Uma camada da rede oficial não carregou. O mapa base continua disponível.'});
  }
 }
 const labelIcons=L.layerGroup(['Castelo Branco, Portugal','Fundão, Portugal','Covilhã, Portugal','Lisboa, Portugal','Porto, Portugal','Madrid, Espanha','Badajoz, Espanha','Sevilla, Espanha','Barcelona, Espanha','Funchal, Portugal','Ponta Delgada, Portugal','Las Palmas de Gran Canaria, Espanha'].flatMap(label=>{
  const p=mapPoint(label); if(!p)return [];
  const e=document.createElement('span');e.textContent=label.split(',')[0];
  return [L.marker([p[1],p[0]],{icon:L.divIcon({className:'town-label',html:e,iconSize:[110,20],iconAnchor:[55,10]}),interactive:false})];
 }));
 let mode='streets',pins=[],hasTiles=false;
 streets.on('tileload',()=>{if(mode==='streets'&&!hasTiles){hasTiles=true;status.textContent='Mapa de ruas ligado. Linhas azuis: rede oficial de estradas de Portugal e Espanha.'}});
 for(const orto of orthos)orto.on('tileload',()=>{if(mode==='hybrid'&&!hasTiles){hasTiles=true;status.textContent=mapCaption+' Vista compatível.'}});
 checkbox.addEventListener('change',syncRoad);
 void syncRoad();
 for(const id of ['streets','hybrid'])document.getElementById(id).addEventListener('click',()=>{
  closePicker();if(mode===id)return;mode=id;hasTiles=false;
  for(const key of ['streets','hybrid'])document.getElementById(key).setAttribute('aria-pressed',String(key===mode));
  if(mode==='hybrid'){lower.addTo(map);for(const orto of orthos)orto.addTo(map);labelIcons.addTo(map);status.textContent=mapCaption;}else{map.removeLayer(lower);for(const orto of orthos)map.removeLayer(orto);map.removeLayer(labelIcons);status.textContent='Mapa de ruas OpenStreetMap.';}
  syncRoad();
 });
 status.textContent='Mapa de ruas · modo compatível.';
 function markers(origin,dest){
  for(const p of pins)p.remove();pins=[];
  const data=[[mapPoint(origin),'Partida','#167747'],[mapPoint(dest),'Destino','#e0531e']].filter(x=>x[0]);
  for(const [[lon,lat],title,color] of data){pins.push(L.circleMarker([lat,lon],{radius:8,color:'white',weight:2,fillColor:color,fillOpacity:1}).bindTooltip(title).addTo(map));}
  if(data.length===2)map.fitBounds(data.map(x=>[x[0][1],x[0][0]]),{padding:[40,40],maxZoom:14});
  else if(data.length===1)map.setView([data[0][0][1],data[0][0][0]],11);
  status.textContent=data.length?'Locais marcados.':'Este destino ainda não tem uma posição no mapa. Experimenta escrever coordenadas.';
 }
 const flowControl=document.getElementById('show-live-traffic');flowControl.disabled=true;document.getElementById('show-live-incidents').disabled=true;
 document.getElementById('traffic-status').textContent='Trânsito indisponível na vista compatível';
 let routeOverlay=null,navPosition=null;
 function setRoute(points){
  routeOverlay?.remove();routeOverlay=null;
  if(points?.length>1){routeOverlay=L.polyline(points.map(([lng,lat])=>[lat,lng]),{color:'#7041ec',weight:6}).addTo(map);map.fitBounds(routeOverlay.getBounds(),{padding:[40,40],maxZoom:15});}
 }
 function setNavPosition(point){
  if(!point){navPosition?.remove();navPosition=null;return;}
  const ll=[point[1],point[0]];
  if(navPosition)navPosition.setLatLng(ll);
  else navPosition=L.circleMarker(ll,{radius:8,color:'white',weight:2,fillColor:'#1669df',fillOpacity:1}).addTo(map);
 }
 const community=communityHooks(el,map,([lon,lat],node,popup,draft)=>{
  const marker=L.marker([lat,lon],{icon:L.divIcon({className:'community-leaflet-marker',html:node,iconSize:[29,29],iconAnchor:[14,14]}),interactive:!draft,keyboard:false});
  if(popup)marker.bindPopup(popup);
  return marker.addTo(map);
 },e=>[e.latlng.lng,e.latlng.lat],([lon,lat])=>map.setView([lat,lon],Math.max(12,map.getZoom()),{animate:false}));
 const freeGPS=freeGPSHooks(map,{
  position([lon,lat],element){
   const marker=L.marker([lat,lon],{icon:L.divIcon({className:'drive-live-leaflet',html:element,iconSize:[38,38],iconAnchor:[19,19]}),interactive:false,keyboard:false}).addTo(map);
   return {move:([x,y])=>marker.setLatLng([y,x]),remove:()=>marker.remove()};
  },
  focus([lon,lat],accuracy){map.setView([lat,lon],gpsZoom(accuracy,map.getZoom(),14),{animate:false});}
 });
 return {zoomBy:step=>map.setZoom(map.getZoom()+step),centerOnGPS:freeGPS.focus,pointAt:(x,y)=>{const p=map.containerPointToLatLng([x,y]);return [p.lng,p.lat];},markers,setRoute,setNavPosition,community,freeGPS,setThermal:community.setThermal,setOfficialFire:community.setOfficialFire,setFavourites:community.setFavourites,setLocalPOIs:community.setLocalPOIs};
}
