import {createAccountAvatars} from './account-avatars.mjs';
import {localPOIUI} from './local-pois.mjs';
import {mountGoogleFavoritesPanel} from './google-favorites-panel.mjs';
import {createFeedbackUI} from './feedback.mjs';
import {createPlaceSearch} from './place-search.mjs';
import {createFavouritesUI} from './favourites.mjs';
import {suggestions} from './iberia.mjs';
import {makeMap,mapPoint} from './map.mjs';
import {createRoutingUI} from './routing-ui.mjs';
import {createCommunityUI} from './community.mjs';
import {createOfficialFireUI} from './fire-official.mjs';
import {createFireSatelliteUI} from './fire-satellite.mjs';
import {createFreeGPS,localGPS,gpsIssue} from './free-gps.mjs';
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
$('close-map-picker').addEventListener('click',()=>{$('map-picker').open=false;$('open-options').focus({preventScroll:true});});
const zoom={'map-zoom-in':1,'map-zoom-out':-1};
for(const [id,by] of Object.entries(zoom))$(id).addEventListener('click',()=>map?.zoomBy(by));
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
let free,placeSearch,feedback,googleFavorites,poi;
const community=createCommunityUI({getMap:()=>map,isNavigating:()=>!navigationButton.hidden||free?.active()});
free=createFreeGPS({
 getMap:()=>map,isRouting:()=>!navigationButton.hidden,
 onChange:()=>{
  routeStart.disabled=free.active();routeSubmit.disabled=free.active();$('loc').disabled=free.active();$('open-route').disabled=free.active();
  community.syncNavigation();placeSearch?.sync();feedback?.sync();poi?.sync();googleFavorites?.syncSafety();syncUpdate();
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
// Disabled on the server until both dedicated OAuth clients are verified. No GIS script is loaded here.
void fetch('/api/auth/google/config',{cache:'no-store',credentials:'same-origin'}).then(async r=>{
 if(!r.ok)return;
 const config=await r.json();if(!config.enabled)return;
 const panel=$('google-favorites-panel');
 const picker=$('map-picker'),account=$('open-account'),label=$('account-label');
 const canUse=()=>!free.active()&&navigationButton.hidden;
 const avatar=createAccountAvatars($('account-portrait'),{mayChange:canUse,syncEnabled:config.avatarSync===true});
 function expanded(){account.setAttribute('aria-expanded',String(picker.open));}
 picker.addEventListener('toggle',expanded);
 account.addEventListener('click',()=>{
  if(!canUse())return;
  picker.open=true;expanded();
  panel.scrollIntoView({block:'start'});
  panel.querySelector('h2')?.focus({preventScroll:true});
 });
 googleFavorites=mountGoogleFavoritesPanel(panel,{readLocal:()=>favourites.exportSync(),replaceLocal:v=>favourites.replaceSync(v),canUse,shortcut:account,appearancePanel:avatar.panel,appearanceConnect:avatar.connect,onCloud:list=>favourites.setAccountMarkers(list),showOnMap:point=>{
  picker.open=false;expanded();map?.community?.focus(point);
 },onAuth:auth=>{
  avatar.setActive(auth);
  label.textContent=auth?'Conta':'Entrar';
  account.setAttribute('aria-label',auth?'Conta (sessão iniciada)':'Entrar');
  account.dataset.authenticated=String(auth);
 }});
 panel.hidden=false;account.hidden=false;expanded();googleFavorites.syncSafety();await googleFavorites.restore();
}).catch(()=>{});

poi=localPOIUI({getMap:()=>map,canChoose:()=>!free.active()&&navigationButton.hidden,setDestination:setSelectedPoint});
placeSearch=createPlaceSearch({getMap:()=>map,canChoose:()=>!free.active()&&navigationButton.hidden,setRoutePoint:setSelectedPoint,saveFavourite:(id,name,p)=>favourites.saveAt(id,name,p),favouriteAt:id=>favourites.atSlot(id),newPOI:(p,label,target)=>poi.start(p,label,target),clearPOI:poi.clear});
feedback=createFeedbackUI({canOpen:()=>!free.active()&&navigationButton.hidden});
new MutationObserver(()=>{free.syncNavigation();community.syncNavigation();placeSearch.sync();feedback.sync();poi.sync();googleFavorites?.syncSafety();}).observe(navigationButton,{attributes:true,attributeFilter:['hidden']});
makeMap().then(value=>{map=value;for(const id of Object.keys(zoom))$(id).disabled=!map;guide.refreshMap();community.attachMap();free.attachMap();fireSatellite.attachMap();officialFire.attachMap();favourites.attachMap();poi.attachMap();syncMapState()}).catch(()=>{
 $('map-status').textContent='Mapa temporariamente indisponível.';$('map-status').classList.remove('sr-only');community.attachMap();free.attachMap();fireSatellite.attachMap();officialFire.attachMap();favourites.attachMap();poi.attachMap();syncMapState();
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
 navigator.geolocation.getCurrentPosition(p=>{
  const fix=localGPS(p);button.disabled=free.active();
  if(!fix){gps.textContent='A posição não tem precisão suficiente. Podes escrever a partida.';return;}
  clear();origin.value=fix.point[1].toFixed(5)+','+fix.point[0].toFixed(5);
  map?.centerOnGPS?.(fix.point,fix.accuracy);
  gps.textContent=fix.approximate?'Partida aproximada (± '+Math.ceil(fix.accuracy)+' m). Confirma antes de calcular.':'Localização disponível neste dispositivo.';
 },error=>{gps.textContent=gpsIssue(error)+' Podes escrever a partida.';button.disabled=free.active();},{timeout:12000,maximumAge:10000,enableHighAccuracy:false});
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

