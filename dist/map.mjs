import {coord,compact} from './routes.mjs';
export const BASE_PATH='./data/osm-liberty.json';
export const WMS='https://cartografia.dgterritorio.gov.pt/wms/ortos2025?SERVICE=WMS&VERSION=1.1.1&REQUEST=GetMap&LAYERS=Ortos2025-RGB&STYLES=&SRS=EPSG:3857&BBOX={bbox-epsg-3857}&WIDTH=256&HEIGHT=256&FORMAT=image/jpeg';
const A23='a23-reference';
const towns={'castelo branco, portugal':[-7.4915,39.8222],'fundao, portugal':[-7.5014,40.1392],'covilha, portugal':[-7.5039,40.2804]};
const plain=t=>compact(t).normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase();
export function mapPoint(value){
 const t=plain(value),p=coord(t);
 return p?[p[1],p[0]]:towns[t]??towns[t+', portugal']??null;
}
export function hybridStyle(base){
 const layers=base.layers.filter(x=>['transportation','transportation_name','place','water_name'].includes(x['source-layer']))
   .map(x=>x.type==='symbol'&&x.layout?.['text-field']?{...x,paint:{...x.paint,'text-color':'#ffffff','text-halo-color':'#102938','text-halo-width':1.4}}:x);
 return {...base,sources:{openmaptiles:base.sources.openmaptiles,dgt2025:{type:'raster',tileSize:256,tiles:[WMS],bounds:[-9.60,36.89,-6.14,42.23],maxzoom:20,attribution:'Fonte: Direção-Geral do Território (DGT), ortofotos RGB 2025 · CC BY 4.0'}},
 layers:[{id:'exterior',type:'background',paint:{'background-color':'#273d47'}},{id:'orto-rgb',type:'raster',source:'dgt2025',paint:{'raster-fade-duration':0}},...layers]};
}
async function makeVectorMap(){
 const L=globalThis.maplibregl, el=document.getElementById('drive-map'), status=document.getElementById('map-status');
 if(!L){status.textContent='Mapa indisponível neste navegador; o planeador continua disponível.';return null;}
 L.setWorkerUrl(new URL('./vendor/maplibre-gl-csp-worker.js',import.meta.url).href);
 const reply=await fetch(BASE_PATH);if(!reply.ok)throw Error('Mapa base indisponível');
 const base=await reply.json(), hybrid=hybridStyle(base);
 const map=new L.Map({container:el,style:base,center:[-7.5,40.055],zoom:8.65,hash:false,renderWorldCopies:false,attributionControl:false});
 map.addControl(new L.AttributionControl({compact:true}),'bottom-right');
 map.addControl(new L.NavigationControl({showCompass:false}),'top-right');
 let pins=[],mode='streets',healthy=false;let failedImagery=false;
 const buttons=['streets','hybrid'].map(id=>document.getElementById(id));
 function styleState(){const c=document.getElementById('show-a23');if(map.getLayer(A23))map.setLayoutProperty(A23,'visibility',c.checked?'visible':'none');}
 function insert(){
  if(!map.getSource('ip23')){
   map.addSource('ip23',{type:'geojson',data:'./data/a23-ip.geojson',attribution:'Infraestruturas de Portugal, Rede Rodoviária Nacional · CC BY 4.0'});
   map.addLayer({id:A23,type:'line',source:'ip23',minzoom:7,paint:{'line-color':'#5ce9e7','line-width':3.5,'line-opacity':0.92}});
  }
  styleState();
 }
 map.on('style.load',insert);
 map.on('idle',()=>{if(!healthy){healthy=true;status.textContent='Seleciona os locais para os veres no mapa. A linha azul é a A23 de referência.'}});
 map.on('error',e=>{if(mode==='hybrid'&&(e.sourceId==='dgt2025'||String(e.error?.message).includes('cartografia.dgterritorio'))){failedImagery=true;status.textContent='Foto aérea indisponível nesta área. Podes voltar ao mapa de ruas.'}});
 buttons.forEach(button=>button.addEventListener('click',()=>{if(mode===button.id)return;mode=button.id;failedImagery=false;for(const b of buttons)b.setAttribute('aria-pressed',String(b.id===mode));map.setStyle(mode==='hybrid'?hybrid:base,{diff:false});status.textContent=mode==='hybrid'?'Foto aérea DGT 2025 e estradas OSM · Portugal continental.':'Ruas e nomes OpenStreetMap.'}));
 document.getElementById('show-a23').addEventListener('change',styleState);
 function markers(origin,dest){
  for(const p of pins)p.remove();pins=[];
  const data=[[mapPoint(origin),'Partida','start'],[mapPoint(dest),'Destino','end']].filter(x=>x[0]);
  for(const [point,text,type] of data){const e=document.createElement('span');e.className='drive-pin '+type;e.title=text;const p=new L.Marker({element:e}).setLngLat(point).setPopup(new L.Popup().setText(text)).addTo(map);pins.push(p)}
  if(data.length===2){map.fitBounds(new L.LngLatBounds(data[0][0],data[1][0]),{padding:48,maxZoom:14,duration:0});}
  else if(data.length===1){map.easeTo({center:data[0][0],zoom:11,duration:0});}
  if(!failedImagery)status.textContent=data.length?'Locais marcados. O itinerário é calculado na app de navegação escolhida.':'Este destino ainda não tem uma posição no mapa. Experimenta coordenadas ou abre a app de navegação.';
 }
 return {markers};
}

export async function makeMap(){
 try {const v=await makeVectorMap();if(v)return v;}
 catch(e){console.warn('Mapa vetorial indisponível; a usar modo compatível.',String(e?.message||'erro gráfico'));}
 return makeFallback();
}
async function makeFallback(){
 const L=globalThis.L, el=document.getElementById('drive-map'), status=document.getElementById('map-status');
 if(!L)throw Error('Mapa compatível indisponível');
 el.replaceChildren();
 const map=L.map(el,{scrollWheelZoom:false}).setView([40.05,-7.5],9);
 const streets=L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{attribution:'© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',maxZoom:19,keepBuffer:1}).addTo(map);
 const orto=L.tileLayer.wms('https://cartografia.dgterritorio.gov.pt/wms/ortos2025',{layers:'Ortos2025-RGB',format:'image/jpeg',transparent:false,version:'1.1.1',attribution:'Fonte: DGT, ortofotos 2025 · CC BY 4.0',bounds:[[36.89,-9.60],[42.23,-6.14]],maxZoom:19,keepBuffer:1});
 const road=L.geoJSON(await fetch('./data/a23-ip.geojson').then(r=>r.json()),{style:{color:'#42d9d4',weight:4,opacity:.93}}).addTo(map);
 const labelIcons=L.layerGroup(Object.entries(towns).map(([name,[lon,lat]])=>{
  const label={'castelo branco, portugal':'Castelo Branco','fundao, portugal':'Fundão','covilha, portugal':'Covilhã'}[name];
  return L.marker([lat,lon],{icon:L.divIcon({className:'town-label',html:label,iconSize:[110,20],iconAnchor:[55,10]}),interactive:false});
 }));
 let mode='streets',pins=[],hasTiles=false;
 streets.on('tileload',()=>{if(mode==='streets'&&!hasTiles){hasTiles=true;status.textContent='Mapa de ruas ligado. A linha azul é a A23 de referência.'}});
 orto.on('tileload',()=>{if(mode==='hybrid'&&!hasTiles){hasTiles=true;status.textContent='Híbrido compatível: foto DGT, A23 de referência e nomes das localidades-piloto.'}});
 function syncRoad(){const on=document.getElementById('show-a23').checked;if(on&&!map.hasLayer(road))road.addTo(map);if(!on&&map.hasLayer(road))map.removeLayer(road);}
 document.getElementById('show-a23').addEventListener('change',syncRoad);
 for(const id of ['streets','hybrid'])document.getElementById(id).addEventListener('click',()=>{
  if(mode===id)return;mode=id;hasTiles=false;
  for(const key of ['streets','hybrid'])document.getElementById(key).setAttribute('aria-pressed',String(key===mode));
  if(mode==='hybrid'){map.removeLayer(streets);orto.addTo(map);labelIcons.addTo(map);status.textContent='A carregar fotografia aérea da DGT…';}else{map.removeLayer(orto);map.removeLayer(labelIcons);streets.addTo(map);status.textContent='A carregar mapa de ruas…';}
  orto.setZIndex(1);syncRoad();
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
 return {markers};
}
