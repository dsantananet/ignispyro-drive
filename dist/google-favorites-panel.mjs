import {createGoogleFavoritesWeb} from './google-favorites-web.mjs';
const slots=['Casa','Trabalho','Local 1','Local 2','Local 3'];
export function mountGoogleFavoritesPanel(root,{readLocal,replaceLocal,doc=document,fetcher=fetch,canUse=()=>true,shortcut,appearancePanel,appearanceConnect,onAuth=()=>{},onCloud=()=>{},showOnMap=()=>{}}){
 const ui=createGoogleFavoritesWeb({readLocal,replaceLocal,doc,fetcher});
 appearanceConnect?.((method,value)=>ui.avatarPreference(method,value),()=>{
  state(false);status.textContent='A sessão mudou. Entra novamente para escolher o avatar da conta.';
 });
 function el(tag,text){const item=doc.createElement(tag);if(text)item.textContent=text;return item;}
 let accountSignal=null;
 try{if(doc.defaultView?.BroadcastChannel)accountSignal=new doc.defaultView.BroadcastChannel('ignis-drive-account-state-v1');}catch{}
 const title=el('h2','Favoritos por conta');title.tabIndex=-1;
 const intro=el('p','Opcional. Ao confirmares a sincronização, os nomes e coordenadas escolhidos passam para a conta Drive na nuvem. Sem confirmação, ficam só neste dispositivo. Não damos acesso ao Gmail nem aos ficheiros Google.');
 const loginBox=el('div'),status=el('p'),controls=el('div'),comparison=el('div');status.setAttribute('role','status');
 const button=(label,fn)=>{const b=el('button',label);b.type='button';b.addEventListener('click',()=>{if(canUse())void fn();});return b;};
 const login=button('Preparar início de sessão Google',async()=>{
  try{
   const r=await ui.beginLogin(loginBox,({authenticated})=>{state(authenticated);if(authenticated)accountSignal?.postMessage('changed');status.textContent=authenticated?'Sessão Google ativa. Nenhum favorito foi transferido.':'Não foi possível iniciar sessão.';});
   status.textContent=r.status===200?'Usa o botão Google para escolher a conta.':'O início de sessão não está disponível. Os favoritos locais mantêm-se.';
  }catch{status.textContent='O início de sessão não está disponível. Os favoritos locais mantêm-se.';}
 });
 const compare=button('Comparar favoritos locais e na nuvem',async()=>{
  try{const r=await ui.preview();if(r.status===200){markerFlight++;onCloud(r.cloud);showReview(r);status.textContent='Revê as mudanças antes de guardar ou copiar.';}
  else if(r.status===401){state(false);status.textContent='Sessão terminada; nenhuma alteração feita.';}
  else status.textContent='Não consegui carregar os favoritos da conta.';}
  catch{status.textContent='Sem ligação. Os favoritos locais mantêm-se.';}
 });
 const logout=button('Terminar sessão',async()=>{
  const r=await ui.logout();if(r.status===200||r.status===401){state(false);accountSignal?.postMessage('changed');status.textContent='Sessão terminada. Favoritos locais preservados.';}
  else status.textContent='Não consegui confirmar o fim da sessão. Tenta novamente.';
 });
 controls.append(compare,logout);if(appearancePanel)controls.append(appearancePanel);
 let active=false,markerFlight=0,markerTime=0;
 async function refreshMarkers(){
  if(!active)return;
  const serial=++markerFlight;markerTime=Date.now();
  try{
   const r=await ui.cloudMarkers();
   if(serial!==markerFlight||!active)return;
   if(r.status===401){state(false);status.textContent='A sessão mudou. Os favoritos da conta foram retirados do mapa.';}
   else if(r.status===200)onCloud(r.slots);
  }catch{}
 }
 doc.addEventListener?.('visibilitychange',()=>{
  if(doc.visibilityState==='visible'&&active&&Date.now()-markerTime>10000){
   onCloud([]);void refreshMarkers();
  }
 });
 function state(auth){active=auth;markerFlight++;onCloud([]);onAuth(auth);if(auth)void refreshMarkers();login.hidden=auth;controls.hidden=!auth;comparison.replaceChildren();if(auth)loginBox.replaceChildren();}
 if(accountSignal)accountSignal.onmessage=async e=>{
  if(e.data!=='changed')return;
  state(false);status.textContent='A sessão foi alterada noutro separador.';
  try{const signedIn=await ui.restore();state(signedIn);}catch{}
 };
 function describe(v){return v?v.name+' ('+v.lat.toFixed(5)+', '+v.lon.toFixed(5)+')':'Sem favorito';}
 function check(text){
  const label=el('label'),input=el('input');input.type='checkbox';label.append(input,doc.createTextNode(text));return {label,input};
 }
 function showReview(view){
  const choices={};
  const items=el('ul'),local=new Map(view.local.map(x=>[x.slot,x])),cloud=new Map(view.cloud.map(x=>[x.slot,x]));
  for(let n=0;n<5;n++){
   const row=el('li'),diff=view.plan.conflicts.find(x=>x.slot===n);
   row.append(el('strong',slots[n]),el('p','Neste dispositivo: '+describe(local.get(n))),el('p','Na nuvem: '+describe(cloud.get(n))));
   if(cloud.has(n)){
    const preference=local.get(n),cloudFavorite=cloud.get(n);
    const conflict=Boolean(preference&&(preference.name!==cloudFavorite.name||preference.lat!==cloudFavorite.lat||preference.lon!==cloudFavorite.lon));
    const localCopy=el('details'),caption=el('summary','Guardar neste dispositivo');
    caption.setAttribute('aria-label','Guardar neste dispositivo: '+slots[n]);localCopy.append(caption);
    localCopy.append(el('p','A cópia fica neste navegador, mesmo offline e depois de terminares sessão. Quem usar este perfil poderá vê-la. A nuvem não muda.'));
    const allow=check('Confirmo guardar a cópia neste navegador.');
    localCopy.append(allow.label);
    const replace=conflict?check('Confirmo substituir apenas o favorito local «'+preference.name+'».'):null;
    if(replace)localCopy.append(replace.label);
    const submit=button(conflict?'Substituir favorito neste dispositivo':'Guardar cópia neste dispositivo',async()=>{
     if(!allow.input.checked||replace&&!replace.input.checked){status.textContent='Confirma a cópia'+(replace?' e a substituição':'')+' antes de guardar.';return;}
     submit.disabled=true;
     try{
      const r=await ui.copyFavoriteToDevice(n,{confirmed:true,replaceConfirmed:replace?.input.checked===true});
      if(r.status===200){status.textContent='Favorito guardado neste dispositivo. A nuvem não foi alterada.';comparison.replaceChildren();compare.focus();}
      else if(r.status===401){state(false);status.textContent='A sessão mudou. Não foi guardada nenhuma cópia.';login.focus();}
      else if(r.requiresPreview){comparison.replaceChildren();status.textContent='Os favoritos mudaram. Compara novamente antes de guardar.';compare.focus();}
      else status.textContent='Não foi possível guardar a cópia neste dispositivo. Nenhum favorito foi substituído.';
     }catch{status.textContent='Sem ligação para confirmar a conta. Não foi guardada nenhuma cópia.';}
     finally{submit.disabled=false;}
    });
    localCopy.append(submit);
    row.append(button('Mostrar no mapa: '+slots[n],()=>showOnMap([cloudFavorite.lon,cloudFavorite.lat])),localCopy);
   }
   if(diff){
    const sel=el('select');sel.setAttribute('aria-label','Escolher versão de '+slots[n]);
    for(const [key,txt] of [['','Escolher…'],['local','Manter neste dispositivo'],['cloud','Manter na nuvem']]){
     const opt=el('option',txt);opt.value=key;sel.append(opt);
    }
    sel.addEventListener('change',()=>{choices[n]=sel.value;});row.append(sel);
   }items.append(row);
  }
  const allowSend=check('Autorizo guardar os favoritos escolhidos na nuvem.'),allowCopy=check('Confirmo as escolhas antes de alterar os favoritos deste dispositivo.'),allowDelete=check('Confirmo apagar todos os favoritos desta conta na nuvem. Os favoritos deste dispositivo não serão apagados.');
  const saved=button('Guardar combinação na nuvem',async()=>{
   try{const r=await ui.saveToCloud(choices,{consent:allowSend.input.checked});
    if(r.status===200){markerFlight++;onCloud(r.slots??[]);status.textContent='Favoritos guardados na nuvem. Neste dispositivo não foram alterados.';comparison.replaceChildren();}
    else if(r.requiresPreview){status.textContent='Os favoritos mudaram. Compara novamente antes de guardar.';comparison.replaceChildren();}
    else status.textContent='Escolhe a versão dos conflitos e confirma antes de enviar.';
   }catch{status.textContent='Não foi possível confirmar a gravação na nuvem.';}
  });
  const copied=button('Guardar combinação neste dispositivo',()=>{
   if(ui.copyMergedToDevice(choices,allowCopy.input.checked)){status.textContent='Favoritos guardados neste dispositivo. Nuvem inalterada.';comparison.replaceChildren();}
   else status.textContent='Confirma as escolhas após comparar novamente.';
  });
  const deleted=button('Apagar favoritos da nuvem',async()=>{
   try{const r=await ui.deleteCloud(allowDelete.input.checked);
    if(r.status===200){markerFlight++;onCloud([]);status.textContent='Favoritos apagados da nuvem. Neste dispositivo ficaram como estavam.';comparison.replaceChildren();}
    else if(r.requiresPreview){status.textContent='Os favoritos mudaram. Compara novamente antes de apagar.';comparison.replaceChildren();}
    else status.textContent='Confirma a eliminação da cópia na nuvem.';
   }catch{status.textContent='Não foi possível confirmar a eliminação da nuvem.';}
  });
  comparison.replaceChildren(items,allowSend.label,saved,allowCopy.label,copied,allowDelete.label,deleted);
 }
 root.replaceChildren(title,intro,login,loginBox,controls,status,comparison);state(false);
 return {restore:async()=>{try{state(await ui.restore());}catch{}},syncSafety(){const blocked=!canUse();root.inert=blocked;if(shortcut)shortcut.disabled=blocked;},controller:ui};
}
