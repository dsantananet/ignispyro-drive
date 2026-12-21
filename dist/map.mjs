import {localPoint,regions} from './iberia.mjs';
export const BASE_PATH='./data/osm-liberty.json';
export const WMS='https://geo.dgterritorio.gov.pt/wms/ortos2025?SERVICE=WMS&VERSION=1.1.1&REQUEST=GetMap&LAYERS=Ortos2025-RGB&STYLES=&SRS=EPSG:3857&BBOX={bbox-epsg-3857}&WIDTH=256&HEIGHT=256&FORMAT=image/jpeg';
const A23='a23-reference';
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
async function makeVectorMap(){
 const L=globalThis.maplibregl, el=document.getElementById('drive-map'), status=document.getElementById('map-status');
 if(!L){status.textContent='Mapa indisponível neste navegador; o planeador continua disponível.';return null;}
 L.setWorkerUrl(new URL('./vendor/maplibre-gl-csp-worker.js',import.meta.url).href);
 const reply=await fetch(BASE_PATH);if(!reply.ok)throw Error('Mapa base indisponível');
 const base=await reply.json(), hybrid=hybridStyle(base);
 const map=new L.Map({container:el,style:base,center:[-4.1,40.1],zoom:5.25,hash:false,renderWorldCopies:false,attributionControl:false});
 map.addControl(new L.AttributionControl({compact:true}),'bottom-right');
 map.addControl(new L.NavigationControl({showCompass:false}),'top-right');
 const region=document.getElementById('view-region');
 function fitRegion(){map.fitBounds(regions[region.value]||regions.iberia,{padding:24,duration:0});}
 region.addEventListener('change',()=>{fitRegion();closePicker();});map.once('load',fitRegion);
 let pins=[],mode='streets',healthy=false;let failedImagery=false;
 let routePoints=null,navMarker=null;
 const buttons=['streets','hybrid'].map(id=>document.getElementById(id));
 function styleState(){const c=document.getElementById('show-a23');if(map.getLayer(A23))map.setLayoutProperty(A23,'visibility',c.checked?'visible':'none');}
 function insert(){
  if(!map.getSource('ip23')){
   map.addSource('ip23',{type:'geojson',data:'./data/a23-ip.geojson',attribution:'Infraestruturas de Portugal, Rede Rodoviária Nacional · CC BY 4.0'});
   map.addLayer({id:A23,type:'line',source:'ip23',minzoom:7,paint:{'line-color':'#5ce9e7','line-width':3.5,'line-opacity':0.92}});
  }
  styleState();syncRoute();
 }
 map.on('style.load',insert);
 map.on('idle',()=>{if(!healthy){healthy=true;status.textContent='Seleciona os locais para os veres no mapa. A linha azul é a A23 de referência.'}});
 map.on('error',e=>{if(mode==='hybrid'&&e.sourceId==='sentinel'){failedImagery=true;status.textContent='Alguns mosaicos de satélite não carregaram. As ruas continuam disponíveis.'}});
 buttons.forEach(button=>button.addEventListener('click',()=>{closePicker();if(mode===button.id)return;mode=button.id;failedImagery=false;for(const b of buttons)b.setAttribute('aria-pressed',String(b.id===mode));map.setStyle(mode==='hybrid'?hybrid:base,{diff:false});status.textContent=mode==='hybrid'?mapCaption:'Ruas e nomes OpenStreetMap.'}));
 document.getElementById('show-a23').addEventListener('change',styleState);
 function markers(origin,dest){
  for(const p of pins)p.remove();pins=[];
  const data=[[mapPoint(origin),'Partida','start'],[mapPoint(dest),'Destino','end']].filter(x=>x[0]);
  for(const [point,text,type] of data){const e=document.createElement('span');e.className='drive-pin '+type;e.title=text;const p=new L.Marker({element:e}).setLngLat(point).setPopup(new L.Popup().setText(text)).addTo(map);pins.push(p)}
  if(data.length===2){map.fitBounds(new L.LngLatBounds(data[0][0],data[1][0]),{padding:48,maxZoom:14,duration:0});}
  else if(data.length===1){map.easeTo({center:data[0][0],zoom:11,duration:0});}
  if(!failedImagery)status.textContent=data.length?'Locais marcados. O itinerário é calculado na app de navegação escolhida.':'Este destino ainda não tem uma posição no mapa. Experimenta coordenadas ou abre a app de navegação.';
 }
 function syncRoute(){
  const data={type:'FeatureCollection',features:routePoints?[{type:'Feature',geometry:{type:'LineString',coordinates:routePoints},properties:{}}]:[]};
  const source=map.getSource('drive-route');
  if(source){source.setData(data);return;}
  map.addSource('drive-route',{type:'geojson',data});
  const layout={'line-cap':'round','line-join':'round'};
  map.addLayer({id:'drive-route-casing',type:'line',source:'drive-route',layout,paint:{'line-color':'#143341','line-width':9}});
  map.addLayer({id:'drive-route-line',type:'line',source:'drive-route',layout,paint:{'line-color':'#45efa5','line-width':5}});
 }
 function setRoute(points){
  routePoints=points?.length>1?points:null;
  if(map.isStyleLoaded())syncRoute();
  if(routePoints){const b=new L.LngLatBounds();for(const point of routePoints)b.extend(point);map.fitBounds(b,{padding:48,maxZoom:15,duration:0});}
 }
 function setNavPosition(point){
  if(!point){navMarker?.remove();navMarker=null;return;}
  if(navMarker){navMarker.setLngLat(point);return;}
  const element=document.createElement('span');element.className='nav-gps';
  navMarker=new L.Marker({element}).setLngLat(point).addTo(map);
 }
 return {markers,setRoute,setNavPosition};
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
 L.control.zoom({position:'topright'}).addTo(map);
 const region=document.getElementById('view-region');const fitRegion=()=>map.fitBounds((regions[region.value]||regions.iberia).map(([lon,lat])=>[lat,lon]),{padding:[10,10]});
 fitRegion();region.addEventListener('change',()=>{fitRegion();closePicker();});
 const streets=L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{attribution:'© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',maxZoom:19,keepBuffer:1}).addTo(map);
 map.createPane('satellite'); map.getPane('satellite').style.zIndex=235;
 map.createPane('aerial'); map.getPane('aerial').style.zIndex=250;
 const lower=L.tileLayer(SENTINEL_TILES,{attribution:satellite.attribution,maxNativeZoom:satellite.maxzoom,maxZoom:20,keepBuffer:1,pane:'satellite'});
 const orthos=Object.entries(hybridSources).map(([id,c])=>L.tileLayer.wms(c.base,{layers:c.layer,format:'image/png',transparent:true,version:'1.3.0',attribution:c.attribution,bounds:[[c.bounds[1],c.bounds[0]],[c.bounds[3],c.bounds[2]]],maxNativeZoom:c.zoom,maxZoom:20,keepBuffer:1,pane:'aerial'}));
 const road=L.geoJSON(await fetch('./data/a23-ip.geojson').then(r=>r.json()),{style:{color:'#42d9d4',weight:4,opacity:.93}}).addTo(map);
 const labelIcons=L.layerGroup(['Castelo Branco, Portugal','Fundão, Portugal','Covilhã, Portugal','Lisboa, Portugal','Porto, Portugal','Madrid, Espanha','Badajoz, Espanha','Sevilla, Espanha','Barcelona, Espanha','Funchal, Portugal','Ponta Delgada, Portugal','Las Palmas de Gran Canaria, Espanha'].flatMap(label=>{
  const p=mapPoint(label); if(!p)return [];
  const e=document.createElement('span');e.textContent=label.split(',')[0];
  return [L.marker([p[1],p[0]],{icon:L.divIcon({className:'town-label',html:e,iconSize:[110,20],iconAnchor:[55,10]}),interactive:false})];
 }));
 let mode='streets',pins=[],hasTiles=false;
 streets.on('tileload',()=>{if(mode==='streets'&&!hasTiles){hasTiles=true;status.textContent='Mapa de ruas ligado. A linha azul é a A23 de referência.'}});
 for(const orto of orthos)orto.on('tileload',()=>{if(mode==='hybrid'&&!hasTiles){hasTiles=true;status.textContent=mapCaption+' Vista compatível.'}});
 function syncRoad(){const on=document.getElementById('show-a23').checked;if(on&&!map.hasLayer(road))road.addTo(map);if(!on&&map.hasLayer(road))map.removeLayer(road);}
 document.getElementById('show-a23').addEventListener('change',syncRoad);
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
  status.textContent=data.length?'Locais marcados. O itinerário é calculado na app de navegação escolhida.':'Este destino ainda não tem uma posição no mapa. Experimenta coordenadas ou abre a app de navegação.';
 }
 let routeOverlay=null,navPosition=null;
 function setRoute(points){
  if(routeOverlay){routeOverlay.remove();routeOverlay=null;}
  if(points?.length>1){routeOverlay=L.polyline(points.map(([lng,lat])=>[lat,lng]),{color:'#29cf92',weight:6}).addTo(map);map.fitBounds(routeOverlay.getBounds(),{padding:[40,40],maxZoom:15});}
 }
 function setNavPosition(point){
  if(!point){navPosition?.remove();navPosition=null;return;}
  const ll=[point[1],point[0]];
  if(navPosition)navPosition.setLatLng(ll);
  else navPosition=L.circleMarker(ll,{radius:8,color:'white',weight:2,fillColor:'#1669df',fillOpacity:1}).addTo(map);
 }
 return {markers,setRoute,setNavPosition};
}
