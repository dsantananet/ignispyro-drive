import {categories,localPOIStore,makePrivatePOIPhoto,PHOTO_LIMIT,POI_LIMIT} from './local-poi-store.mjs';
const position=({lat,lon})=>lat.toFixed(5)+', '+lon.toFixed(5);
const coords=raw=>{
 const m=raw.trim().match(/^([+-]?\d+(?:\.\d+)?)\s*,\s*([+-]?\d+(?:\.\d+)?)$/);
 if(!m)return null;const lat=Number(m[1]),lon=Number(m[2]);
 return Math.abs(lat)<=85&&Math.abs(lon)<=180?{lat,lon}:null;
};
const create=(tag,text)=>{const n=document.createElement(tag);if(text)n.textContent=text;return n;};
export function createPOIMarker(item,onPick){
 const b=create('button',({restaurant:'R',hospital:'+',school:'E',pharmacy:'F',water:'Á',other:'P'})[item.category]);
 b.type='button';b.className='local-poi-marker';b.dataset.category=item.category;b.setAttribute('aria-label','Ponto de interesse: '+item.name);
 b.addEventListener('click',e=>{e.stopPropagation();onPick(item.id);});
 return b;
}
export function localPOIUI({getMap,canChoose,setDestination}){
 const at=id=>document.getElementById(id);
 const modal=at('poi-editor'),form=at('poi-form'),name=at('poi-name'),where=at('poi-coordinates'),kind=at('poi-category'),
   files=at('poi-files'),status=at('poi-status'),editStatus=at('poi-edit-status'),photoChoices=at('poi-retained'),
   list=at('poi-list'),gallery=at('poi-gallery'),photosArea=at('poi-gallery-photos'),summary=at('poi-gallery-description'),
   createButton=at('poi-add'),submit=at('poi-save'),close=at('poi-cancel');
 const store=localPOIStore();
 let entries=[],selected=null,opened=null,retained=[],urls=[],working=false,disabled=false,trigger=null;
 const button=(label,fn)=>{const b=create('button',label);b.type='button';b.className='secondary';b.addEventListener('click',()=>{if(canChoose())fn(b);});return b;};
 const refreshMarkers=()=>getMap()?.setLocalPOIs?.(entries,id=>select(id,false));
 function release(){for(const url of urls)URL.revokeObjectURL(url);urls=[];}
 function clear(){selected=null;release();photosArea.replaceChildren();gallery.hidden=true;}
 function select(id,focusMap){
  if(!canChoose())return;
  const item=entries.find(x=>x.id===id);if(!item)return;
  clear();selected=id;
  if(focusMap)getMap()?.community?.focus([item.lon,item.lat]);
  summary.textContent=categories[item.category]+' · '+position(item);
  at('poi-gallery-title').textContent=item.name;
  for(const [i,photo] of item.photos.entries()){
   const url=URL.createObjectURL(photo);urls.push(url);
   const detail=create('details'),caption=create('summary'),img=create('img'),large=create('img');
   img.alt='Miniatura da foto '+(i+1)+' de '+item.name;img.src=url;
   caption.setAttribute('aria-label','Ampliar foto '+(i+1)+' de '+item.name);caption.append(img);
   large.alt='Foto '+(i+1)+' de '+item.name;large.src=url;detail.append(caption,large);photosArea.append(detail);
  }
  if(!item.photos.length)photosArea.append(create('p','Sem fotos neste dispositivo.'));
  gallery.hidden=false;
 }
 function row(item){
  const li=create('li'),text=create('span',item.name+' · '+categories[item.category]),confirm=create('span');
  const remove=button('Apagar '+item.name,()=>{confirm.hidden=false;confirm.querySelector('button').focus();});
  confirm.hidden=true;
  const yes=button('Confirmar eliminação de '+item.name,async()=>{
   yes.disabled=true;
   try{await store.remove(item.id);if(selected===item.id)clear();await load();status.textContent='Ponto apagado deste navegador.';createButton.focus();}
   catch{status.textContent='Não consegui apagar o ponto.';yes.disabled=false;}
  });
  const no=button('Cancelar eliminação',()=>{confirm.hidden=true;remove.focus();});
  confirm.append(create('span','Apagar este ponto e as fotos locais? '),yes,no);
  li.append(text,button('Mostrar '+item.name+' no mapa',()=>select(item.id,true)),button('Editar '+item.name,b=>start(null,'',b,item)),remove,confirm);
  return li;
 }
 async function load(){
  try{
   entries=(await store.list()).sort((a,b)=>a.name.localeCompare(b.name,'pt'));
   list.replaceChildren(...entries.map(row));refreshMarkers();
   const id=selected;if(id&&entries.some(x=>x.id===id))select(id,false);else if(id)clear();
  }catch{disabled=true;createButton.disabled=true;at('place-poi').disabled=true;status.textContent='Pontos locais indisponíveis neste navegador.';}
 }
 function fileOptions(){
  photoChoices.replaceChildren(...retained.map((p,i)=>{
   const label=create('label','Manter foto '+(i+1)),checkbox=create('input');checkbox.type='checkbox';checkbox.checked=p.keep;
   checkbox.addEventListener('change',()=>{p.keep=checkbox.checked;});label.prepend(checkbox);return label;
  }));
 }
 function start(point,label,opener,item=null){
  if(!canChoose()||disabled||modal.open)return;
  opened=item;trigger=opener??createButton;form.reset();editStatus.textContent='';
  retained=(item?.photos??[]).map(photo=>({photo,keep:true}));fileOptions();
  name.value=item?.name??(label==='Centro do mapa'||label==='Ponto no mapa'||coords(label??'')?'':(label??'').slice(0,60));
  where.value=item?position(item):point?position({lat:point[1],lon:point[0]}):'';
  kind.value=item?.category??'other';at('poi-editor-title').textContent=item?'Editar ponto de interesse':'Adicionar ponto de interesse';
  modal.showModal();name.focus();
 }
 form.addEventListener('submit',async e=>{
  e.preventDefault();if(!canChoose()||working)return;
  const point=coords(where.value);if(!point){editStatus.textContent='Usa latitude, longitude válidas.';return;}
  const incoming=Array.from(files.files??[]),kept=retained.filter(x=>x.keep).map(x=>x.photo);
  if(incoming.length+kept.length>PHOTO_LIMIT){editStatus.textContent='Escolhe até três fotos no total.';return;}
  if(!opened&&entries.length>=POI_LIMIT){editStatus.textContent='Limite: 50 pontos neste navegador.';return;}
  working=true;submit.disabled=close.disabled=true;
  try{
   const converted=[];for(const f of incoming)converted.push(await makePrivatePOIPhoto(f));
   if(!canChoose())throw Error('Termina a navegação antes de guardar.');
   const item=await store.save({id:opened?.id??crypto.randomUUID(),name:name.value,category:kind.value,...point,photos:[...kept,...converted]},{editing:Boolean(opened)});
   // The map and gallery use only the saved copy, never the source file.
   await load();modal.close();select(item.id,false);status.textContent='Ponto guardado só neste navegador.';
  }catch(e){editStatus.textContent=e?.message||'Não foi possível guardar.';}
  finally{working=false;submit.disabled=close.disabled=false;}
 });
 createButton.addEventListener('click',()=>start(null,'',createButton));
 close.addEventListener('click',()=>{if(!working)modal.close();});
 modal.addEventListener('cancel',e=>{if(working)e.preventDefault();});
 modal.addEventListener('close',()=>{form.reset();retained=[];opened=null;if(trigger?.isConnected&&!trigger.closest('[hidden]'))trigger.focus();else createButton.focus();});
 at('poi-gallery-close').addEventListener('click',clear);
 at('poi-gallery-destination').addEventListener('click',()=>{const item=entries.find(x=>x.id===selected);if(item&&canChoose())setDestination([item.lon,item.lat]);});
 at('drive-map').addEventListener('pointerdown',e=>{if(!e.target.closest?.('.local-poi-marker'))clear();});
 globalThis.addEventListener('pagehide',release);
 void load();
 return {start,clear,attachMap:refreshMarkers,sync(){createButton.disabled=disabled||!canChoose();if(!canChoose()){clear();if(modal.open&&!working)modal.close();}}};
}
