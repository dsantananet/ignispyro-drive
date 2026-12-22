const key='ignis-drive-account-avatar-v1';
const fallback='compass';
const designs=Object.freeze({
 compass:['Bússola','#0f6370','#07333f','<circle cx="24" cy="24" r="15" fill="#c2fbf0" stroke="#fff" stroke-width="2"/><circle cx="24" cy="24" r="11" fill="#117b80"/><path d="m31 15-3 13-11 5 4-12Z" fill="#f3ffff"/><path d="m31 15-3 13-7-7Z" fill="#e6513f"/><circle cx="24" cy="24" r="1.5" fill="#062c37"/><path d="M24 10v3m14 11h-3M24 38v-3m-14-11h3" stroke="#114550" stroke-width="1.5"/>'],
 flame:['Pinga-Lume','#98421d','#541b18','<path d="M24 7c3 7 11 10 13 19a13 13 0 1 1-25-3c1-3 3-6 6-8 0 4 1 5 3 6 3-5 3-9 3-14Z" fill="#fd9c42" stroke="#ffe0a2" stroke-width="2"/><path d="M24 20c1 5 7 8 7 13a7 7 0 1 1-14-1c1-3 3-4 4-5l1 4Z" fill="#fff19b"/><circle cx="21" cy="32" r="1" fill="#66262a"/><circle cx="27" cy="32" r="1" fill="#66262a"/><path d="M22 35q2 2 4 0" fill="none" stroke="#66262a" stroke-linecap="round"/>'],
 mountain:['Serra','#1f5988','#132e5a','<circle cx="33" cy="12" r="5" fill="#ffd879"/><path d="m4 34 14-21 7 8 5-6 14 19v4H4Z" fill="#7ed6d3"/><path d="m11 24 7-11 7 8 5-6 7 10-7-5-4 6-7-8Z" fill="#f3f8ff"/><path d="m6 37 10-8 8 5 8-7 11 10 2 6H5Z" fill="#18537c"/><path d="M8 41h32" stroke="#a8e8ef" stroke-linecap="round"/>'],
 driver:['Piloto','#347052','#124236','<path d="M8 34h32M15 37h18" stroke="#a5dac7" stroke-width="2" stroke-linecap="round"/><path d="m12 26 3-8c1-2 2-3 4-3h10c2 0 3 1 4 3l3 8 3 3v6H9v-6Z" fill="#ffd96b" stroke="#fff0b0" stroke-width="1.6"/><path d="m15 25 3-7h12l3 7Z" fill="#1d5e72"/><path d="M20 20h8" stroke="#c8fbfb" stroke-width="2" stroke-linecap="round"/><path d="M10 31h5m18 0h5" stroke="#fff" stroke-width="2" stroke-linecap="round"/><path d="M12 35v3m24-3v3" stroke="#101c29" stroke-width="4" stroke-linecap="round"/>'],
 fox:['Raposa','#9a4e21','#6f281a','<path d="m9 10 11 6q4-1 8 0l11-6-2 18q-3 7-13 12-10-5-13-12Z" fill="#ffb24c" stroke="#ffe0a8" stroke-width="1.5" stroke-linejoin="round"/><path d="m12 14 7 5-5 2m22-7-7 5 5 2" fill="#772b31"/><path d="M12 27q7 1 12 7 5-6 12-7-4 10-12 13-8-3-12-13Z" fill="#fff6df"/><path d="M17 25h2m10 0h2" stroke="#332331" stroke-width="2" stroke-linecap="round"/><path d="m22 34 2 3 2-3Z" fill="#332331"/>'],
 night:['Rota noturna','#4f4484','#221d52','<path d="M31 8a9 9 0 1 0 10 11 10 10 0 0 1-10-11Z" fill="#ffde92"/><path d="M12 12v4m-2-2h4m8-6v4m-2-2h4m14 14v4m-2-2h4" stroke="#f4eaff" stroke-width="1.5" stroke-linecap="round"/><path d="M8 36c9-2 7-8 15-8 7 0 7 9 17 10" fill="none" stroke="#bfaeff" stroke-width="7" stroke-linecap="round"/><path d="M8 36c9-2 7-8 15-8 7 0 7 9 17 10" fill="none" stroke="#49357e" stroke-width="1.5" stroke-dasharray="3 3" stroke-linecap="round"/><path d="m20 23 7 4-7 3 1-3Z" fill="#e7fff9"/>']
});
const neutral='<circle cx="24" cy="24" r="23" fill="#e5edf1"/><circle cx="24" cy="17" r="7" fill="none" stroke="#153941" stroke-width="3"/><path d="M12 38v-2a12 12 0 0 1 24 0v2" fill="none" stroke="#153941" stroke-width="3" stroke-linecap="round"/>';
const tick='<svg viewBox="0 0 18 18" aria-hidden="true" focusable="false"><circle cx="9" cy="9" r="8" fill="#156944" stroke="#fff" stroke-width="2"/><path d="m5 9 2.5 2.5 5-5" fill="none" stroke="#fff" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"/></svg>';
const picture=(id)=>{const a=designs[id];return '<svg viewBox="0 0 48 48" aria-hidden="true" focusable="false">'+(a?'<circle cx="24" cy="24" r="24" fill="'+a[2]+'"/><circle cx="24" cy="21" r="19" fill="'+a[1]+'"/><circle cx="24" cy="24" r="22.5" fill="none" stroke="#fff" stroke-opacity=".56"/>'+a[3]:neutral)+'</svg>';};
export function createAccountAvatars(portrait,{doc=document,mayChange=()=>true,syncEnabled=false}={}){
 function valid(v){return typeof v==='string'&&Object.hasOwn(designs,v);}
 let selected=fallback,cloud=null,enabled=false,epoch=0,work=false,request=null,expired=null;
 try{const id=doc.defaultView.localStorage.getItem(key);if(valid(id))selected=id;}catch{}
 const panel=doc.createElement('details'),head=doc.createElement('summary'),grid=doc.createElement('div'),privacy=doc.createElement('p'),note=doc.createElement('p');
 panel.id='account-avatar-picker';panel.hidden=true;head.textContent='Escolher avatar';grid.className='avatar-grid';
 grid.setAttribute('role','group');grid.setAttribute('aria-label','Avatares ilustrados');
 privacy.className='small';privacy.textContent=syncEnabled?'Ao escolher, o mesmo desenho fica na tua conta Drive e aparece noutros dispositivos. Não é a tua foto nem o teu perfil Google.':'Só muda o aspeto neste navegador. Não é a tua foto nem o teu perfil Google.';
 note.className='small';note.setAttribute('role','status');
 const buttons={};
 function render(){
  const visible=(syncEnabled?cloud:null)??selected;
  portrait.innerHTML=picture(enabled?visible:null)+(enabled?'<span class="avatar-session-check">'+tick+'</span>':'');
  if(enabled)portrait.dataset.avatar=visible;else delete portrait.dataset.avatar;
  for(const [id,b] of Object.entries(buttons)){b.setAttribute('aria-pressed',String(id===visible));b.disabled=work;}
  reset.hidden=!syncEnabled||cloud===null;reset.disabled=work;
 }
 const reset=doc.createElement('button');reset.type='button';reset.className='secondary';reset.textContent='Remover avatar da conta';
 function currentAvatar(a){return a===null||valid(a);}
 async function sync(method,id){
  if(!request||!enabled||work&&method!=='GET')return;
  const serial=++epoch;
  if(method!=='GET'){work=true;render();}
  try{
   const r=await request(method,id);
   if(serial!==epoch||!enabled)return;
   if(r.status===401){expired?.();return;}
   if(r.status!==200||!currentAvatar(r.avatar)){
    note.textContent=method==='GET'?'Avatar da conta indisponível. A pré-visualização é local.':'Não foi possível confirmar a alteração na conta.';return;
   }
   cloud=r.avatar;
   if(method==='PUT')note.textContent='Avatar atualizado na conta Drive.';
   else if(method==='DELETE')note.textContent='Avatar retirado da conta. O aspeto deste navegador não mudou.';
  }catch{if(serial===epoch&&enabled)note.textContent='Sem ligação à conta. Nenhum avatar foi alterado.';}
  finally{if(serial===epoch){work=false;render();}}
 }
 reset.addEventListener('click',()=>{if(enabled&&mayChange())void sync('DELETE');});
 for(const [id,[name]] of Object.entries(designs)){
  const b=doc.createElement('button'),legend=doc.createElement('span');
  b.type='button';b.className='secondary avatar-choice';b.dataset.avatar=id;b.innerHTML=picture(id);
  legend.textContent=name;b.append(legend);
  b.addEventListener('click',()=>{
   if(!enabled||!mayChange())return;
   if(syncEnabled){void sync('PUT',id);return;}
   selected=id;render();
   try{doc.defaultView.localStorage.setItem(key,id);note.textContent='Avatar escolhido só neste navegador.';}
   catch{note.textContent='Avatar escolhido só para esta sessão.';}
  });
  buttons[id]=b;grid.append(b);
 }
 panel.append(head,privacy,grid,reset,note);render();
 return {panel,connect(fn,onExpired){request=fn;expired=onExpired;},setActive(on){
  epoch++;cloud=null;work=false;enabled=Boolean(on);panel.hidden=!enabled;
  if(!enabled){panel.open=false;note.textContent='';}
  render();
  if(enabled&&syncEnabled)void sync('GET');
 }};
}
