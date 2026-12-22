const officialPath='/api/fires/official';
const interval=180_000;
const titles={activeIncidents:'Incêndios rurais ativos',confirmedIgnitions:'Pontos de início confirmados',
 activeBurnedAreas:'Áreas ardidas associadas',associatedConfirmedRoadClosures:'Cortes de estrada associados'};
const stateLabel={available:'Disponível',partial:'Parcial',stale:'Desatualizada',unavailable:'Indisponível'};
const statuses={dispatched:'Despacho de 1.º alerta',on_scene:'Chegada ao TO',in_progress:'Em curso',resolving:'Em resolução',
 concluding:'Em conclusão',surveillance:'Vigilância',unclassified:'Estado por confirmar'};
const dateText=v=>{
 const t=Date.parse(v);return Number.isFinite(t)?new Date(t).toISOString().slice(0,16).replace('T',' ')+' UTC':'Hora não disponível';
};
export function normalizeOfficial(payload,now=Date.now()){
 if(payload?.type!=='FeatureCollection'||!Array.isArray(payload.features))throw Error('Formato inválido');
 const check=Date.parse(payload.checkedAt);
 const raw=payload.sources?.activeIncidents?.status;
 const state=!Object.hasOwn(stateLabel,raw)?'unavailable':
  raw==='stale'?'stale':!Number.isFinite(check)||check>now+5*60_000?'unavailable':
  now-check>2*interval?'stale':raw;
 const validState=state==='available'||state==='partial';
 const list=[];
 if(validState)for(const f of payload.features.slice(0,180)){
  const p=f?.properties, c=f?.geometry?.coordinates, t=Date.parse(p?.updatedAt);
  if(f?.type!=='Feature'||f.geometry?.type!=='Point'||!Array.isArray(c)||c.length!==2||!c.every(Number.isFinite)||
    Math.abs(c[0])>180||Math.abs(c[1])>90||p?.kind!=='reported_rural_fire'||p.locationType!=='reported_incident_location'||
    !Number.isFinite(t)||t<now-6*3600_000||t>now+5*60_000)continue;
  list.push({point:c,label:statuses[p.status]??statuses.unclassified,updated:dateText(p.updatedAt)});
 }
 return {state,checked:dateText(payload.checkedAt),list};
}
export function officialMarker(fire){
 const title='Ocorrência rural · '+fire.label;
 const marker=document.createElement('button');marker.type='button';marker.className='official-fire-marker';
 marker.setAttribute('aria-label',title);marker.textContent='△';
 const popup=document.createElement('div'), label=document.createElement('strong');label.textContent=title;popup.append(label);
 for(const text of ['Localização publicada aproximada da ocorrência, não é uma ignição confirmada.','Atualização: '+fire.updated]){
  const line=document.createElement('div');line.textContent=text;popup.append(line);
 }
 const link=document.createElement('a');link.href='https://fogos.pt/';link.textContent='Fonte: Fogos.pt';link.target='_blank';link.rel='noopener noreferrer';popup.append(link);
 return {marker,popup};
}
export function createOfficialFireUI({getMap,dom=document,fetcher=globalThis.fetch}){
 const toggle=dom.getElementById('show-official-fires'),status=dom.getElementById('official-fire-feed');
 const credit=dom.getElementById('visible-fogos-credit'),list=dom.getElementById('operational-fire-status');
 let current=null,timer=null,nextCheck=0;
 function renderState(state,checked){
  list.replaceChildren(...Object.entries(titles).map(([k,title])=>{
   const li=dom.createElement('li');
   li.textContent=k==='activeIncidents'?title+' (Fogos.pt): '+stateLabel[state]+(checked&&checked!=='Hora não disponível'?' · Verificação '+checked:'')+'.':
    title+': fonte confirmada indisponível.';
   return li;
  }));
 }
 function schedule(){
  clearTimeout(timer);timer=null;
  if(toggle.checked)timer=setTimeout(()=>{timer=null;void load();},Math.max(interval,nextCheck-Date.now()));
 }
 async function load(){
  if(!toggle.checked||!getMap()||current)return;
  if(dom.visibilityState==='hidden'||Date.now()<nextCheck){schedule();return;}
  const ac=new AbortController();current=ac;
  const timeout=setTimeout(()=>ac.abort(),11000);
  try{
   status.textContent='A consultar ocorrências rurais…';
   const r=await fetcher(officialPath,{method:'GET',cache:'no-store',signal:ac.signal,credentials:'same-origin',redirect:'error'});
   if(r.status===429)nextCheck=Date.now()+interval;
   if(!r.ok&&r.status!==503)throw Error('Fonte indisponível');
   const p=await r.json();if(current!==ac||!toggle.checked||ac.signal.aborted)return;
   const o=normalizeOfficial(p);
   getMap()?.setOfficialFire?.(o.list);renderState(o.state,o.checked);
   if(o.state==='stale')status.textContent='Fonte Fogos.pt desatualizada. Não há dados válidos para mostrar.';
   else if(o.state==='unavailable')status.textContent='Ocorrências Fogos.pt indisponíveis.';
   else if(o.list.length)status.textContent=o.list.length+' '+(o.list.length===1?'ocorrência rural publicada':'ocorrências rurais publicadas')+(o.state==='partial'?' · fonte parcial.':'.');
   else status.textContent=o.state==='partial'?'Dados parciais. Sem ocorrências rurais elegíveis na resposta.':'Sem ocorrências rurais elegíveis na resposta. Isto não garante ausência de incêndio.';
  }catch{
   if(current===ac&&toggle.checked){getMap()?.setOfficialFire?.([]);renderState('unavailable');
    status.textContent=Date.now()<nextCheck?'Limite temporário Fogos.pt.':'Ocorrências Fogos.pt indisponíveis.';}
  }finally{clearTimeout(timeout);if(current===ac)current=null;schedule();}
 }
 toggle.addEventListener('change',()=>{
  credit.hidden=!toggle.checked;
  if(toggle.checked){void load();return;}
  current?.abort();current=null;clearTimeout(timer);timer=null;
  getMap()?.setOfficialFire?.([]);status.textContent='Camada desligada.';renderState('unavailable');
 });
 dom.addEventListener('visibilitychange',()=>{
  if(dom.visibilityState!=='hidden'&&toggle.checked)void load();
  else if(dom.visibilityState==='hidden')getMap()?.setOfficialFire?.([]);
 });
 return {attachMap(){toggle.disabled=!getMap();if(toggle.checked)void load();}};
}
