const API='/api/community/reports';
const FILTER=[-32,27,5,45];
const TYPES={accident:['Acidente','!'],closure:['Estrada cortada','×'],hazard:['Perigo na via','▲'],jam:['Congestionamento','≋'],slow:['Abrandamento','≈'],shoulder_vehicle:['Veículo na berma','▣']};
const TTL=60*60*1000;
const clock=new Intl.DateTimeFormat('pt-PT',{hour:'2-digit',minute:'2-digit'});
const clamp=(x,min,max)=>Math.max(min,Math.min(x,max));

export function reportPoint(point){
 if(!Array.isArray(point)||point.length!==2||!point.every(Number.isFinite))return null;
 const [lon,lat]=point;
 if(lon<FILTER[0]||lon>FILTER[2]||lat<FILTER[1]||lat>FILTER[3])return null;
 return [Number(lon.toFixed(5)),Number(lat.toFixed(5))];
}

export function visibleBox(bbox){
 if(!Array.isArray(bbox)||bbox.length!==4||!bbox.every(Number.isFinite))return null;
 const [w,s,e,n]=bbox;
 const clip=[clamp(w,FILTER[0],FILTER[2]),clamp(s,FILTER[1],FILTER[3]),clamp(e,FILTER[0],FILTER[2]),clamp(n,FILTER[1],FILTER[3])].map((x,i)=>Number((i<2?Math.floor(x*1000)/1000:Math.ceil(x*1000)/1000).toFixed(3)));
 return clip[2]>clip[0]&&clip[3]>clip[1]?clip:null;
}

export function validReports(data,now=Date.now(),bbox=null){
 if(!Array.isArray(data))return [];
 const result=[];
 for(const raw of data.slice(0,200)){
  if(raw?.status!=='unconfirmed'||!Object.hasOwn(TYPES,raw.type)||typeof raw.id!=='string'||!raw.id.length||raw.id.length>80||
    typeof raw.createdAt!=='string'||typeof raw.expiresAt!=='string')continue;
  const point=reportPoint([raw.lon,raw.lat]), created=Date.parse(raw.createdAt), expires=Date.parse(raw.expiresAt);
  if(!point||!Number.isFinite(created)||created>now+5*60*1000||!Number.isFinite(expires)||expires<=now||expires<=created||expires-created>TTL+2000)continue;
  if(bbox&&(raw.lon<bbox[0]||raw.lon>bbox[2]||raw.lat<bbox[1]||raw.lat>bbox[3]))continue;
  result.push({id:raw.id,type:raw.type,lon:point[0],lat:point[1],expiresAt:expires,title:TYPES[raw.type][0],icon:TYPES[raw.type][1],created,validUntil:'Válido até '+clock.format(expires)});
 }
 return [...new Map(result.map(r=>[r.id,r])).values()];
}

class ServiceError extends Error{constructor(status){super('community-api');this.status=status;}}
async function jsonCall(method,{fetcher,signal,body,box}={}){
 const path=box?API+'?'+new URLSearchParams({bbox:box.join(',')}):API;
 const response=await fetcher(path,{method,signal,cache:'no-store',credentials:'same-origin',redirect:'error',
  headers:{Accept:'application/json',...(body?{'Content-Type':'application/json'}:{})},...(body?{body:JSON.stringify(body)}:{})});
 if(!response.ok)throw new ServiceError(response.status);
 if(method==='DELETE')return {};
 if(!response.headers.get('content-type')?.toLowerCase().includes('application/json'))throw new ServiceError(503);
 return response.json();
}

export function createCommunityUI({getMap,isNavigating,dom=document,fetcher=globalThis.fetch,geo=globalThis.navigator?.geolocation}){
 const at=id=>dom.getElementById(id);
 const open=at('community-open'),show=at('show-community'),form=at('community-form'),safe=at('community-stopped');
 const type=at('community-type'),consent=at('community-consent'),send=at('community-send'),cancel=at('community-cancel');
 const pick=at('community-pick'),center=at('community-center'),gps=at('community-gps'),pointInfo=at('community-point');
 const info=at('community-status'),feed=at('community-feed-status'),deleteButton=at('community-delete');
 let map=null,unsub=null,draft=null,picking=false,locating=false,saving=false,gpsTicket=0;
 let refresh=null,poll=null,expiry=null,reading=null,remembered=null,lastView='',current=[],lastSent=null,removing=false,retryUntil=0;
 const stop=()=>Boolean(isNavigating());
 function setUI(){
  open.disabled=!map||stop();show.disabled=!map;
  for(const button of [pick,center,gps])button.disabled=form.hidden||!safe.checked||!map||stop()||saving||locating;
  gps.disabled=gps.disabled||!geo;
  send.disabled=form.hidden||!safe.checked||!draft||!consent.checked||!map||stop()||saving||locating;
  cancel.disabled=saving;
  consent.disabled=!safe.checked||!draft||saving||stop();
  safe.disabled=saving||stop();type.disabled=saving||stop();
  const canWithdraw=Boolean(lastSent&&lastSent.expiresAt>Date.now());
  deleteButton.hidden=!canWithdraw;
  deleteButton.disabled=stop()||removing;
 }
 function forget(){
  gpsTicket++;locating=false;picking=false;map?.setPicking(false); draft=null;map?.setDraft(null);
  consent.checked=false;pointInfo.textContent='Ainda não foi escolhido um ponto.';setUI();
 }
 function close(){
  form.hidden=true;safe.checked=false;forget();
 }
 function syncNavigation(){
  if(stop()&&!form.hidden){
   close();
   if(!saving)info.textContent='Para a orientação e estaciona em segurança antes de reportar.';
  }
  setUI();
 }
 function selectPoint(p,from){
  if(form.hidden||!safe.checked||stop()||saving)return;
  const point=reportPoint(p);
  if(!point){pointInfo.textContent='Este ponto está fora da cobertura de Portugal e Espanha.';return;}
  draft=point;picking=false;map?.setPicking(false);map?.setDraft(point);
  if(from==='GPS pontual')map?.focus(point);
  consent.checked=false;
  pointInfo.textContent='Ponto no mapa ('+from+'): '+point[1].toFixed(5)+', '+point[0].toFixed(5)+'. Confirma que é o local da ocorrência.';
  setUI();
  consent.focus({preventScroll:true});
  if(from==='mapa')form.scrollIntoView({block:'nearest'});
 }
 function scheduleView(){
  clearTimeout(refresh);
  const view=map?.view(),box=view?.zoom>=8?visibleBox(view.bbox):null;
  const key=box?.join(',')||'';
  if(key!==lastView){lastView=key;remembered=null;current=[];clearTimeout(expiry);map?.setReports([]);const previous=reading;reading=null;previous?.abort();}
  if(show.checked){
   if(Date.now()>=retryUntil) refresh=setTimeout(()=>void load(),320);
   else feed.textContent='Limite temporário. Aguarda antes de atualizar os alertas.';
  }
 }
 function render(){
  current=current.filter(r=>r.expiresAt>Date.now());
  map?.setReports(show.checked?current:[]);
  clearTimeout(expiry);
  const deadlines=[...current.map(r=>r.expiresAt),...(lastSent?[lastSent.expiresAt]:[])];
  if(deadlines.length){
   const next=Math.min(...deadlines);
   expiry=setTimeout(()=>{
    if(lastSent?.expiresAt<=Date.now())lastSent=null;
    render();setUI();
   },Math.max(1,next-Date.now()+30));
  }
  if(show.checked&&remembered!==null)feed.textContent=current.length
    ? current.length+' '+(current.length===1?'alerta da comunidade':'alertas da comunidade')+' · Por confirmar'+(remembered?' · vista parcial':'')
    : 'Sem alertas da comunidade recentes nesta vista. Não significa que a via esteja livre.';
 }
 function attachMap(){
  unsub?.();map=getMap()?.community||null;
  if(!map){feed.textContent='Alertas da comunidade indisponíveis sem mapa.';setUI();return;}
  unsub=map.subscribe(scheduleView,p=>{if(picking && map.view().zoom>=10){selectPoint(p,'mapa');}});
  feed.textContent='Mostra esta camada para consultar os relatos na área visível.';
  setUI();scheduleView();
 }
 async function load(){
  if(!show.checked||!map||dom.visibilityState==='hidden')return;
  if(Date.now()<retryUntil){feed.textContent='Limite temporário. Aguarda antes de atualizar os alertas.';return;}
  const view=map.view(),box=view.zoom>=8?visibleBox(view.bbox):null;
  if(!box){feed.textContent='Aproxima o mapa em Portugal ou Espanha para ver relatos.';return;}
  reading?.abort();
  const controller=new AbortController();reading=controller;
  const timeout=setTimeout(()=>controller.abort(),9000);
  if(remembered===null)feed.textContent='A consultar alertas da comunidade…';
  try {
   const payload=await jsonCall('GET',{fetcher,signal:controller.signal,box});
   if(reading!==controller||!show.checked||controller.signal.aborted)return;
   if(!Array.isArray(payload?.reports))throw new ServiceError(503);
   current=validReports(payload.reports,Date.now(),box);
   remembered=payload.truncated===true;
   render();
  } catch(e) {
   if(reading!==controller||!show.checked)return;
   if(e?.status===429)retryUntil=Date.now()+60000;
   remembered=null;current=[];render();
   feed.textContent=e?.status===429?'Limite temporário. Aguarda antes de atualizar os alertas.':'Alertas da comunidade indisponíveis nesta vista.';
  } finally {clearTimeout(timeout);if(reading===controller)reading=null;}
 }
 show.addEventListener('change',()=>{
  clearInterval(poll);
  if(!show.checked){clearTimeout(refresh);const previous=reading;reading=null;previous?.abort();current=[];remembered=null;render();
   feed.textContent='Mostra esta camada para consultar os relatos na área visível.';return;
  }
  scheduleView();poll=setInterval(()=>void load(),45000);
 });
 dom.addEventListener('visibilitychange',()=>{
  if(dom.visibilityState==='hidden'){const previous=reading;reading=null;previous?.abort();return;}
  scheduleView();
 });
 open.addEventListener('click',()=>{
  if(stop()||!map||saving)return;
  if(!form.hidden)return safe.focus();
  form.hidden=false;safe.checked=false;forget();info.textContent='';safe.focus();
 });
 safe.addEventListener('change',()=>{if(!safe.checked)forget();setUI();});
 consent.addEventListener('change',setUI);
 type.addEventListener('change',()=>{consent.checked=false;setUI();});
 cancel.addEventListener('click',()=>{if(!saving){close();info.textContent='';open.focus();}});
 pick.addEventListener('click',()=>{
  if(pick.disabled)return;
  if(map.view().zoom<10){pointInfo.textContent='Aproxima o mapa antes de marcar o local.';return;}
  forget();picking=true;map.setPicking(true);
  pointInfo.textContent='Clica no mapa para marcar o local da ocorrência.';at('drive-map').scrollIntoView({block:'nearest'});
 });
 center.addEventListener('click',()=>{
  if(center.disabled)return;
  const view=map.view();
  if(view.zoom<10){pointInfo.textContent='Aproxima e centra o mapa no local, depois volta a este botão.';return;}
  selectPoint(view.center,'centro');
 });
 gps.addEventListener('click',()=>{
  if(gps.disabled)return;
  forget();const ticket=++gpsTicket;locating=true;setUI();
  pointInfo.textContent='A pedir uma leitura GPS, sem partilhar a localização…';
  const finish=text=>{if(ticket!==gpsTicket)return false;locating=false;setUI();if(text)pointInfo.textContent=text;return true;};
  try {geo.getCurrentPosition(data=>{
   if(!finish()||!safe.checked||form.hidden||stop())return;
   const c=data?.coords;
   if(Number.isFinite(c?.speed)&&c.speed>=1.5){pointInfo.textContent='Foi detetado movimento. Para em segurança antes de reportar.';return;}
   if(!Number.isFinite(c?.accuracy)||c.accuracy<0||c.accuracy>100){pointInfo.textContent='GPS pouco preciso. Marca o local manualmente no mapa.';return;}
   selectPoint([c.longitude,c.latitude],'GPS pontual');
  },()=>finish('GPS indisponível. Marca o local manualmente no mapa.'),{maximumAge:0,enableHighAccuracy:true,timeout:8500});}
  catch{finish('GPS indisponível. Marca o local manualmente no mapa.');}
 });
 form.addEventListener('submit',async e=>{
  e.preventDefault();
  if(send.disabled||!Object.hasOwn(TYPES,type.value)||!draft||!consent.checked||!safe.checked||stop()||saving)return;
  saving=true;setUI();info.textContent='A enviar o alerta…';
  const controller=new AbortController();const timeout=setTimeout(()=>controller.abort(),12000);
  try{
   const output=await jsonCall('POST',{fetcher,signal:controller.signal,body:{type:type.value,lon:draft[0],lat:draft[1],consent:true}});
   const report=validReports([output?.report])[0];
   if(!report)throw new ServiceError(503);
   if(typeof output.deleteToken==='string'&&output.deleteToken.length>0&&output.deleteToken.length<=200){
    lastSent={id:report.id,expiresAt:report.expiresAt,deleteToken:output.deleteToken};
   }
   close();
   info.textContent=output.duplicate===true?'Já existe um relato semelhante nesta zona, por confirmar.':'Alerta enviado · Por confirmar. '+report.validUntil+'.'+
    (lastSent?.id===report.id?' Podes retirar este alerta enquanto esta página estiver aberta.':'');
   if(show.checked)void load();else render();
  }catch(error){
   info.textContent=error?.status===429?'Limite temporário de envios. Tenta mais tarde.':error?.status===422?
    'Este ponto ou tipo não pôde ser aceite. Revê os dados.':'Não foi possível confirmar a receção do alerta. Tenta novamente mais tarde.';
  }finally{clearTimeout(timeout);saving=false;setUI();}
 });
 deleteButton.addEventListener('click',async()=>{
  if(!lastSent||stop()||removing||lastSent.expiresAt<=Date.now())return;
  const report=lastSent;removing=true;setUI();
  const controller=new AbortController();const timeout=setTimeout(()=>controller.abort(),9000);
  try{
   await jsonCall('DELETE',{fetcher,signal:controller.signal,body:{id:report.id,deleteToken:report.deleteToken}});
   if(lastSent===report)lastSent=null;
   current=current.filter(r=>r.id!==report.id);
   render();info.textContent='Alerta retirado.';
   if(show.checked)void load();
  }catch(error){
   if(error?.status===404){if(lastSent===report)lastSent=null;info.textContent='O alerta expirou ou já não está disponível.';}
   else info.textContent='Não consegui retirar o alerta agora. Podes tentar novamente.';
  } finally{clearTimeout(timeout);removing=false;setUI();}
 });
 setUI();
 return {attachMap,syncNavigation};
}
