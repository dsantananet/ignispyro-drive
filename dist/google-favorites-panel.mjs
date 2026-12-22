import {createGoogleFavoritesWeb} from './google-favorites-web.mjs';
const slots=['Casa','Trabalho','Local 1','Local 2','Local 3'];
export function mountGoogleFavoritesPanel(root,{readLocal,replaceLocal,doc=document,fetcher=fetch,canUse=()=>true,shortcut,onAuth=()=>{}}){
 const ui=createGoogleFavoritesWeb({readLocal,replaceLocal,doc,fetcher});
 function el(tag,text){const item=doc.createElement(tag);if(text)item.textContent=text;return item;}
 const title=el('h2','Favoritos por conta');title.tabIndex=-1;
 const intro=el('p','Opcional. Ao confirmares a sincronização, os nomes e coordenadas escolhidos passam para a conta Drive na nuvem. Sem confirmação, ficam só neste dispositivo. Não damos acesso ao Gmail nem aos ficheiros Google.');
 const loginBox=el('div'),status=el('p'),controls=el('div'),comparison=el('div');status.setAttribute('role','status');
 const button=(label,fn)=>{const b=el('button',label);b.type='button';b.addEventListener('click',()=>{if(canUse())void fn();});return b;};
 const login=button('Preparar início de sessão Google',async()=>{
  try{
   const r=await ui.beginLogin(loginBox,({authenticated})=>{state(authenticated);status.textContent=authenticated?'Sessão Google ativa. Nenhum favorito foi transferido.':'Não foi possível iniciar sessão.';});
   status.textContent=r.status===200?'Usa o botão Google para escolher a conta.':'O início de sessão não está disponível. Os favoritos locais mantêm-se.';
  }catch{status.textContent='O início de sessão não está disponível. Os favoritos locais mantêm-se.';}
 });
 const compare=button('Comparar favoritos locais e na nuvem',async()=>{
  try{const r=await ui.preview();if(r.status===200){showReview(r);status.textContent='Revê as mudanças antes de guardar ou copiar.';}
  else if(r.status===401){state(false);status.textContent='Sessão terminada; nenhuma alteração feita.';}
  else status.textContent='Não consegui carregar os favoritos da conta.';}
  catch{status.textContent='Sem ligação. Os favoritos locais mantêm-se.';}
 });
 const logout=button('Terminar sessão',async()=>{
  const r=await ui.logout();if(r.status===200||r.status===401){state(false);status.textContent='Sessão terminada. Favoritos locais preservados.';}
  else status.textContent='Não consegui confirmar o fim da sessão. Tenta novamente.';
 });
 controls.append(compare,logout);
 function state(auth){onAuth(auth);login.hidden=auth;controls.hidden=!auth;comparison.replaceChildren();if(auth)loginBox.replaceChildren();}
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
    if(r.status===200){status.textContent='Favoritos guardados na nuvem. Neste dispositivo não foram alterados.';comparison.replaceChildren();}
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
    if(r.status===200){status.textContent='Favoritos apagados da nuvem. Neste dispositivo ficaram como estavam.';comparison.replaceChildren();}
    else if(r.requiresPreview){status.textContent='Os favoritos mudaram. Compara novamente antes de apagar.';comparison.replaceChildren();}
    else status.textContent='Confirma a eliminação da cópia na nuvem.';
   }catch{status.textContent='Não foi possível confirmar a eliminação da nuvem.';}
  });
  comparison.replaceChildren(items,allowSend.label,saved,allowCopy.label,copied,allowDelete.label,deleted);
 }
 root.replaceChildren(title,intro,login,loginBox,controls,status,comparison);state(false);
 return {restore:async()=>{try{state(await ui.restore());}catch{}},syncSafety(){const blocked=!canUse();root.inert=blocked;if(shortcut)shortcut.disabled=blocked;},controller:ui};
}
