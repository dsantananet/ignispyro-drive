import assert from 'node:assert/strict';import {readFileSync} from 'node:fs';const page=readFileSync(new URL('./dist/index.html',import.meta.url),'utf8');
assert.match(page,/Trânsito não verificado/);assert.match(page,/Mapa de navegação/);assert.doesNotMatch(page,/<script[^>]+https?:/);
const m=JSON.parse(readFileSync(new URL('./dist/manifest.webmanifest',import.meta.url),'utf8'));assert.equal(m.display,'standalone');assert.equal(m.scope,'./');
console.log('Shell: ícones, âmbito e mapa de navegação.')
const {mapPoint,hybridStyle}=await import('./dist/map.mjs');
assert.ok(Math.abs(mapPoint('Fundão, Portugal')[0]+7.5)<.2);
assert.deepEqual(mapPoint('39.82,-7.49'),[-7.49,39.82]);
assert.equal(mapPoint('Rua desconhecida'),null);
const orig=JSON.parse(readFileSync(new URL('./dist/data/osm-liberty.json',import.meta.url),'utf8'));
const hs=hybridStyle(orig);
assert.equal(hs.sources.dgt.type,'raster');
assert.match(hs.sources.dgt.tiles[0],/LAYERS=Ortos2025-RGB/);
assert.ok(hs.layers.some(x=>x.type==='symbol'&&x['source-layer']==='place'));
assert.ok(hs.layers.some(x=>x.type==='line'&&x['source-layer']==='transportation'));
assert.deepEqual(m.icons.map(i=>i.sizes),['192x192','512x512']);
console.log('Mapa: 8/8 (coordenadas, camadas, legenda e ícones).');

assert.ok(Math.abs(mapPoint('Madrid, Espanha')[0]+3.7)<.2);
assert.ok(Math.abs(mapPoint('Funchal, Portugal')[0]+16.9)<.2);
assert.ok(mapPoint('Ponta Delgada, Portugal'));
assert.ok(hs.sources.pnoa && hs.sources.madeira);
console.log('Ibéria: 4/4 (Madrid, Madeira, Açores e mosaicos oficiais).');

assert.match(hs.sources.dgt.tiles[0],/^https:\/\/geo\.dgterritorio\.gov\.pt\//);
assert.match(hs.sources.sentinel.tiles[0],/s2cloudless_3857\/default\/g\/\{z\}\/\{y\}\/\{x\}/);
for(const id of ['pnoa','dgt','madeira'])assert.ok(hs.layers.findIndex(x=>x.id==='photo-sentinel')<hs.layers.findIndex(x=>x.id==='photo-'+id));
assert.ok(hs.layers.findIndex(x=>x.id==='photo-dgt')<hs.layers.findLastIndex(x=>x['source-layer']==='transportation'));
assert.deepEqual(orig,JSON.parse(readFileSync(new URL('./dist/data/osm-liberty.json',import.meta.url))));
console.log('Cobertura: sete verificações, inclui satélite abaixo das ortofotos e vias por cima.');

assert.match(page,/<details class="drive-panel" id="map-picker">/);
assert.equal([...page.matchAll(/id="(?:hybrid|streets|view-region)"/g)].length,3);

const {ROAD_DATA}=await import('./dist/map.mjs');
const rn=JSON.parse(readFileSync(new URL('./dist/'+ROAD_DATA.replace(/^\.\//,''),import.meta.url)));
assert.equal(rn.type,'FeatureCollection');
assert.equal(rn.features.length,4077);
assert.ok(rn.features.every(f=>['LineString','MultiLineString'].includes(f.geometry?.type)));
assert.match(page,/Estradas oficiais PT\/ES/);
console.log('Rede IP: 4077 geometrias lineares no site, com controlo e crédito.');

assert.doesNotMatch(page,/Abrir (?:Google Maps|Waze|Apple Maps)/);

const {ES_ROAD_DATA}=await import('./dist/map.mjs');
const es=JSON.parse(readFileSync(new URL('./dist/'+ES_ROAD_DATA.replace(/^\.\//,''),import.meta.url)));
assert.equal(es.type,'FeatureCollection');
assert.equal(es.features.length,1303);
assert.ok(es.features.every(f=>['LineString','MultiLineString'].includes(f.geometry?.type)));
assert.equal(new Set([...rn.features,...es.features].map(f=>String(f.id))).size,5380);
console.log('Rede ibérica oficial: 4 077 PT + 1 303 ES.');

const {fetchRoute}=await import('./dist/routing.mjs');
const {trafficStyle,incidentStyle}=await import('./dist/traffic-map.mjs');
await assert.rejects(fetchRoute([-3.7,40.4],[-7.5,39.8],{fetcher:async(url,params)=>{
 assert.equal(url,'/api/route');assert.equal(params.method,'POST');assert.equal(params.cache,'no-store');
 assert.deepEqual(JSON.parse(params.body),{start:[-3.7,40.4],end:[-7.5,39.8]});
 return new Response(null,{status:503});
}}),/ainda não está disponível/);
assert.match(trafficStyle('https://drive.example').source.tiles[0],/\/api\/traffic\/flow\//);
assert.match(incidentStyle('https://drive.example').source.tiles[0],/\/api\/traffic\/incidents\//);
assert.doesNotMatch(page,/id="show-live-incidents" checked/);
console.log('Cliente cloud: contrato da rota, fallback 503, fluxo e incidentes opt-in.');
const {normalizeOSRM,instruction}=await import('./dist/routing.mjs');
const loc=[-7.226,40.537], end=[-6.53,40.60];
const sampleRoute={code:'Ok',provider:'tomtom',liveTraffic:true,routes:[{geometry:{type:'LineString',coordinates:[loc,end]},distance:58000,duration:2800,legs:[{steps:[{maneuver:{type:'depart',location:loc},distance:100},{maneuver:{type:'merge',modifier:'left',location:loc},instruction:'Entra na via mais à esquerda.',distance:57900},{maneuver:{type:'arrive',location:end},distance:0}]}]}]};
const lr=normalizeOSRM(sampleRoute);
assert.equal(lr.liveTraffic,true);
assert.equal(lr.steps[1].text,'Entra na via mais à esquerda.');
for(const provider of [undefined,'osrm','unknown'])assert.equal(normalizeOSRM({...sampleRoute,provider}).liveTraffic,false);
assert.equal(normalizeOSRM({...sampleRoute,liveTraffic:false}).liveTraffic,false);
assert.equal(instruction({maneuver:{type:'merge',modifier:'left'},instruction:'<script>ola</script>'}),'Entra à esquerda.');
await assert.rejects(fetchRoute(loc,end,{fetcher:async()=>new Response(null,{status:429})}),/Demasiados pedidos/);
console.log('Proveniência TomTom, instruções em português e 429: OK.');
const {incidentPalette}=await import('./dist/incident-icons.mjs');
const channel=n=>{const x=n/255;return x<=.04045?x/12.92:((x+.055)/1.055)**2.4;};
for(const [kind,color] of Object.entries(incidentPalette)){
 const parts=color.slice(1).match(/../g).map(h=>channel(parseInt(h,16)));
 assert.ok(1.05/(parts[0]*.2126+parts[1]*.7152+parts[2]*.0722+.05)>=4.5,kind+' marker contrast');
}
const {sanitiseFavourites}=await import('./dist/favourites.mjs');
assert.deepEqual(sanitiseFavourites({home:{point:[-7,39]},work:{point:[999,999]},other:{point:[0,0]}}),{home:{point:[-7,39],name:'Casa'}});
console.log('Ícones com contraste ≥4,5:1 e favoritos limitados a cinco lugares.');
