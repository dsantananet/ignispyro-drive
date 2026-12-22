import {limitedJson} from './geocode.mjs';
const DAY=86400000, RETENTION=90*DAY, MAX_PER_DAY=100;
const endpoint='/api/feedback';
const internal='/internal/private-feedback';
const summaryPath='/api/admin/feedback/summary';
const summaryInternal='/internal/private-feedback-summary';
const keys=['interface','gps','navigation','alerts','overall'];
const respond=(status,doc)=>Response.json(doc,{status,headers:{'Cache-Control':'no-store'}});
export const isFeedback=path=>path===endpoint;
export const isFeedbackInternal=path=>path===internal;
export const isFeedbackSummary=path=>path===summaryPath;
export const isFeedbackSummaryInternal=path=>path===summaryInternal;
const missing=()=>respond(404,{error:'not_found'});
async function matchesSecret(s,t){
 if(typeof s!=='string'||s.length<40||s.length>256||typeof t!=='string'||t.length>400)return false;
 const encoder=new TextEncoder();
 const [stored,provided]=await Promise.all([s,t].map(v=>crypto.subtle.digest('SHA-256',encoder.encode(v))));
 const a=new Uint8Array(stored),b=new Uint8Array(provided);let mismatch=0;
 for(let i=0;i<a.length;i++)mismatch|=a[i]^b[i];
 return mismatch===0;
}
export async function feedbackSummaryEdge(req,env){
 if(!env.FEEDBACK_ADMIN_TOKEN||!env.DRIVE_QUOTA||req.method!=='POST'||new URL(req.url).origin!==env.PUBLIC_ORIGIN||
    req.headers.has('Origin')&&req.headers.get('Origin')!==env.PUBLIC_ORIGIN)return missing();
 try{
  const header=req.headers.get('Authorization')||'';
  if(!header.startsWith('Bearer ')||!await matchesSecret(env.FEEDBACK_ADMIN_TOKEN,header.slice(7)))return missing();
  const b=await limitedJson(req,512);
  if(!b||typeof b!=='object'||Array.isArray(b)||Object.keys(b).some(k=>k!=='includeSuggestions')||
   b.includeSuggestions!==undefined&&typeof b.includeSuggestions!=='boolean')return respond(400,{error:'invalid_request'});
  const stub=env.DRIVE_QUOTA.get(env.DRIVE_QUOTA.idFromName('private-feedback'));
  return stub.fetch('https://quota.internal'+summaryInternal,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({includeSuggestions:b.includeSuggestions===true})});
 }catch{return respond(503,{error:'unavailable'});}
}
export function validateFeedback(body){
 if(!body||typeof body!=='object'||Array.isArray(body)||Object.keys(body).some(k=>!['ratings','suggestion','client','version','submissionId'].includes(k)))return null;
 const {ratings,client,version,submissionId}=body;
 if(!['web','android'].includes(client)||typeof version!=='string'||!/^\d{1,3}\.\d{1,3}\.\d{1,3}(?:-beta\.\d{1,3})?$/.test(version)||typeof submissionId!=='string'||!(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(submissionId)))return null;
 if(!ratings||typeof ratings!=='object'||Array.isArray(ratings)||Object.keys(ratings).length!==5||keys.some(k=>!Object.hasOwn(ratings,k)))return null;
 for(const k of keys)if(!(Number.isInteger(ratings[k])&&ratings[k]>=1&&ratings[k]<=5)&&!(ratings[k]===null&&['gps','navigation','alerts'].includes(k)))return null;
 const raw=body.suggestion??'';
 if(typeof raw!=='string'||Array.from(raw).length>500)return null;
 const suggestion=raw.trim();
 // Do not invite personal data; reject common email/URL/phone and coordinate carriers.
 if(/[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]|@|https?:|www\.|(?:\+?\d[ ().-]*){8,}|[+-]?\d{1,3}\.\d{3,}\s*[,;]\s*[+-]?\d{1,3}\.\d{3,}/i.test(suggestion))return null;
 return {ratings:Object.fromEntries(keys.map(k=>[k,ratings[k]])),suggestion,client,version,submissionId:submissionId.toLowerCase()};
}
function coarseAddress(ip){
 if(typeof ip!=='string'||ip.length>45)return null;
 const v4=ip.match(/^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/);
 if(v4&&v4.slice(1).every(x=>Number(x)<=255))return v4.slice(1,4).join('.')+'.0/24';
 if(!/^[a-f0-9:]+$/i.test(ip)||!ip.includes(':'))return null;
 const parts=ip.toLowerCase().split('::');if(parts.length>2)return null;
 const head=parts[0]?.split(':').filter(Boolean)??[],tail=parts[1]?.split(':').filter(Boolean)??[];
 if([...head,...tail].some(x=>x.length>4)||parts.length===1&&head.length!==8||head.length+tail.length>8)return null;
 return [...head,...Array(8-head.length-tail.length).fill('0'),...tail].slice(0,4).map(x=>Number.parseInt(x,16).toString(16)).join(':')+'/64';
}
export async function feedbackEdge(req,env){
 if(req.method!=='POST')return respond(405,{error:'method'});
 if(env.FEEDBACK_ENABLED!=='on'||!env.DRIVE_QUOTA||!env.FEEDBACK_WRITE_RATE)return respond(503,{error:'unavailable'});
 const url=new URL(req.url);
 if(url.origin!==env.PUBLIC_ORIGIN||url.protocol!=='https:'||req.headers.has('Origin')&&req.headers.get('Origin')!==env.PUBLIC_ORIGIN)return respond(403,{error:'origin'});
 if(!/^application\/json(?:\s*;|$)/i.test(req.headers.get('Content-Type')||''))return respond(415,{error:'content_type'});
 let value;
 try{value=validateFeedback(await limitedJson(req,4096));}catch{}
 if(!value)return respond(400,{error:'invalid_feedback'});
 const masked=coarseAddress(req.headers.get('CF-Connecting-IP'));
 if(!masked)return respond(503,{error:'unavailable'});
 try{
  // Ephemeral platform-only rate key. No address or hash is passed to the DO.
  const day=Math.floor(Date.now()/DAY);
  const bytes=new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode('feedback-beta|'+day+'|'+masked)));
  const rateKey=Array.from(bytes,n=>n.toString(16).padStart(2,'0')).join('');
  if(!(await env.FEEDBACK_WRITE_RATE.limit({key:rateKey})).success)return respond(429,{error:'rate_limit'});
  const stub=env.DRIVE_QUOTA.get(env.DRIVE_QUOTA.idFromName('private-feedback'));
  return stub.fetch('https://quota.internal'+internal,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(value)});
 }catch{return respond(503,{error:'unavailable'});}
}
export function makeFeedbackData(ctx,sql,{now=Date.now}={}){
 sql.exec('CREATE TABLE IF NOT EXISTS feedback (id TEXT PRIMARY KEY, day INTEGER NOT NULL, ratings TEXT NOT NULL, suggestion TEXT NOT NULL, client TEXT NOT NULL, version TEXT NOT NULL)');
 sql.exec('CREATE INDEX IF NOT EXISTS feedback_day ON feedback(day)');
 async function schedule(){
  const due=await ctx.storage.getAlarm();if(due===null)await ctx.storage.setAlarm(now()+DAY);
 }
 async function collect(req){
  if(req.method!=='POST')return respond(405,{error:'method'});
  let v;
  try{v=validateFeedback(await limitedJson(req,4096));}catch{}
  if(!v)return respond(400,{error:'invalid_feedback'});
  try{
   const today=Math.floor(now()/DAY);
   // Schedule retention before confirming receipt.
   await ctx.storage.put('private_feedback_store',true);
   await schedule();
   const result=ctx.storage.transactionSync(()=>{
    sql.exec('DELETE FROM feedback WHERE day<=?',today-RETENTION/DAY);
    if([...sql.exec('SELECT id FROM feedback WHERE id=?',v.submissionId)].length)return 'duplicate';
    if(Number([...sql.exec('SELECT COUNT(*) AS n FROM feedback WHERE day=?',today)][0]?.n||0)>=MAX_PER_DAY)return 'cap';
    sql.exec('INSERT INTO feedback(id,day,ratings,suggestion,client,version) VALUES(?,?,?,?,?,?)',v.submissionId,today,JSON.stringify(v.ratings),v.suggestion,v.client,v.version);
    return 'accepted';
   });
   return result==='cap'?respond(429,{error:'rate_limit'}):result==='duplicate'?respond(200,{status:'accepted',duplicate:true}):respond(201,{status:'accepted'});
  }catch{return respond(503,{error:'unavailable'});}
 }
 async function expire(){
  sql.exec('DELETE FROM feedback WHERE day<=?',Math.floor(now()/DAY)-RETENTION/DAY);
  if([...sql.exec('SELECT id FROM feedback LIMIT 1')].length)await ctx.storage.setAlarm(now()+DAY);
 }
 async function summary(req){
  if(req.method!=='POST')return missing();
  try{
   const {includeSuggestions}=await limitedJson(req,512);
   const from=Math.floor(now()/DAY)-RETENTION/DAY;
   const totals=Object.fromEntries(keys.map(k=>{
    // k is a constant allowlist value, not user input.
    const x=[...sql.exec("SELECT COUNT(json_extract(ratings,'$."+k+"')) AS n, ROUND(AVG(json_extract(ratings,'$."+k+"')),2) AS mean FROM feedback WHERE day>?",from)][0];
    return [k,{count:Number(x.n),average:x.mean??null}];
   }));
   const count=Number([...sql.exec('SELECT COUNT(*) AS n FROM feedback WHERE day>?',from)][0]?.n||0);
   const output={count,windowDays:RETENTION/DAY,ratings:totals};
   if(includeSuggestions===true)output.suggestions=[...sql.exec("SELECT suggestion FROM feedback WHERE day>? AND suggestion<>'' ORDER BY day DESC LIMIT 100",from)]
    .map(x=>String(x.suggestion).replace(/[<>]/g,'').replace(/\b[\w.+-]+@[\w.-]+\b/gu,'[removido]').replace(/(?:\+?\d[ ().-]*){8,}/g,'[removido]')).filter(Boolean);
   return respond(200,output);
  }catch{return respond(503,{error:'unavailable'});}
 }
 return {collect,expire,summary};
}
