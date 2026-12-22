import {suggestions} from './iberia.mjs';
import {makeMap,mapPoint} from './map.mjs';
import {createRoutingUI} from './routing-ui.mjs';
import {createCommunityUI} from './community.mjs';
import {createFreeGPS} from './free-gps.mjs';
let map = null;
const $=id=>document.getElementById(id);
const form=$('route'),origin=$('origin'),dest=$('destination'),gps=$('gps-status');
let syncUpdate=()=>{};
const guide=createRoutingUI({getMap:()=>map,mapPoint,origin,destination:dest,onChange:()=>syncUpdate()});
const navigationButton=$('stop-navigation');
const routeStart=$('start-navigation'),routeSubmit=form.querySelector('button[type="submit"]');
let free;
const community=createCommunityUI({getMap:()=>map,isNavigating:()=>!navigationButton.hidden||free?.active()});
free=createFreeGPS({
 getMap:()=>map,isRouting:()=>!navigationButton.hidden,
 onChange:()=>{
  routeStart.disabled=free.active();routeSubmit.disabled=free.active();$('loc').disabled=free.active();
  community.syncNavigation();syncUpdate();
 }
});
new MutationObserver(()=>{free.syncNavigation();community.syncNavigation();}).observe(navigationButton,{attributes:true,attributeFilter:['hidden']});
makeMap().then(value=>{map=value;guide.refreshMap();community.attachMap();free.attachMap()}).catch(()=>{
 $('map-status').textContent='Mapa temporariamente indisponível.';community.attachMap();free.attachMap();
});
const options=suggestions().map(value=>{const el=document.createElement('option');el.value=value;return el});$('iberia-places').replaceChildren(...options);
const clear=()=>{guide.reset();dest.setCustomValidity('');gps.textContent=''};
for(const el of [origin,dest])el.addEventListener('input',clear);
document.querySelectorAll('[data-place]').forEach(x=>x.addEventListener('click',()=>{dest.value=x.dataset.place;clear();dest.focus()}));
form.addEventListener('submit',e=>{e.preventDefault();if(free.active())return;map?.markers(origin.value,dest.value);void guide.calculate()});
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

