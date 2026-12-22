const VEHICLES=new Set(['car','motorcycle','van','truck']);
const R=6371008.8;
const rad=x=>x*Math.PI/180;
function gap(a,b){
 const t=Math.sin(rad(b[1]-a[1])/2)**2+Math.cos(rad(a[1]))*Math.cos(rad(b[1]))*Math.sin(rad(b[0]-a[0])/2)**2;
 return 2*R*Math.asin(Math.sqrt(Math.min(1,t)));
}
export function localGPS(position,now=Date.now()){
 const c=position?.coords,t=position?.timestamp;
 if(!c||!Number.isFinite(t)||Math.abs(t-now)>12000||!Number.isFinite(c.longitude)||
    !Number.isFinite(c.latitude)||Math.abs(c.longitude)>180||Math.abs(c.latitude)>85||
    !Number.isFinite(c.accuracy)||c.accuracy<0||c.accuracy>5000)return null;
 // Web heading is unreliable when stopped, slow, or using an approximate location.
 const course=Number.isFinite(c.speed)&&c.speed>=2.5&&c.accuracy<=30&&Number.isFinite(c.heading)&&c.heading>=0&&c.heading<360
  ? c.heading:null;
 return {point:[c.longitude,c.latitude],course,accuracy:c.accuracy,approximate:c.accuracy>65,time:t};
}

export function gpsIssue(error){
 if(error?.code===1)return 'Localização não autorizada. Permite-a no navegador e nas definições do dispositivo.';
 if(error?.code===3)return 'O dispositivo não obteve uma posição a tempo.';
 return 'Localização indisponível neste dispositivo neste momento.';
}
export function createFreeGPS({getMap,isRouting,onChange=()=>{},dom=document,geo=globalThis.navigator?.geolocation,wake=globalThis.navigator?.wakeLock}){
 const at=id=>dom.getElementById(id);
 const start=at('free-start'),stopButton=at('free-stop'),followButton=at('free-follow'),recenter=at('free-recenter');
 const status=at('free-status'),select=at('free-vehicle');
 const tools=at('free-map-tools'),mapFollow=at('free-map-follow'),mapCenter=at('free-map-center'),mapStop=at('free-map-stop');
 let map=null,unsub=null,watch=null,running=false,following=false,fix=null,lastCenter=null,lastPrecision=null,stale=null,generation=0,lastText='',screenLock=null;
 const labels=()=>select.selectedOptions[0]?.textContent||'Carro';
 const chosen=()=>VEHICLES.has(select.value)?select.value:'car';
 function note(message){if(message!==lastText){lastText=message;status.textContent=message;}}
 function state(){
  start.hidden=running;
  start.disabled=!map||!geo||isRouting();
  stopButton.hidden=!running;
  followButton.hidden=!running;followButton.setAttribute('aria-pressed',String(following));
  followButton.textContent=following?'Pausar seguimento':'Seguir no mapa';
  recenter.hidden=!running;recenter.disabled=!fix;
  tools.hidden=!running;
  mapFollow.setAttribute('aria-pressed',String(following));mapFollow.textContent=following?'Pausar':'Seguir';
  mapCenter.disabled=!fix;
  onChange();
 }
 function draw(){
  map?.show(fix?{...fix,vehicle:chosen()}:null);
 }
 function center(force){
  if(!fix||!map)return;
  if(!force&&lastCenter&&lastPrecision===fix.approximate&&gap(lastCenter,fix.point)<14)return;
  map.focus(fix.point,fix.accuracy);
  lastCenter=fix.point;lastPrecision=fix.approximate;
 }
 function statusForFix(){
  if(!fix)return;
  if(fix.approximate){note('Localização aproximada (± '+Math.ceil(fix.accuracy)+' m), sem orientação de marcha.'+(following?' Centrada no mapa.':''));return;}
  const direction=fix.course!==null?'Sentido de marcha disponível.':'Sentido de marcha não disponível com fiabilidade.';
  note((following?'GPS livre a seguir no mapa. ':'GPS livre ativo sem mover o mapa. ')+labels()+'. '+direction);
 }
 function stop(message='Acompanhamento GPS livre parado.'){
  generation++;running=false;following=false;
  clearTimeout(stale);stale=null;
  if(watch!==null){geo?.clearWatch(watch);watch=null;}
  if(screenLock){void screenLock.release().catch(()=>{});screenLock=null;}
  fix=null;lastCenter=null;draw();note(message);state();
 }
 function loseFix(reason){
  fix=null;lastCenter=null;draw();note(reason);state();
 }
 function refresh(position,serial){
  if(!running||serial!==generation||dom.visibilityState==='hidden')return;
  const update=localGPS(position);
  if(!update){
   if(fix&&Number.isFinite(position?.timestamp)&&position.timestamp<=fix.time)return;
   loseFix('GPS pouco preciso ou desatualizado. A posição fica oculta.');return;
  }
  if(fix&&update.time<=fix.time)return;
  fix=update;draw();if(following)center(false);statusForFix();state();
  clearTimeout(stale);
  stale=setTimeout(()=>{if(running&&serial===generation)loseFix('Sem sinal GPS recente. A posição fica oculta.');},
    Math.max(50,12050-(Date.now()-update.time)));
 }
 function attachMap(){
  unsub?.();map=getMap()?.freeGPS||null;
  if(map)unsub=map.manual(()=>{
   if(running&&following){following=false;lastCenter=null;statusForFix();state();}
  });
  if(!map)note('O GPS livre precisa de um mapa disponível.');
  else if(!geo)note('GPS indisponível neste navegador.');
  else note('Modo desligado. Inicia quando estiveres parado.');
  state();
 }
 function syncNavigation(){
  if(isRouting()&&running)stop('GPS livre parado ao iniciar a orientação de um itinerário.');
  else state();
 }
 start.addEventListener('click',()=>{
  if(running||!map||!geo||isRouting()||dom.visibilityState==='hidden')return;
  const serial=++generation;running=true;following=true;
  note('A obter a posição, sem calcular uma rota…');state();
  try{
   geo.getCurrentPosition?.(p=>refresh(p,serial),()=>{},{enableHighAccuracy:false,maximumAge:10000,timeout:8500});
   const id=geo.watchPosition(p=>refresh(p,serial),error=>{
    if(serial!==generation||!running)return;
    if(error?.code===1)stop(gpsIssue(error));
    else if(!fix)loseFix(gpsIssue(error));
   },{enableHighAccuracy:true,maximumAge:0,timeout:15000});
   if(serial===generation&&running){
    watch=id;
    if(globalThis.matchMedia?.('(max-width:740px)').matches)at('drive-map').scrollIntoView({block:'start'});
    if(wake?.request){
     try {void wake.request('screen').then(lock=>{
      if(serial===generation&&running)screenLock=lock;
      else void lock.release().catch(()=>{});
     }).catch(()=>{});}catch{}
    }
   }else geo.clearWatch(id);
  }catch{stop('Não foi possível iniciar o GPS neste navegador.');}
 });
 const end=()=>{if(running){stop();start.focus({preventScroll:true});}};
 stopButton.addEventListener('click',end);mapStop.addEventListener('click',end);
 const toggle=()=>{
  if(!running)return;
  following=!following;lastCenter=null;state();
  if(following&&fix)center(true);
  if(fix)statusForFix();else note(following?'A aguardar GPS para centrar o mapa.':'A aguardar uma posição GPS.');
 };
 followButton.addEventListener('click',toggle);mapFollow.addEventListener('click',toggle);
 const refocus=()=>{if(running&&fix)center(true);};
 recenter.addEventListener('click',refocus);mapCenter.addEventListener('click',refocus);
 select.addEventListener('change',()=>{draw();if(fix)statusForFix();});
 dom.addEventListener('visibilitychange',()=>{
  if(dom.visibilityState==='hidden'&&running)stop('O GPS livre parou ao saíres da aplicação.');
 });
 globalThis.addEventListener?.('pagehide',()=>{
  if(running)stop('O GPS livre parou ao saíres da aplicação.');
 });
 return {active:()=>running,attachMap,syncNavigation};
}
