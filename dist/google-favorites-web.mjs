import {planFavoritesMerge,resolveFavoritesMerge} from './favorites-merge.mjs';
const path='/api/auth/google', favPath='/api/favorites';
const scriptURL='https://accounts.google.com/gsi/client';
export function createGoogleFavoritesWeb({fetcher=fetch,readLocal,replaceLocal,doc=document,google=()=>window.google}){
 let csrf=null,baseline=null,review=null,scriptPromise=null,flow=0;
 function loadGIS(){
  if(google()?.accounts?.id)return Promise.resolve();
  if(!scriptPromise)scriptPromise=new Promise((resolve,reject)=>{
   const s=doc.createElement('script');s.src=scriptURL;s.async=true;s.defer=true;s.onload=resolve;
   s.onerror=()=>{s.remove();scriptPromise=null;reject(Error('google_unavailable'));};doc.head.append(s);
  });
  return scriptPromise;
 }
 const jsonRequest=(url,method,body,signal)=>fetcher(url,{method,signal,credentials:'same-origin',cache:'no-store',
  headers:{...(body===undefined?{}:{'Content-Type':'application/json'}),...(csrf&&method!=='GET'?{'X-Drive-CSRF':csrf}:{})},
  ...(body===undefined?{}:{body:JSON.stringify(body)})});
 async function getJSON(url,method='GET',body){
  const r=await jsonRequest(url,method,body,AbortSignal.timeout(9000));
  return {status:r.status,body:await r.json()};
 }
 function forget(){flow++;csrf=null;baseline=null;review=null;google()?.accounts?.id?.disableAutoSelect();}
 async function beginLogin(container,onResult){
  const serial=++flow;csrf=null;baseline=null;review=null;
  const config=await getJSON(path+'/config');
  if(config.status!==200||!config.body.enabled||serial!==flow)return {status:config.status};
  await loadGIS();
  const api=google()?.accounts?.id;if(!api||serial!==flow)return {status:503};
  const challenge=await getJSON(path+'/challenge','POST',{client:'web'});
  if(challenge.status!==201||serial!==flow)return {status:challenge.status};
  const {challengeId,nonce}=challenge.body;
  if(!challengeId||!nonce)return {status:503};
  api.initialize({client_id:config.body.webClientId,nonce,auto_select:false,ux_mode:'popup',callback:async credential=>{
   if(serial!==flow||typeof credential?.credential!=='string')return;
   try{
    const x=await getJSON(path+'/session','POST',{client:'web',challengeId,idToken:credential.credential});
    if(serial!==flow)return;
    if(x.status===201)csrf=x.body.csrfToken;
    onResult({status:x.status,authenticated:x.status===201});
   }catch{if(serial===flow)onResult({status:503,authenticated:false});}
  }});
  container.replaceChildren();api.renderButton(container,{type:'standard',text:'signin_with',size:'large'});
  return {status:200};
 }
 async function restore(){
  const x=await getJSON(path+'/status'),next=x.status===200?x.body.csrfToken:null;
  if(next!==csrf||!next){flow++;baseline=null;review=null;}csrf=next;return Boolean(csrf);
 }
 async function readCloud(){
  if(!csrf)return {status:401};const serial=flow,expected=csrf;
  const x=await getJSON(favPath);
  if(serial!==flow)return {status:409};
  if(x.status===401){forget();return {status:401};}
  if(x.status!==200)return {status:x.status};
  const session=await getJSON(path+'/status');
  if(serial!==flow)return {status:409};
  if(session.status===401||session.status===200&&session.body.csrfToken!==expected){forget();return {status:401};}
  if(session.status!==200)return {status:session.status};
  return {status:200,body:x.body};
 }
 async function cloudMarkers(){
  const x=await readCloud();return {status:x.status,slots:x.status===200?x.body.slots:[]};
 }
 async function preview(){
  if(!csrf)return {status:401};const serial=flow;review=null;
  const x=await readCloud();
  if(serial!==flow&&x.status!==401)return {status:409};
  if(x.status!==200)return {status:x.status};
  const local=structuredClone(readLocal());
  review={rev:x.body.revision,local,cloud:x.body.slots,plan:planFavoritesMerge({local,cloud:x.body.slots,baseline})};
  return {status:200,...structuredClone(review)};
 }
 async function saveToCloud(choices,{consent=false}={}){
  if(!csrf||!review||!consent)return {status:400};
  if(JSON.stringify(readLocal())!==JSON.stringify(review.local))return {status:409,requiresPreview:true};
  const slots=resolveFavoritesMerge(review.plan,choices);if(!slots)return {status:409,requiresChoice:true};
  const serial=flow,x=await getJSON(favPath,'PUT',{revision:review.rev,slots,consent:true});
  if(serial!==flow)return {status:401};
  if(x.status===200){baseline=JSON.stringify(x.body.slots)===JSON.stringify(review.local)?structuredClone(x.body.slots):null;review=null;}
  else if(x.status===409)review=null;
  return {status:x.status,requiresPreview:x.status===409,...(x.status===200?{slots:x.body.slots}:{})};
 }
 function copyMergedToDevice(choices,confirmed){
  if(!csrf||!review||confirmed!==true)return false;
  if(JSON.stringify(readLocal())!==JSON.stringify(review.local))return false;
  const merged=resolveFavoritesMerge(review.plan,choices);if(!merged)return false;
  if(replaceLocal(structuredClone(merged))===false)return false;
  baseline=JSON.stringify(merged)===JSON.stringify(review.cloud)?structuredClone(review.cloud):null;
  review=null;return true;
 }
 async function copyFavoriteToDevice(slot,{confirmed=false,replaceConfirmed=false}={}){
  if(!csrf||!review||confirmed!==true||!Number.isInteger(slot)||slot<0||slot>4)return {status:400};
  const serial=flow,shown=review,expectedCsrf=csrf;
  const source=shown.cloud.find(v=>v.slot===slot),shownLocal=shown.local.find(v=>v.slot===slot);
  const same=(a,b)=>a===b||Boolean(a&&b&&a.slot===b.slot&&a.name===b.name&&a.lat===b.lat&&a.lon===b.lon);
  if(!source)return {status:400};
  if(shownLocal&&!same(shownLocal,source)&&replaceConfirmed!==true)return {status:409,requiresReplace:true};
  // One read confirms the browser cookie still refers to the same Drive
  // session (e.g. another tab may have signed out or switched accounts).
  const x=await getJSON(path+'/status');
  if(serial!==flow||review!==shown)return {status:409,requiresPreview:true};
  if(x.status===401||x.status===200&&x.body.csrfToken!==expectedCsrf){forget();return {status:401};}
  if(x.status!==200)return {status:x.status};
  const current=readLocal(),currentSlot=current.find(v=>v.slot===slot);
  if(!same(currentSlot,shownLocal)){review=null;return {status:409,requiresPreview:true};}
  const next=current.filter(v=>v.slot!==slot).concat(structuredClone(source)).sort((a,b)=>a.slot-b.slot);
  if(!same(currentSlot,source)&&replaceLocal(next)===false)return {status:503};
  review=null;return {status:200};
 }
 async function deleteCloud(confirmed){
  if(!csrf||!review||confirmed!==true)return {status:400};
  const serial=flow,x=await getJSON(favPath,'DELETE',{revision:review.rev});
  if(serial!==flow)return {status:401};
  if(x.status===200){baseline=[];review=null;}
  if(x.status===409)review=null;
  return {status:x.status,requiresPreview:x.status===409};
 }
 async function avatarPreference(method='GET',avatar){
  if(!csrf)return {status:401};const serial=flow,expected=csrf;
  const x=await getJSON('/api/profile/avatar',method,method==='PUT'?{avatar}:undefined);
  if(serial!==flow)return {status:409};
  if(x.status===401){forget();return {status:401};}
  if(x.status!==200)return {status:x.status};
  // GET is read-only, but still verify that a concurrent account switch
  // has not changed the cookie before returning any account-specific view.
  if(method==='GET'){
   const session=await getJSON(path+'/status');
   if(serial!==flow)return {status:409};
   if(session.status===401||session.status===200&&session.body.csrfToken!==expected){forget();return {status:401};}
   if(session.status!==200)return {status:session.status};
  }
  return {status:200,avatar:x.body.avatar};
 }
 async function logout(){
  if(!csrf)return {status:401};const serial=flow;
  try{
   const x=await getJSON(path+'/logout','POST',{});
   if(serial===flow&&(x.status===200||x.status===401))forget();
   return {status:x.status};
  }catch{return {status:503};}
 }
 return {beginLogin,restore,preview,cloudMarkers,saveToCloud,copyMergedToDevice,copyFavoriteToDevice,deleteCloud,avatarPreference,logout};
}
