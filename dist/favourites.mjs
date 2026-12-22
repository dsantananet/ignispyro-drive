export const favouriteKey='ignis-drive-favourites-v1';
export const slots=Object.freeze({home:'Casa',work:'Trabalho',place1:'Local 1',place2:'Local 2',place3:'Local 3'});
const glyph={home:'M3 11l9-7 9 7M6 10v10h12V10m-8 10v-6h4v6',work:'M4 8h16v11H4zM9 8V5h6v3m-11 5h16m-10 0v2h4v-2',star:'M12 3l2.7 5.5 6 .9-4.4 4.3 1 5.9-5.3-2.8-5.3 2.8 1-5.9L3.3 9.4l6-.9z'};
const isPoint=p=>Array.isArray(p)&&p.length===2&&p.every(Number.isFinite)&&Math.abs(p[0])<=180&&Math.abs(p[1])<=85;
const compact=v=>typeof v==='string'?v.replace(/[\x00-\x1f\x7f]/g,' ').replace(/\s+/gu,' ').trim().slice(0,40):'';
export function sanitiseFavourites(value){
 const result={};
 if(!value||typeof value!=='object'||Array.isArray(value))return result;
 for(const id of Object.keys(slots)){
  const item=value[id];
  if(item&&isPoint(item.point))result[id]={name:compact(item.name)||slots[id],point:item.point.map(x=>Number(x.toFixed(5)))};
 }
 return result;
}
const coords=p=>p[1].toFixed(5)+','+p[0].toFixed(5);
export function createFavouriteMarker(item,useDestination){
 const slug=item.id==='home'?'home':item.id==='work'?'work':'star';
 const marker=document.createElement('button');marker.type='button';marker.className='favourite-marker';
 marker.setAttribute('aria-label',(item.cloud?'Favorito da conta: ':'Favorito: ')+item.name);
 if(item.cloud)marker.classList.add('favourite-cloud-marker');
 const ns='http://www.w3.org/2000/svg',icon=document.createElementNS(ns,'svg'),path=document.createElementNS(ns,'path');
 icon.setAttribute('viewBox','0 0 24 24');icon.setAttribute('aria-hidden','true');
 path.setAttribute('d',glyph[slug]);path.setAttribute('fill','none');path.setAttribute('stroke','currentColor');
 path.setAttribute('stroke-width','2');path.setAttribute('stroke-linecap','round');path.setAttribute('stroke-linejoin','round');icon.append(path);marker.append(icon);
 const popup=document.createElement('div'),title=document.createElement('strong'),source=document.createElement('p'),navigate=document.createElement('button');
 title.textContent=item.name;source.textContent=item.cloud?'Favorito da conta · não guardado neste navegador':'Favorito local neste navegador';
 navigate.type='button';navigate.className='secondary';navigate.textContent='Usar como destino';
 navigate.addEventListener('click',()=>useDestination(item.point));
 popup.append(title,source,navigate);
 return {marker,popup};
}
export function createFavouritesUI({getMap,useDestination,dom=document}){
 const at=id=>dom.getElementById(id);
 const form=at('favourites-form'),slot=at('favourite-slot'),name=at('favourite-name'),point=at('favourite-point');
 const center=at('favourite-center'),remove=at('favourite-remove'),status=at('favourite-status'),list=at('favourite-list');
 let data={},incomingPoint=null,accountMarkers=[];
 function read(){
  try{return sanitiseFavourites(JSON.parse(globalThis.localStorage.getItem(favouriteKey)||'{}'));}
  catch{return {};}
 }
 function store(next){
  try{globalThis.localStorage.setItem(favouriteKey,JSON.stringify(next));data=next;render();return true;}
  catch{status.textContent='Não foi possível guardar favoritos neste navegador.';return false;}
 }
 function editor(){
  const item=data[slot.value];name.value=item?.name??'';point.value=item?coords(item.point):'';
  remove.disabled=!item;center.disabled=!getMap();
 }
 function render(){
  const saved=Object.entries(data).map(([id,item])=>({id,...item}));
  list.replaceChildren(...saved.map(item=>{
   const li=dom.createElement('li'),button=dom.createElement('button');button.type='button';button.className='secondary';
   button.textContent=item.name+' · Usar como destino';button.addEventListener('click',()=>useDestination(item.point));
   li.append(button);return li;
  }));
  renderMarkers(saved);editor();
 }
 function renderMarkers(saved=Object.entries(data).map(([id,item])=>({id,...item}))){
  const independent=accountMarkers.filter(c=>!saved.some(l=>l.id===c.id&&l.name===c.name&&l.point[0]===c.point[0]&&l.point[1]===c.point[1]));
  getMap()?.setFavourites?.([...saved,...independent],useDestination);
 }
 slot.addEventListener('change',()=>{editor();if(incomingPoint)point.value=coords(incomingPoint);});
 point.addEventListener('input',()=>{incomingPoint=null;});
 center.addEventListener('click',()=>{
  const p=getMap()?.community?.view()?.center;
  if(isPoint(p)){incomingPoint=p;point.value=coords(p);status.textContent='Centro escolhido. Confirma o local e carrega em Guardar.';}
 });
 form.addEventListener('submit',e=>{
  e.preventDefault();
  const id=slot.value, raw=point.value.trim();
  const match=raw.match(/^([+-]?\d+(?:\.\d+)?)\s*,\s*([+-]?\d+(?:\.\d+)?)$/);
  const p=match?[Number(match[2]),Number(match[1])]:null;
  if(!Object.hasOwn(slots,id)||!isPoint(p)){status.textContent='Indica coordenadas válidas (latitude, longitude) ou usa o centro do mapa.';return;}
  incomingPoint=null;
  if(store(sanitiseFavourites({...data,[id]:{name:name.value,point:p}})))status.textContent='Favorito guardado só neste navegador.';
 });
 remove.addEventListener('click',()=>{
  incomingPoint=null;const next={...data};delete next[slot.value];if(store(next))status.textContent='Favorito removido deste navegador.';
 });
 globalThis.addEventListener?.('storage',e=>{if(e.key===favouriteKey){data=read();render();}});
 data=read();render();
 return {attachMap:render,setAccountMarkers(values){
   const keys=Object.keys(slots),unique=new Set();
   accountMarkers=Array.isArray(values)?values.slice(0,5).flatMap(v=>{
    if(!v||!Number.isInteger(v.slot)||!keys[v.slot]||unique.has(v.slot)||!isPoint([v.lon,v.lat])||!compact(v.name))return [];
    unique.add(v.slot);return [{id:keys[v.slot],name:compact(v.name),point:[v.lon,v.lat],cloud:true}];
   }):[];renderMarkers();
  },atSlot:id=>Object.hasOwn(slots,id)?data[id]:null,
  saveAt(id,custom,p){return Object.hasOwn(slots,id)&&isPoint(p)&&store(sanitiseFavourites({...data,[id]:{name:custom,point:p}}));},
  exportSync(){const fresh=read();return Object.keys(slots).flatMap((key,slot)=>fresh[key]?[{slot,name:fresh[key].name,lon:fresh[key].point[0],lat:fresh[key].point[1]}]:[]);},
  replaceSync(values){
   if(!Array.isArray(values)||values.length>5)return false;
   const next={},names=Object.keys(slots);
   for(const v of values){
    if(!v||!Number.isInteger(v.slot)||!names[v.slot]||Object.hasOwn(next,names[v.slot])||!isPoint([v.lon,v.lat])||!compact(v.name))return false;
    next[names[v.slot]]={name:v.name,point:[v.lon,v.lat]};
   }
   return store(sanitiseFavourites(next));
  },
  blocked(){status.textContent='Termina a orientação em segurança antes de escolher um novo destino.';}};
}
