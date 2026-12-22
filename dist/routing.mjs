const rad=x=>x*Math.PI/180;
const R=6371008.8;
export function isPosition(x){return Array.isArray(x)&&x.length===2&&x.every(Number.isFinite)&&Math.abs(x[0])<=180&&Math.abs(x[1])<=90;}
export function meters(a,b){
  const u=Math.sin(rad(b[1]-a[1])/2)**2+Math.cos(rad(a[1]))*Math.cos(rad(b[1]))*Math.sin(rad(b[0]-a[0])/2)**2;
  return 2*R*Math.asin(Math.sqrt(Math.min(1,u)));
}
const point = p => { if(!isPosition(p))throw Error('Localização inválida.');return p; };
const modifiers={'right':'à direita','left':'à esquerda','slight right':'ligeiramente à direita','slight left':'ligeiramente à esquerda','sharp right':'acentuadamente à direita','sharp left':'acentuadamente à esquerda','straight':'em frente','uturn':'e inverte o sentido'};
export function instruction(step) {
  const given=typeof step.instruction==='string'?step.instruction.replace(/[\u0000-\u001f\u007f-\u009f\u202a-\u202e\u2066-\u2069]/g,' ').replace(/\s+/g,' ').trim():'';
  if(given && given.length<=240 && !/[<>]/.test(given))return given;
  const m=step.maneuver, name=String(step.name || step.ref || '').trim().slice(0,120), road=name?' para '+name:'';
  const turn=modifiers[m.modifier]||'';
  switch(m.type) {
  case 'depart': return 'Parte'+(name?' pela '+name:'')+'.';
  case 'arrive': return 'Chegaste ao destino.';
  case 'turn': return m.modifier==='uturn'?'Inverte o sentido quando for permitido.':'Vira'+(turn?' '+turn:'')+road+'.';
  case 'new name': return 'Continua'+(name?' pela '+name:'')+'.';
  case 'merge': case 'on ramp': return 'Entra'+(turn?' '+turn:'')+road+'.';
  case 'off ramp': return 'Sai'+(turn?' '+turn:'')+road+'.';
  case 'fork': case 'end of road': return 'Segue'+(turn?' '+turn:'')+road+'.';
  case 'continue': return 'Continua'+(turn?' '+turn:'')+road+'.';
  case 'roundabout': case 'rotary': case 'roundabout turn':
    return Number.isInteger(m.exit)&&m.exit>0?'Na rotunda, toma a '+m.exit+'.ª saída'+road+'.':'Segue pela rotunda'+road+'.';
  case 'exit roundabout': case 'exit rotary': return 'Sai da rotunda'+road+'.';
  case 'notification': return 'Continua'+(name?' pela '+name:'')+'.';
  default:return 'Segue o itinerário no mapa.';
  }
}
function project(a,b,p){
  const x = t=> (t[0]-p[0])*Math.cos(rad(p[1]))*R*Math.PI/180;
  const y = t=> (t[1]-p[1])*R*Math.PI/180;
  const ax=x(a),ay=y(a),dx=x(b)-ax,dy=y(b)-ay,den=dx*dx+dy*dy;
  const frac=den?Math.max(0,Math.min(1,-(ax*dx+ay*dy)/den)):0;
  return {frac,off:Math.hypot(ax+frac*dx,ay+frac*dy)};
}
export function normalizeOSRM(doc) {
  const r=doc?.routes?.[0], coordinates=r?.geometry?.coordinates;
  if(doc?.code!=='Ok'||r?.geometry?.type!=='LineString'||!Array.isArray(coordinates)||coordinates.length<2||coordinates.length>100000||!coordinates.every(isPosition)||!Number.isFinite(r.distance)||!Number.isFinite(r.duration)||r.distance<=0||r.duration<=0)throw Error('O serviço não devolveu um itinerário utilizável.');
  if(!Array.isArray(r.legs)||r.legs.length!==1||!Array.isArray(r.legs[0].steps))throw Error('O serviço não devolveu indicações.');
  const raw=r.legs[0].steps;
  if(raw.length<2||raw.length>5000||raw[0]?.maneuver?.type!=='depart'||raw.at(-1)?.maneuver?.type!=='arrive')throw Error('As indicações recebidas não são completas.');
  const cum=[0];
  for(let i=1;i<coordinates.length;i++)cum.push(cum[i-1]+meters(coordinates[i-1],coordinates[i]));
  let s=0;
  const steps=raw.map((v,i)=>{
    const at=v.maneuver?.location;point(at);
    if(!Number.isFinite(v.distance)||v.distance<0)throw Error('Indicações inválidas.');
    let best=s, d=Infinity;
    if(i===raw.length-1)best=coordinates.length-1;
    else for(let j=s;j<coordinates.length;j++){
      const n=meters(at,coordinates[j]);if(n<d){best=j;d=n;}if(n<1.6)break;
    }
    s=best;
    return {text:instruction(v),location:at,distance:v.distance,routeAt:cum[best],index:best};
  });
  return {coordinates,cum,steps,distance:r.distance,duration:r.duration,liveTraffic:doc.provider==="tomtom" && doc.liveTraffic===true};
}
export function navigationFix(route,pos,accuracy,lastIndex=null,lastDistance=0){
  if(!isPosition(pos)||!Number.isFinite(accuracy)||accuracy<0||accuracy>60)return {state:'weak'};
  let best=null,grade=Infinity;
  for(let i=0;i<route.coordinates.length-1;i++){
    if(lastIndex!==null&&(route.cum[i]+100<lastDistance||route.cum[i]-800>lastDistance))continue;
    const q=project(route.coordinates[i],route.coordinates[i+1],pos);
    const along=route.cum[i]+q.frac*(route.cum[i+1]-route.cum[i]);
    const g=q.off+(lastIndex!==null&&along<lastDistance-15?Math.min(22,(lastDistance-along)/2):0);
    if(g<grade){grade=g;best={...q,index:i,along};}
  }
  if(!best||best.off>Math.max(36,accuracy*1.6))return {state:'off'};
  if(lastIndex===null && (best.along>160 || meters(pos,route.coordinates[0])>Math.max(130,3*accuracy)))return {state:'not-start'};
  const arrived=route.cum.at(-1)-best.along<34&&meters(pos,route.coordinates.at(-1))<Math.max(31,accuracy);
  return {...best,state:arrived?'arrived':'on',next:route.steps.find(v=>v.routeAt>best.along+15)||route.steps.at(-1)};
}
export async function fetchRoute(start,end,{signal,fetcher=globalThis.fetch,endpoint='/api/route'}={}){
  point(start);point(end);if(meters(start,end)<20)throw Error('A partida e o destino são demasiado próximos.');
  const r=await fetcher(endpoint,{method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify({start,end}),cache:'no-store',signal});
  if(!r.ok){
    if(r.status===404||r.status===503)throw Error('O cálculo de rotas ainda não está disponível.');
    if(r.status===429)throw Error('Demasiados pedidos. Tenta mais tarde.');
    if(r.status===422)throw Error('Não encontrei um itinerário rodoviário entre estes locais.');
    throw Error('Não consegui obter um itinerário agora.');
  }
  const type=r.headers.get('content-type')||'';
  if(!type.toLowerCase().includes('application/json'))throw Error('O cálculo de rotas ainda não está disponível.');
  return normalizeOSRM(await r.json());
}
export function formattedDistance(n){return n>=1000?(n/1000).toLocaleString('pt-PT',{maximumFractionDigits:n>=10000?0:1})+' km':Math.max(0,Math.round(n/10)*10)+' m';}
export function formattedDuration(n){const mins=Math.max(1,Math.round(n/60));return mins<60?mins+' min':Math.floor(mins/60)+' h '+(mins%60)+' min';}
