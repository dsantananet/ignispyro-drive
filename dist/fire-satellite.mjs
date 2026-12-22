const day=24*3600000, interval=30*60000;
const names=['NOAA-20','NOAA-21'];
const sourceStates={available:'Disponível',stale:'Desatualizada',unavailable:'Indisponível'};
const utc=v=>{
 const t=Date.parse(v);
 return Number.isFinite(t)?new Date(t).toISOString().slice(0,16).replace('T',' ')+' UTC':'Sem hora disponível';
};
export function normalizeObservations(payload,now=Date.now()){
 if(payload?.type!=='FeatureCollection'||!Array.isArray(payload.sources)||!Array.isArray(payload.features))throw Error('Formato inválido');
 const src=names.map(s=>{
  const raw=payload.sources.find(x=>x?.satellite===s&&x.provider==='NASA FIRMS');
  const modified=Date.parse(raw?.fileModifiedAt);
  const state=raw?.status==='available'&&Number.isFinite(modified)?now-modified<=2*3600000&&modified<=now+300000?'available':'stale':raw?.status==='stale'?'stale':'unavailable';
  return {satellite:s,state,modified:utc(raw?.fileModifiedAt)};
 });
 const available=new Set(src.filter(s=>s.state==='available').map(s=>s.satellite));
 const detections=[];
 for(const raw of payload.features.slice(0,600)){
  const p=raw?.properties, c=raw?.geometry?.coordinates, t=Date.parse(p?.observedAt);
  if(raw?.type!=='Feature'||raw.geometry?.type!=='Point'||!Array.isArray(c)||c.length!==2||
    !c.every(Number.isFinite)||Math.abs(c[0])>180||Math.abs(c[1])>90||
    p?.kind!=='satellite_thermal_detection'||p.provider!=='NASA FIRMS'||p.confirmedIgnition!==false||
    !available.has(p.satellite)||!Number.isFinite(p.frpMW)||p.frpMW<0||
    !Number.isFinite(t)||t<now-day||t>now+5*60000)continue;
  const frp=new Intl.NumberFormat('pt-PT',{maximumFractionDigits:2}).format(p.frpMW)+' MW';
  detections.push({point:c,satellite:p.satellite,observed:utc(p.observedAt),observedMs:t,frp});
 }
 return {src,detections,truncated:payload.truncated===true,available:available.size};
}
export function thermalMarker(detection){
 const label='Deteção térmica · '+detection.frp;
 const marker=document.createElement('button');marker.type='button';marker.className='frp-marker';
 marker.setAttribute('aria-label',label+' · '+detection.observed);marker.textContent='◈';
 const popup=document.createElement('div'),title=document.createElement('strong');
 title.textContent=label;popup.append(title);
 for(const text of ['Observação: '+detection.observed,'NASA FIRMS · VIIRS '+detection.satellite,'Não é um ponto de ignição confirmado.']){
  const line=document.createElement('div');line.textContent=text;popup.append(line);
 }
 return {marker,popup};
}
export function createFireSatelliteUI({getMap,dom=document,fetcher=globalThis.fetch}){
 const credit=dom.getElementById('visible-frp-credit');
 const toggle=dom.getElementById('show-frp'),status=dom.getElementById('frp-status'),list=dom.getElementById('frp-source-status');
 let buffer=[],current=null,timer,expiry,retry=0;
 const draw=()=>{
  const now=Date.now();buffer=buffer.filter(d=>d.observedMs+day>now);
  getMap()?.setThermal?.(toggle.checked?buffer:[]);
  clearTimeout(expiry);
  if(toggle.checked&&buffer.length){
   const next=Math.min(...buffer.map(d=>d.observedMs+day));
   expiry=setTimeout(()=>{draw();if(!buffer.length)status.textContent='As deteções apresentadas expiraram. A aguardar dados recentes.';},Math.max(1,next-now));
  }
 };
 const showSources=rows=>{
  list.replaceChildren(...rows.map(s=>{
   const li=dom.createElement('li');
   li.textContent='NASA FIRMS · VIIRS '+s.satellite+': '+sourceStates[s.state]+(s.modified==='Sem hora disponível'?'':' · Ficheiro '+s.modified);
   return li;
  }));
 };
 function schedule(){
  clearTimeout(timer);timer=null;
  if(toggle.checked)timer=setTimeout(()=>{timer=null;void load();},Math.max(interval,retry-Date.now()));
 }
 async function load(){
  if(!toggle.checked||!getMap()||dom.visibilityState==='hidden'||current||Date.now()<retry){schedule();return;}
  const controller=new AbortController();current=controller;
  const timeout=setTimeout(()=>controller.abort(),11000);
  try{
   status.textContent='A consultar deteções térmicas…';
   const r=await fetcher('/api/fires/satellite',{method:'GET',cache:'no-store',signal:controller.signal,credentials:'same-origin',redirect:'error'});
   if(current!==controller||!toggle.checked)return;
   if(r.status===429)retry=Date.now()+interval;
   if(!r.ok&&r.status!==503)throw Error('Feed indisponível');
   const p=await r.json();
   if(current!==controller||!toggle.checked||controller.signal.aborted)return;
   const o=normalizeObservations(p);
   showSources(o.src);buffer=o.detections;draw();
   if(!o.available)status.textContent='Feed satélite indisponível ou desatualizado.';
   else if(!buffer.length)status.textContent=(o.available===1?'Cobertura parcial. ':'')+'Sem deteções no recorte recebido. Isto não prova ausência de incêndio.';
   else status.textContent=(o.available===1?'Dados parciais. ':'')+buffer.length+(buffer.length===1?' deteção térmica':' deteções térmicas')+(o.truncated?' (lista limitada)':'')+'.';
  }catch{
   if(current===controller&&toggle.checked){buffer=[];draw();showSources(names.map(satellite=>({satellite,state:'unavailable',modified:'Sem hora disponível'})));
    status.textContent=retry>Date.now()?'Limite temporário do feed satélite.':'Deteções satélite indisponíveis.';}
  }finally{clearTimeout(timeout);if(current===controller)current=null;schedule();}
 }
 function change(){
  credit.hidden=!toggle.checked;
  if(toggle.checked){void load();return;}
  current?.abort();current=null;buffer=[];draw();clearTimeout(timer);timer=null;showSources([]);
  status.textContent='Camada desligada.';
 }
 toggle.addEventListener('change',change);
 dom.addEventListener('visibilitychange',()=>{if(dom.visibilityState!=='hidden'&&toggle.checked&&!timer)void load();});
 return {attachMap(){toggle.disabled=!getMap();if(toggle.checked)void load();}};
}
