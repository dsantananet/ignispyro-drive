export const POI_LIMIT=50,PHOTO_LIMIT=3,PHOTO_BYTES=200*1024,SOURCE_BYTES=12*1024*1024;
export const categories=Object.freeze({restaurant:'Restaurante',hospital:'Hospital',school:'Escola',pharmacy:'Farmácia',water:'Ponto de água',other:'Outro local'});
const idPattern=/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;
export function normalizePOI(record){
 if(!record||typeof record!=='object')return null;
 const {id,name,category,lon,lat,photos}=record;
 if(typeof id!=='string'||!idPattern.test(id)||typeof name!=='string'||/[\p{Cc}\p{Cf}]/u.test(name)||!Object.hasOwn(categories,category)||
 !Number.isFinite(lon)||!Number.isFinite(lat)||Math.abs(lon)>180||Math.abs(lat)>85||!Array.isArray(photos)||photos.length>PHOTO_LIMIT||
 photos.some(p=>!(p instanceof Blob)||p.type!=='image/jpeg'||!p.size||p.size>PHOTO_BYTES))return null;
 const n=name.normalize('NFC').trim();if(!n||[...n].length>60)return null;
 return {id,name:n,category,lon:Number(lon.toFixed(5)),lat:Number(lat.toFixed(5)),photos};
}
export function localPOIStore(factory=indexedDB){
 let opening=null;
 function open(){
  if(!opening)opening=new Promise((resolve,reject)=>{
   const q=factory.open('ignis-drive-local-pois-v1',1);
   q.onupgradeneeded=()=>q.result.createObjectStore('pois',{keyPath:'id'});
   q.onsuccess=()=>{const db=q.result;db.onversionchange=()=>{db.close();opening=null;};resolve(db);};
   q.onerror=q.onblocked=()=>reject(Error('Os pontos locais não estão disponíveis.'));
  }).catch(e=>{opening=null;throw e;});
  return opening;
 }
 async function transaction(mode,fn){
  const db=await open();
  return new Promise((resolve,reject)=>{
   const tx=db.transaction('pois',mode),store=tx.objectStore('pois');
   let value,problem;const result=v=>{value=v;};const fail=e=>{problem=e;tx.abort();};
   tx.oncomplete=()=>resolve(value);tx.onerror=tx.onabort=()=>reject(problem??Error('Não foi possível guardar neste navegador.'));
   try{fn(store,result,fail);}catch(e){fail(e);}
  });
 }
 return {
  list:()=>transaction('readonly',(s,result)=>{const q=s.getAll(null,POI_LIMIT);q.onsuccess=()=>result(q.result.flatMap(v=>{const n=normalizePOI(v);return n?[n]:[];}));}),
  save:(v,{editing=false}={})=>{
   const n=normalizePOI(v);if(!n)return Promise.reject(Error('Nome, categoria, coordenadas ou fotografia inválidos.'));
   return transaction('readwrite',(s,done,fail)=>{
    const existing=s.get(n.id);existing.onsuccess=()=>{
     if(Boolean(existing.result)!==editing){fail(Error('Este ponto mudou noutro separador. Reabre a lista.'));return;}
     const count=s.count();count.onsuccess=()=>{
      if(!editing&&count.result>=POI_LIMIT){fail(Error('Limite: 50 pontos neste navegador.'));return;}
      s.put(n);done(n);
     };
    };
   });
  },
  remove:id=>idPattern.test(id)?transaction('readwrite',(s)=>{s.delete(id);}):Promise.reject(Error('Ponto inválido.'))
 };
}
function asJPEG(canvas,quality){return new Promise((resolve,reject)=>canvas.toBlob(b=>b?resolve(b):reject(Error('Não foi possível preparar a foto.')),'image/jpeg',quality));}
export async function makePrivatePOIPhoto(file,doc=document){
 const formats=new Set(['image/jpeg','image/png','image/webp','image/avif','image/gif']);
 if(!(file instanceof Blob)||!formats.has(file.type)||file.size<=0||file.size>SOURCE_BYTES)throw Error('Escolhe uma imagem JPG, PNG, GIF, WebP ou AVIF até 12 MB.');
 const bitmap=await createImageBitmap(file,{imageOrientation:'from-image'});
 const canvas=doc.createElement('canvas'),ctx=canvas.getContext('2d',{alpha:false});
 try{
  if(!ctx||!bitmap.width||!bitmap.height||bitmap.width*bitmap.height>45000000)throw Error('A imagem é demasiado grande.');
  const largest=Math.max(bitmap.width,bitmap.height);let dimension=Math.min(800,largest);
  for(const [quality,limit] of [[.82,800],[.66,800],[.52,640],[.46,480],[.40,360]]){
   dimension=Math.min(dimension,limit);const factor=dimension/largest;
   canvas.width=Math.max(1,Math.round(bitmap.width*factor));canvas.height=Math.max(1,Math.round(bitmap.height*factor));
   ctx.fillStyle='#fff';ctx.fillRect(0,0,canvas.width,canvas.height);ctx.drawImage(bitmap,0,0,canvas.width,canvas.height);
   const output=await asJPEG(canvas,quality);
   if(output.size<=PHOTO_BYTES)return output; // Fresh canvas JPEG contains no source name, EXIF or GPS.
  }throw Error('Não consegui reduzir esta fotografia ao limite por imagem.');
 }finally{bitmap.close();canvas.width=canvas.height=1;}
}
