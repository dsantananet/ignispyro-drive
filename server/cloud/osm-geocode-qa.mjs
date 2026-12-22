import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';
import {createWorker} from './worker.mjs';
import {publicStreetOrPlace} from './geocode.mjs';
import {makeSQLPublicGeocodeStore,createPublicGeocodeData} from './osm-geocode.mjs';
const hosted='https://drive.example.org';
const db=new DatabaseSync(':memory:'),storage={transactionSync(fn){db.exec('BEGIN');try{const r=fn();db.exec('COMMIT');return r;}catch(e){db.exec('ROLLBACK');throw e;}}};
const sql={exec(q,...args){const s=db.prepare(q);return /^(SELECT|.*RETURNING)/i.test(q)?s.all(...args):(s.run(...args),[]);}};
sql.exec('CREATE TABLE counter (month TEXT PRIMARY KEY, used INTEGER NOT NULL)');
const realStore=makeSQLPublicGeocodeStore(storage,sql);
let current=Date.UTC(2026,11,22),calls=0,mode='ok',settle;
const upstream=async (url,options)=>{
 calls++;const u=new URL(url);
 assert.equal(u.origin,'https://nominatim.openstreetmap.org');
 assert.equal(u.pathname,'/search');
 assert.deepEqual([...u.searchParams.keys()],['q','format','countrycodes','limit','addressdetails']);
 assert.equal(u.searchParams.get('countrycodes'),'pt,es');
 assert.equal(options.headers.Referer,'https://drive.ignispyro.pt/');
 assert.match(options.headers['User-Agent'],/IGNISPYRO Drive Beta/);
 assert.equal(options.redirect,'error');
 if(mode==='slow')await new Promise(r=>{settle=r;});
 if(mode==='limit')return new Response(null,{status:429});
 return Response.json([
  {lon:'-9.14',lat:'38.71',addresstype:'square',display_name:'Praça de teste, Lisboa'},
  {lon:'-9.15',lat:'38.72',addresstype:'house',display_name:'Ignorar porta'}
 ]);
};
let make=()=>createPublicGeocodeData({store:realStore,now:()=>current,fetcher:upstream});
let inner=make();
const env={PUBLIC_ORIGIN:hosted,GEOCODE_PROVIDER:'osm-public-beta',
 DRIVE_CLIENT_RATE:{limit:async()=>({success:true})},
 DRIVE_QUOTA:{idFromName(name){assert.equal(name,'geocode');return name;},get(){return {fetch(url,opts){assert.equal(new URL(url).pathname,'/internal/public-geocode');return inner(new Request(url,opts));}}}}
};
const browser=createWorker({fetcher:async()=>{throw Error('must never geocode at edge');}});
const q=(query,publicSearch=true,language='pt-PT')=>browser.fetch(new Request(hosted+'/api/geocode',{method:'POST',headers:{'Content-Type':'application/json','CF-Connecting-IP':'192.0.2.1'},body:JSON.stringify({query,language,publicSearch})}),env);
assert.equal(publicStreetOrPlace('Rua 25 de Abril, Lisboa'),true);
assert.equal(publicStreetOrPlace('N-260, Espanha'),true);
assert.equal(publicStreetOrPlace('Rua do Parque 13, Lisboa'),false);
for(const query of ['João Silva','Rua do Mercado, lote 3','Rua do Mercado @example.pt','Rua do Mercado, 1200-000'])assert.equal((await q(query)).status,400);
assert.equal((await q('Praça do Comércio, Lisboa',false)).status,400);assert.equal(calls,0);
let ok=await q('Praça do Comércio, Lisboa');assert.equal(ok.status,200);
assert.deepEqual(await ok.json(),{results:[{lon:-9.14,lat:38.71,label:'Praça de teste, Lisboa'}],provider:'osm',license:'ODbL',attribution:'© OpenStreetMap contributors'});
assert.equal((await q('Praça  do Comércio, Lisboa')).status,200);assert.equal(calls,1);
inner=make(); // re-instantiation: durable cache and gate still hold.
assert.equal((await q('Praça do Comércio, Lisboa')).status,200);assert.equal(calls,1);
current+=1999;assert.equal((await q('Museu do Prado')).status,429);assert.equal(calls,1);
current+=1;mode='slow';const first=q('Museu do Prado');while(!settle)await new Promise(r=>setImmediate(r));
current+=10000;assert.equal((await q('Museu Nacional')).status,429);assert.equal(calls,2);settle();assert.equal((await first).status,200);
mode='limit';assert.equal((await q('Praça Maior, Espanha')).status,429);
current+=299999;assert.equal((await q('Parque da Cidade')).status,429);assert.equal(calls,3);
current+=1;mode='ok';assert.equal((await q('Parque da Cidade')).status,200);
assert.equal(sql.exec('SELECT COUNT(*) AS n FROM geocode_cache')[0].n,3);
for(const x of sql.exec('SELECT * FROM geocode_cache')){assert.match(x.id,/^[a-f0-9]{64}$/);assert.doesNotMatch(x.data,/Praça do Comércio|Museu do Prado|Parque da Cidade/);}
db.exec('UPDATE counter SET used=1500');current+=10000;
assert.equal((await q('Praia de Carcavelos')).status,429);assert.equal(calls,4);
current+=13*60*60*1000;
assert.equal((await q('Praça do Comércio, Lisboa')).status,429);
assert.equal(sql.exec('SELECT COUNT(*) AS n FROM geocode_cache')[0].n,0);
current=Date.UTC(2027,0,1);assert.equal((await q('Praia de Carcavelos')).status,200);
assert.equal((await q('Praça do Comércio, Lisboa',true,'fr-FR')).status,400);
console.log('PASS OSM confirmation and validation, fixed origin, attribution, concurrent and persistent global rate, monthly cap/reset, query-hash/TTL cache and upstream backoff');
