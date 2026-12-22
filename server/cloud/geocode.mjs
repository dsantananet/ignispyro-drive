const payload=(status,doc)=>Response.json(doc,{status,headers:{'Cache-Control':'no-store'}});
export const geocodeUnavailable=phase=>Response.json({error:'unavailable'},{status:503,headers:{'Cache-Control':'no-store','X-Drive-Geocode':phase}});
export async function limitedJson(msg,max){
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
export async function handleGeocode(req,{origin,key,rate,reserve,provider='tomtom',osm},fetcher=fetch){
 if(req.method!=='POST')return payload(405,{error:'method'});
 // Native Android clients omit Origin. Browsers must be same-origin.
 if(req.headers.has('Origin')&&req.headers.get('Origin')!==origin)return payload(403,{error:'origin'});
 if(!/^application\/json(?:\s*;|$)/i.test(req.headers.get('Content-Type')||''))return payload(415,{error:'content_type'});
 if(!['tomtom','osm-public-beta'].includes(provider)||provider==='tomtom'&&!key)return geocodeUnavailable('configuration');
 let body;
 try{body=await limitedJson(req,1024);}catch{return payload(400,{error:'invalid_query'});}
 if(!body||typeof body!=='object'||Array.isArray(body)||Object.keys(body).some(k=>k!=='query'&&k!=='language'&&k!=='publicSearch'))return payload(400,{error:'invalid_query'});
 const query=typeof body.query==='string'?body.query.normalize('NFC').trim():'';
 const language=body.language===undefined?'pt-PT':body.language;
 if(query.length<3||query.length>160||/[\u0000-\u001f\u007f]/u.test(query)||!['pt-PT','en-GB'].includes(language))return payload(400,{error:'invalid_query'});
 if(provider==='osm-public-beta'){
  if(body.publicSearch!==true||!publicStreetOrPlace(query))return payload(400,{error:'public_search_only'});
  try{if(!await rate())return payload(429,{error:'quota'});return await osm(query,language);}
  catch{return geocodeUnavailable('safeguard');}
 }
 try{if(!await rate()||!await reserve())return payload(429,{error:'quota'});}
 catch{return geocodeUnavailable('safeguard');}
 let res;
 try{
  const url=new URL('https://api.tomtom.com/search/2/geocode/'+encodeURIComponent(query)+'.json');
  url.search=new URLSearchParams({key,limit:'5',countrySet:'PT,ES',language});
  res=await fetcher(url.href,{redirect:'error',headers:{'Accept':'application/json'},signal:AbortSignal.timeout(6000)});
 }catch{return geocodeUnavailable('connection');}
 if(res.status===429)return payload(429,{error:'quota'});
 if([401,403].includes(res.status))return geocodeUnavailable('provider-authorization');
 if(res.status===400)return geocodeUnavailable('provider-request');
 if(!res.ok)return geocodeUnavailable('provider-response');
 try{
  const doc=await limitedJson(res,32768);
  if(!Array.isArray(doc?.results))return geocodeUnavailable('provider-format');
  const results=[];
  for(const a of doc.results.slice(0,5)){
   const p=[a?.position?.lon,a?.position?.lat];
   if(!Array.isArray(p)||p.length!==2||!p.every(Number.isFinite)||Math.abs(p[0])>180||Math.abs(p[1])>85||!['PT','ES'].includes(a?.address?.countryCode))continue;
   const label=typeof a.address.freeformAddress==='string'?a.address.freeformAddress.trim().slice(0,200):'';
   if(label)results.push({label,lon:p[0],lat:p[1]});
  }
  return payload(200,{results,provider:'tomtom'});
 }catch{return geocodeUnavailable('provider-format');}
}

// Conservative beta guardrail; user also explicitly confirms the query is public.
export function publicStreetOrPlace(q){
 const n=q.normalize('NFD').replace(/\p{M}/gu,'').toLowerCase();
 if(!/^[\p{L}\p{M}\p{N} ,.'’/()&-]+$/u.test(q)||!/[\p{L}]{3}/u.test(q))return false;
 if(/\b(?:apartamento|appartement|piso|bloco|lote|fracao|porta|door|numero|nro|escalera|esq|dto|andar)\b|\bn[º°ªo.]\s*\d/.test(n))return false;
 // Keep road refs and calendar names, but reject other digits (door/flat, contact or postcode).
 if(/\d/.test(n.replace(/\b(?:a|ap|ip|ic|en|n|cm|em|m|er|ex|ma|po|ou|l|b|gi|c|tf|gc)[- ]?\d{1,4}\b/g,'').replace(/\b(?:[1-9]|[12][0-9]|3[01])\s+de\s+[a-z]{3,}/g,'')))return false;
 return /\b(?:rua|avenida|praca|largo|travessa|estrada|rotunda|calçada|calcada|beco|alameda|ponte|estacao|aeroporto|terminal|museu|torre|castelo|parque|jardim|palacio|mosteiro|forte|miradouro|universidade|biblioteca|mercado|catedral|santuario|igreja|monumento|praia|hospital|calle|plaza|paseo|camino|carretera|glorieta|puente|estacion|aeropuerto|museo|castillo|jardin|palacio|monasterio|mirador|universidad|biblioteca|mercado|iglesia|playa|carrer|placa|avinguda|passeig)\b|\b(?:a|ap|ip|ic|en|n|cm|em|m|er|ex|ma|po|ou|l|b|gi|c|tf|gc)[- ]?\d{1,4}\b/.test(n);
}
