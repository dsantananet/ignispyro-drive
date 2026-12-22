import {createPlaceSearch} from './place-search.mjs';
import {createFavouritesUI} from './favourites.mjs';
import {suggestions} from './iberia.mjs';
import {makeMap,mapPoint} from './map.mjs';
import {createRoutingUI} from './routing-ui.mjs';
import {createCommunityUI} from './community.mjs';
import {createOfficialFireUI} from './fire-official.mjs';
import {createFireSatelliteUI} from './fire-satellite.mjs';
import {createFreeGPS} from './free-gps.mjs';
let map = null;
const $=id=>document.getElementById(id);
const form=$('route'),origin=$('origin'),dest=$('destination'),gps=$('gps-status');
const inMobile=()=>window.matchMedia('(max-width: 760px)').matches;
function connectPanel(triggerId,panelId,focus){
 const trigger=$(triggerId),panel=$(panelId);
 function update(){trigger.setAttribute('aria-expanded',String(panel.open));}
 panel.addEventListener('toggle',update);
 trigger.addEventListener('click',()=>{
  panel.open=!panel.open;update();
  if(panel.open){
   panel.scrollIntoView({block:'nearest'});
   focus?.focus({preventScroll:true});
  }
 });
}
connectPanel('open-route','route-options',dest);
connectPanel('open-options','map-picker');
connectPanel('open-sources','map-sources');
const liveTraffic=$('show-live-traffic'),liveIncidents=$('show-live-incidents'),communityCheckbox=$('show-community');
const communityStatus=$('community-feed-status'),communityMapStatus=$('community-map-status');
function syncMapState(){
 $('visible-tomtom-credit').hidden=!((liveTraffic.checked&&!liveTraffic.disabled)||(liveIncidents.checked&&!liveIncidents.disabled));
 $('visible-ortho-credit').hidden=$('hybrid').getAttribute('aria-pressed')!=='true';
 communityMapStatus.hidden=!communityCheckbox.checked;
 const text=communityStatus.textContent;
 if(communityMapStatus.textContent!==text)communityMapStatus.textContent=text;
}
for(const option of [liveTraffic,liveIncidents,communityCheckbox])option.addEventListener('change',syncMapState);
const stateChange=new MutationObserver(syncMapState);
stateChange.observe(communityStatus,{childList:true});
stateChange.observe($('hybrid'),{attributes:true,attributeFilter:['aria-pressed']});

const fireSatellite=createFireSatelliteUI({getMap:()=>map});
const officialFire=createOfficialFireUI({getMap:()=>map});
let syncUpdate=()=>{};
const guide=createRoutingUI({getMap:()=>map,mapPoint,origin,destination:dest,onChange:()=>syncUpdate()});
const navigationButton=$('stop-navigation');
const routeStart=$('start-navigation'),routeSubmit=form.querySelector('button[type="submit"]');
let free,placeSearch;
const community=createCommunityUI({getMap:()=>map,isNavigating:()=>!navigationButton.hidden||free?.active()});
free=createFreeGPS({
 getMap:()=>map,isRouting:()=>!navigationButton.hidden,
 onChange:()=>{
  routeStart.disabled=free.active();routeSubmit.disabled=free.active();$('loc').disabled=free.active();$('open-route').disabled=free.active();
  community.syncNavigation();placeSearch?.sync();syncUpdate();
 }
});
function setSelectedPoint(point,mode='end'){
 if(free.active()||!navigationButton.hidden){favourites.blocked();return;}
 clear();
 const panel=$('route-options');panel.open=true;
 $('open-route').setAttribute('aria-expanded','true');
 const input=mode==='start'?origin:dest;
 input.value=point[1].toFixed(5)+','+point[0].toFixed(5);
 if(mode==='gps')$('loc').click();
 panel.scrollIntoView({block:'nearest'});input.focus({preventScroll:true});
}
const favourites=createFavouritesUI({getMap:()=>map,useDestination:setSelectedPoint});
placeSearch=createPlaceSearch({getMap:()=>map,canChoose:()=>!free.active()&&navigationButton.hidden,setRoutePoint:setSelectedPoint,editFavourite:p=>favourites.editFromPoint(p)});
new MutationObserver(()=>{free.syncNavigation();community.syncNavigation();placeSearch.sync();}).observe(navigationButton,{attributes:true,attributeFilter:['hidden']});
makeMap().then(value=>{map=value;guide.refreshMap();community.attachMap();free.attachMap();fireSatellite.attachMap();officialFire.attachMap();favourites.attachMap();syncMapState()}).catch(()=>{
 $('map-status').textContent='Mapa temporariamente indisponível.';$('map-status').classList.remove('sr-only');community.attachMap();free.attachMap();fireSatellite.attachMap();officialFire.attachMap();favourites.attachMap();syncMapState();
});
const options=suggestions().map(value=>{const el=document.createElement('option');el.value=value;return el});$('iberia-places').replaceChildren(...options);
const clear=()=>{guide.reset();dest.setCustomValidity('');gps.textContent=''};
for(const el of [origin,dest])el.addEventListener('input',clear);
document.querySelectorAll('[data-place]').forEach(x=>x.addEventListener('click',()=>{dest.value=x.dataset.place;clear();dest.focus()}));
form.addEventListener('submit',e=>{e.preventDefault();if(free.active())return;map?.markers(origin.value,dest.value);void guide.calculate();if(inMobile())$('in-app-nav').scrollIntoView({block:'start'})});
$('loc').addEventListener('click',()=>{
 if(free.active())return;
 if(!navigator.geolocation){gps.textContent='GPS indisponível neste navegador. Podes escrever a partida.';return;}
 const button=$('loc');button.disabled=true;gps.textContent='A obter a localização…';
 navigator.geolocation.getCurrentPosition(p=>{clear();origin.value=p.coords.latitude.toFixed(5)+','+p.coords.longitude.toFixed(5);gps.textContent='Localização disponível neste dispositivo.';button.disabled=free.active()},
 ()=>{gps.textContent='Não consegui obter a localização. Podes escrever a partida.';button.disabled=free.active()},{timeout:8000,maximumAge:20000,enableHighAccuracy:false});
});
let prompt;
window.addEventListener('beforeinstallprompt',e=>{e.preventDefault();prompt=e;$('install').hidden=false});
$('install').addEventListener('click',async()=>{if(prompt){await prompt.prompt();prompt=null;$('install').hidden=true}});
if('serviceWorker' in navigator&&window.isSecureContext){
 const info=$('update-status'),button=$('update-drive');
 let registration,accepted=false,reloading=false;
 syncUpdate=()=>{
  const ready=Boolean(registration?.waiting && navigator.serviceWorker.controller);
  info.hidden=!ready;button.hidden=!ready;
  if(ready){button.disabled=guide.busy()||free.active();info.textContent=free.active()?'Atualização disponível. Para o GPS livre em segurança para a aplicar.':button.disabled?'Atualização disponível. Limpa o itinerário quando estiveres parado para a aplicar.':'Atualização disponível.';}
 };
 navigator.serviceWorker.addEventListener('controllerchange',()=>{
  if(accepted&&!reloading&&!guide.busy()&&!free.active()){reloading=true;location.reload();}
 });
 button.addEventListener('click',()=>{
  if(guide.busy()||free.active()||!registration?.waiting)return;
  accepted=true;registration.waiting.postMessage({type:'IGNIS_UPDATE'});
 });
 navigator.serviceWorker.register('./sw.js',{updateViaCache:'none'}).then(reg=>{
  registration=reg;syncUpdate();
  reg.addEventListener('updatefound',()=>reg.installing?.addEventListener('statechange',()=>syncUpdate()));
 }).catch(()=>{});
}

