const questions=[
 ['interface','Facilidade de utilização',false],
 ['gps','Localização e GPS',true],
 ['navigation','Navegação e rotas',true],
 ['alerts','Utilidade dos alertas e trânsito',true],
 ['overall','Avaliação global',false]
];
export function createFeedbackUI({canOpen,dom=document,fetcher=fetch}){
 const at=id=>dom.getElementById(id);
 const dialog=at('feedback-dialog'), form=at('feedback-form'), ratings=at('feedback-ratings');
 const open=at('open-feedback'),close=at('feedback-close'),status=at('feedback-status');
 const submit=form.querySelector('button[type=submit]');
 let pending=false,attempt=null,sendController=null;
 for(const [key,title,optional] of questions){
  const fieldset=dom.createElement('fieldset'),legend=dom.createElement('legend'), choices=dom.createElement('div');
  legend.textContent=title;choices.className='feedback-choices';fieldset.append(legend,choices);
  for(const n of optional?[1,2,3,4,5,null]:[1,2,3,4,5]){
   const lab=dom.createElement('label'),input=dom.createElement('input');
   input.type='radio';input.name=key;input.required=true;input.value=n===null?'skip':String(n);
   lab.append(input,dom.createTextNode(n===null?'Não utilizei':String(n)));choices.append(lab);
  }
  ratings.append(fieldset);
 }
 const note=text=>{status.textContent=text;};
 function sync(){
  open.disabled=!canOpen();
  if(open.disabled&&dialog.open){sendController?.abort();dialog.close();}
 }
 open.addEventListener('click',()=>{if(canOpen()&&!dialog.open)dialog.showModal();});
 close.addEventListener('click',()=>{sendController?.abort();dialog.close();});
 dialog.addEventListener('close',()=>{sendController?.abort();if(canOpen())open.focus({preventScroll:true});});
 form.addEventListener('submit',async e=>{
  e.preventDefault();if(!canOpen()||pending||!form.reportValidity())return;
  const data=new FormData(form),value={ratings:Object.fromEntries(questions.map(([key])=>[key,data.get(key)==='skip'?null:Number(data.get(key))])),
   suggestion:at('feedback-suggestion').value.trim(),client:'web',version:'0.3.17-beta.1'};
  const signature=JSON.stringify(value);
  if(!attempt||attempt.signature!==signature)attempt={signature,id:crypto.randomUUID()};
  const controller=new AbortController();sendController=controller;
  pending=true;submit.disabled=true;note('A enviar…');
  const timeout=setTimeout(()=>controller.abort(),9000);
  try{
   const r=await fetcher('/api/feedback',{method:'POST',headers:{'Content-Type':'application/json'},cache:'no-store',signal:controller.signal,body:JSON.stringify({...value,submissionId:attempt.id})});
   if(!dialog.open)return;
   if(r.status===201||r.status===200){note('Obrigado. A avaliação foi enviada.');form.reset();attempt=null;}
   else if(r.status===429)note('O limite de envios foi atingido. Tenta noutra altura.');
   else if(r.status===400)note('Revê as classificações e retira os dados pessoais da sugestão.');
   else note('Avaliação indisponível neste momento. Não foi possível confirmar o envio.');
  }catch{if(dialog.open)note('Não foi possível confirmar o envio. Podes tentar novamente.');}
  finally{clearTimeout(timeout);pending=false;submit.disabled=false;if(sendController===controller)sendController=null;}
 });
 sync();return {sync};
}
