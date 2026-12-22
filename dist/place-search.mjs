import {localPoint} from './iberia.mjs';
const HOLD=3000;
const pointText=p=>p[1].toFixed(5)+','+p[0].toFixed(5);
export function createPlaceSearch({getMap,canChoose,setRoutePoint,saveFavourite,favouriteAt,newPOI=()=>{},clearPOI=()=>{}}){
 const at=id=>document.getElementById(id);
 const mapEl=at('drive-map'),trigger=at('open-place-search'),panel=at('place-search'),form=at('place-query'),field=at('place-text');
 const consent=at('place-public-consent');
 const popupClose=at('place-popover-close'),copyStatus=at('place-copy-status');
 const frame=mapEl.parentElement;
 const status=at('place-status'),results=at('place-results'),actions=at('place-actions'),name=at('place-name');
 const fav=at('place-favourite'),favName=at('place-favourite-name'),favSlot=at('place-favourite-slot'),favNote=at('place-favourite-note');
 let selected=null,marker=null,timer=null,gesture=null,controller=null,ignoreClickUntil=0,anchor=null;
 function open(focus){panel.hidden=false;trigger.setAttribute('aria-expanded','true');if(focus){panel.scrollIntoView({block:'nearest'});field.focus({preventScroll:true});}}
 function clearSelection(){selected=null;marker?.remove();marker=null;actions.hidden=true;}
 function close(){panel.hidden=true;trigger.setAttribute('aria-expanded','false');controller?.abort();clearSelection();}
 function placePopup(){
  if(!anchor||actions.hidden)return;
  const w=actions.offsetWidth,h=actions.offsetHeight;
  const x=Math.max(6,Math.min(frame.clientWidth-w-6,anchor.x+12));
  const y=Math.max(6,Math.min(frame.clientHeight-h-6,anchor.y+12));
  actions.style.left=x+'px';actions.style.top=y+'px';
 }
 function select(point,label,focus=false,atPoint=null){
  if(!canChoose()||!point||!point.every(Number.isFinite)||Math.abs(point[0])>180||Math.abs(point[1])>85)return;
  clearSelection();clearPOI();panel.hidden=true;trigger.setAttribute('aria-expanded','false');
  anchor=atPoint??{x:frame.clientWidth/2,y:frame.clientHeight/2};
  selected={point,label};name.textContent=label+' · '+pointText(point);actions.hidden=false;
  copyStatus.textContent='';actions.querySelector('.point-route').open=false;
  placePopup();
  fav.reset();favNote.textContent='Só neste navegador.';
  const span=document.createElement('span');span.className='place-pin';span.setAttribute('aria-hidden','true');
  marker=getMap()?.freeGPS?.position(point,span);
  if(focus)favName.focus({preventScroll:true});
 }
 trigger.addEventListener('click',()=>panel.hidden?open(true):close());
 at('place-close').addEventListener('click',()=>{close();trigger.focus();});
 popupClose.addEventListener('click',()=>{clearSelection();trigger.focus({preventScroll:true});});
 actions.addEventListener('keydown',e=>{if(e.key==='Escape'){e.stopPropagation();popupClose.click();}});
 actions.querySelector('.point-route').addEventListener('toggle',placePopup);
 if(typeof ResizeObserver==='function')new ResizeObserver(placePopup).observe(actions);
 frame.addEventListener('pointerdown',e=>{if(!actions.hidden&&!actions.contains(e.target)&&e.button===0)clearSelection();});

 at('place-poi').addEventListener('click',e=>{
  if(!selected||!canChoose())return;
  const {point,label}=selected;clearSelection();newPOI(point,label,e.currentTarget);
 });
 at('place-center').addEventListener('click',()=>select(getMap()?.community?.view()?.center,'Centro do mapa',true));
 for(const [id,mode] of [['place-start','start'],['place-end','end'],['place-gps','gps']]){
  at(id).addEventListener('click',()=>{if(selected&&canChoose())setRoutePoint(selected.point,mode);});
 }
 favSlot.addEventListener('change',()=>{
  const existing=favouriteAt(favSlot.value);
  favNote.textContent=existing?'Ao guardar, substituis o favorito «'+existing.name+'» neste navegador.':'Só neste navegador.';
 });
 fav.addEventListener('submit',e=>{
  e.preventDefault();if(!selected||!canChoose()||!favSlot.value)return;
  favNote.textContent=saveFavourite(favSlot.value,favName.value,selected.point)?'Favorito guardado só neste navegador.':'Não foi possível guardar neste navegador.';
 });
 at('place-copy').addEventListener('click',async()=>{
  if(!selected)return;
  try{await navigator.clipboard.writeText(pointText(selected.point));copyStatus.textContent='Coordenadas copiadas.';}
  catch{copyStatus.textContent='Coordenadas: '+pointText(selected.point);}
 });
 form.addEventListener('submit',async e=>{
  e.preventDefault();if(!canChoose())return;
  controller?.abort();clearSelection();results.replaceChildren();status.textContent='';
  const query=field.value.trim(),p=localPoint(query);
  if(p){getMap()?.freeGPS?.focus(p);select(p,query,true);return;}
  if(query.length<3){status.textContent='Escreve pelo menos três caracteres.';return;}
  if(!consent.checked){status.textContent='Confirma que a pesquisa é de uma rua ou de um local público.';consent.focus();return;}
  const ac=new AbortController();controller=ac;status.textContent='A pesquisar rua ou local público…';
  const timeout=setTimeout(()=>ac.abort('timeout'),11000);
  try{
   const r=await fetch('/api/geocode',{method:'POST',headers:{'Content-Type':'application/json'},cache:'no-store',signal:ac.signal,body:JSON.stringify({query,language:'pt-PT',publicSearch:true})});
   if(ac!==controller||ac.signal.aborted)return;
   if(r.status===429){status.textContent='Limite de pesquisas atingido. Usa coordenadas ou uma localidade.';return;}
   if(r.status===400){status.textContent='Só é possível pesquisar ruas e locais públicos neste beta. Não incluas números de porta, moradas pessoais ou dados confidenciais.';return;}
   if(!r.ok)throw Error('offline');
   const d=await r.json();if(ac!==controller||ac.signal.aborted)return;
   if(!Array.isArray(d?.results))throw Error('unknown');
   for(const v of d.results.slice(0,5)){
    if(typeof v.label!=='string'||!Number.isFinite(v.lon)||!Number.isFinite(v.lat)||Math.abs(v.lon)>180||Math.abs(v.lat)>85)continue;
    const li=document.createElement('li'),b=document.createElement('button');b.type='button';b.className='secondary';b.textContent=v.label;
    b.addEventListener('click',()=>{if(!canChoose())return;const p=[v.lon,v.lat];getMap()?.freeGPS?.focus(p);select(p,v.label,true);});li.append(b);results.append(li);
   }
   status.textContent=results.childElementCount?(d.provider==='osm'?'Resultados: © OpenStreetMap contributors · ODbL':d.provider==='tomtom'?'Resultados: © TomTom':'Resultados de locais públicos'):'Não foi encontrado nenhum local.';
  }catch{if(ac===controller&&(!ac.signal.aborted||ac.signal.reason==='timeout'))status.textContent='Pesquisa pública indisponível. Usa coordenadas ou uma localidade.';}
  finally{clearTimeout(timeout);}
 });
 function cancel(){clearTimeout(timer);gesture=null;}
 mapEl.addEventListener('pointerdown',e=>{
  if(gesture){cancel();return;}
  if(!e.isPrimary||e.button!==0||!canChoose()||!at('community-form').hidden||e.target.closest('button,a,input,[role=button]'))return;
  gesture={id:e.pointerId,x:e.clientX,y:e.clientY};
  timer=setTimeout(()=>{
   if(!gesture||!canChoose()||!at('community-form').hidden)return;
   const box=mapEl.getBoundingClientRect();
   const point=getMap()?.pointAt?.(gesture.x-box.left,gesture.y-box.top);
   if(point){ignoreClickUntil=performance.now()+800;select(point,'Ponto no mapa',false,{x:gesture.x-box.left,y:gesture.y-box.top});}
  },HOLD);
 },true);
 window.addEventListener('pointermove',e=>{if(gesture&&e.pointerId===gesture.id&&Math.hypot(e.clientX-gesture.x,e.clientY-gesture.y)>9)cancel();},true);
 for(const type of ['pointerup','pointercancel','scroll','blur','wheel'])window.addEventListener(type,cancel,true);
 mapEl.addEventListener('contextmenu',e=>{
  if(gesture){e.preventDefault();return;}
  if(e.button!==2||e.pointerType==='touch'||!canChoose()||!at('community-form').hidden||e.target.closest('button,a,input,[role=button]'))return;
  const box=mapEl.getBoundingClientRect();
  const point=getMap()?.pointAt?.(e.clientX-box.left,e.clientY-box.top);
  if(!point)return;
  e.preventDefault();e.stopImmediatePropagation();
  select(point,'Ponto no mapa',true,{x:e.clientX-box.left,y:e.clientY-box.top});
 },true);
 mapEl.addEventListener('click',e=>{if(performance.now()<ignoreClickUntil){e.preventDefault();e.stopImmediatePropagation();}},true);
 return {sync(){trigger.disabled=!canChoose();if(trigger.disabled){cancel();close();}}};
}
