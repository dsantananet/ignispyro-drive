import assert from 'node:assert/strict';import {readFileSync} from 'node:fs';import {navLinks,coord} from './dist/routes.mjs';
const urls=navLinks('Castelo Branco, Portugal','Fundão, Portugal');
assert.equal(new URL(urls.google).searchParams.get('origin'),'Castelo Branco, Portugal');
assert.equal(new URL(urls.google).searchParams.get('destination'),'Fundão, Portugal');
assert.equal(new URL(urls.google).searchParams.get('travelmode'),'driving');
assert.equal(new URL(urls.apple).searchParams.get('saddr'),'Castelo Branco, Portugal');
assert.equal(new URL(urls.waze).searchParams.get('q'),'Fundão, Portugal');
assert.equal(new URL(urls.waze).searchParams.get('origin'),null);
assert.deepEqual(coord('39.82,-7.49'),[39.82,-7.49]);
assert.equal(new URL(navLinks('', '39.82,-7.49').waze).searchParams.get('ll'),'39.82,-7.49');
assert.equal(new URL(navLinks('', 'Fundão').google).searchParams.has('origin'),false);
assert.throws(()=>navLinks('', ' '),TypeError);assert.throws(()=>navLinks('', '91,-7'),RangeError);
assert.equal(new URL(navLinks('', 'x&key=a#<script>').google).origin,'https://www.google.com');
const page=readFileSync(new URL('./dist/index.html',import.meta.url),'utf8');
assert.match(page,/Sem feed em direto/);assert.match(page,/Mapa de navegação/);assert.doesNotMatch(page,/<script[^>]+https?:/);
const m=JSON.parse(readFileSync(new URL('./dist/manifest.webmanifest',import.meta.url),'utf8'));assert.equal(m.display,'standalone');assert.equal(m.scope,'./');
console.log('17/17: destinos, URLs, parâmetros, ficheiros e rótulos.')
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

assert.match(page,/<details class="map-picker" id="map-picker">/);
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
