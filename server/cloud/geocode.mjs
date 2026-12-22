const payload=(status,doc)=>Response.json(doc,{status,headers:{'Cache-Control':'no-store'}});
async function limitedJson(msg,max){
 const reader=msg.body?.getReader();
 if(!reader)throw Error('Missing body');
 const decoder=new TextDecoder('utf-8',{fatal:true});
 let size=0,text='';
 try{while(true){
  const {done,value}=await reader.read();
  if(done)break;
  size+=value.byteLength;
  if(size>max){void reader.cancel();throw Error('Body too large');}
  text+=decoder.decode(value,{stream:true});
 }return JSON.parse(text+decoder.decode());}
 finally{reader.releaseLock();}
}
export async function handleGeocode(req,{origin,key,rate,reserve},fetcher=fetch){
 if(req.method!=='POST')return payload(405,{error:'method'});
 // Native Android clients omit Origin. Browsers must be same-origin.
 if(req.headers.has('Origin')&&req.headers.get('Origin')!==origin)return payload(403,{error:'origin'});
 if(!/^application\/json(?:\s*;|$)/i.test(req.headers.get('Content-Type')||''))return payload(415,{error:'content_type'});
 if(!key)return payload(503,{error:'unavailable'});
 let body;
 try{body=await limitedJson(req,1024);}catch{return payload(400,{error:'invalid_query'});}
 if(!body||typeof body!=='object'||Array.isArray(body)||Object.keys(body).some(k=>k!=='query'&&k!=='language'))return payload(400,{error:'invalid_query'});
 const query=typeof body.query==='string'?body.query.normalize('NFC').trim():'';
 const language=body.language===undefined?'pt-PT':body.language;
 if(query.length<3||query.length>160||/[\u0000-\u001f\u007f]/u.test(query)||!['pt-PT','en-GB'].includes(language))return payload(400,{error:'invalid_query'});
 try{
  if(!await rate()||!await reserve())return payload(429,{error:'quota'});
  const url=new URL('https://api.tomtom.com/maps/orbis/places/geocode');
  url.search=new URLSearchParams({query,maxResults:'5',countryCodesIso2:'PT,ES'});
  const res=await fetcher(url.href,{redirect:'error',headers:{'TomTom-Api-Version':'2','TomTom-Api-Key':key,'Attributes':'results(title,position,address(countryCodeIso2))','Accept':'application/json','Accept-Language':language},signal:AbortSignal.timeout(6000)});
  if(res.status===429)return payload(429,{error:'quota'});
  if(!res.ok)return payload(503,{error:'unavailable'});
  const doc=await limitedJson(res,32768);
  if(!Array.isArray(doc?.results))return payload(503,{error:'unavailable'});
  const results=[];
  for(const a of doc.results.slice(0,5)){
   const p=a?.position?.coordinates;
   if(!Array.isArray(p)||p.length!==2||!p.every(Number.isFinite)||Math.abs(p[0])>180||Math.abs(p[1])>85||!['PT','ES'].includes(a?.address?.countryCodeIso2))continue;
   const label=typeof a.title==='string'?a.title.trim().slice(0,200):'';
   if(label)results.push({label,lon:p[0],lat:p[1]});
  }
  return payload(200,{results,provider:'tomtom'});
 }catch{return payload(503,{error:'unavailable'});}
}
