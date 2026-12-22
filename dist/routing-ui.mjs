import {fetchRoute,navigationFix,formattedDistance,formattedDuration} from './routing.mjs';
export function createRoutingUI({getMap,mapPoint,origin,destination,getCurrentPosition,onChange=()=>{},dom=document}){
 const container=dom.getElementById('in-app-nav');
 const status=dom.getElementById('route-status');
 const list=dom.getElementById('route-instructions');
 const start=dom.getElementById('start-navigation'),stop=dom.getElementById('stop-navigation');
 if(!container||!status||!list||!start||!stop)throw Error('Controlos de navegação ausentes.');
 const clear=dom.getElementById("clear-route");
 let route=null, pending=null, watch=null, lastIndex=null,lastDistance=0,bad=0,nextText='';
 const nav=globalThis.navigator?.geolocation;
 const getPosition = getCurrentPosition || (()=>new Promise((resolve,reject)=>{
  if(!nav){reject(Error('GPS indisponível. Escreve a partida ou indica coordenadas.'));return;}
  nav.getCurrentPosition(p=>resolve([p.coords.longitude,p.coords.latitude]),()=>reject(Error('Não foi possível obter a partida. Escreve uma localidade ou coordenadas.')),{enableHighAccuracy:false,maximumAge:20000,timeout:9000});
 }));
 function setStatus(s){if(s!==nextText){nextText=s;status.textContent=s;}}
 function stopWatch() {
  if(watch!==null&&nav)nav.clearWatch(watch);
  watch=null;lastIndex=null;lastDistance=0;bad=0;stop.hidden=true;start.hidden=!route||!nav;
  getMap()?.setNavPosition?.(null);
 }
 function busy(){return Boolean(route||pending||watch!==null);}
 function reset() {
  const x=pending;pending=null;x?.abort();
  route=null;stopWatch();list.replaceChildren();container.hidden=true;
  getMap()?.setRoute?.(null);
  if(clear)clear.hidden=true;onChange();
 }
 async function calculate(){
  reset();container.hidden=false;
  const controller=new AbortController();pending=controller;onChange();
  try {
   const b=mapPoint(destination.value), raw=origin.value.trim();
   if(!b)throw Error('Seleciona uma localidade da lista ou escreve coordenadas no destino.');
   let a=mapPoint(raw);
   if(!a&&raw)throw Error('Seleciona uma localidade da lista ou escreve coordenadas na partida.');
   if(!a){setStatus('A obter o GPS para a partida…');a=await getPosition();}
   if(pending!==controller)return;
   setStatus('A calcular o itinerário…');
   let timeout=setTimeout(()=>controller.abort(),12500);
   try { const x=await fetchRoute(a,b,{signal:controller.signal});if(pending!==controller)return;route=x; }
   finally { clearTimeout(timeout); }
   const items=route.steps.map(step=>{
    const li=dom.createElement('li');li.textContent=step.text+(step.distance>=30?' · '+formattedDistance(step.distance):'');return li;
   });
   list.replaceChildren(...items);
   refreshMap();
   start.hidden=!nav;if(clear)clear.hidden=false;
   setStatus(formattedDistance(route.distance)+' · cerca de '+formattedDuration(route.duration)+(route.liveTraffic?' · estimativa com trânsito TomTom':' · estimativa sem trânsito'));
  }catch(e){
   if(pending!==controller)return;
   setStatus(e?.name==='AbortError'?'O pedido demorou demasiado tempo. Tenta novamente.':e?.message||'Cálculo indisponível.');
  }finally{if(pending===controller)pending=null;onChange();}
 }
 function refreshMap(){if(route)getMap()?.setRoute?.(route.coordinates);}
 function displayFix(p){
  if(watch===null||!route)return;
  const pos=[p.coords.longitude,p.coords.latitude];
  const fix=navigationFix(route,pos,p.coords.accuracy,lastIndex,lastDistance);
  if(fix.state==='weak'){setStatus('Sinal GPS fraco. Indicações suspensas.');return;}
  getMap()?.setNavPosition?.(pos);
  if(fix.state==='not-start'){setStatus('Ainda estás longe da partida. Recalcula com a localização atual quando estiveres parado.');return;}
  if(fix.state==='off'){
   bad++;if(bad>=3)setStatus('Fora do itinerário. Para em segurança antes de recalcular.');return;
  }
  bad=0;lastIndex=fix.index;lastDistance=fix.along;
  if(fix.state==='arrived'){stopWatch();setStatus('Chegaste ao destino.');return;}
  setStatus('Em '+formattedDistance(Math.max(0,fix.next.routeAt-fix.along))+': '+fix.next.text);
 }
 start.addEventListener('click',()=>{
  if(!route||!nav||watch!==null)return;
  start.hidden=true;stop.hidden=false;setStatus('A localizar-te. Mantém a app aberta em primeiro plano.');
  watch=nav.watchPosition(displayFix,()=>{
    stopWatch();setStatus('GPS indisponível. A lista de indicações continua disponível.');
  },{enableHighAccuracy:true,maximumAge:5000,timeout:12000});
 });
 stop.addEventListener('click',()=>{stopWatch();setStatus('Acompanhamento GPS parado.');});
 globalThis.addEventListener?.('pagehide',stopWatch);
 clear?.addEventListener('click',reset);
 return {reset,calculate,refreshMap,busy};
}
