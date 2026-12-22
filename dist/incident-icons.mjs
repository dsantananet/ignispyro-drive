const svg='http://www.w3.org/2000/svg';
const glyphs={
 unknown:'M12 5v8m0 4h.01',
 accident:'M12 3l2 6 6-2-3 5 4 3-6 1-3 5-2-6-6 2 3-5-4-3 6-1z',
 fog:'M4 8h16M6 12h13M3 16h15',
 dangerousConditions:'M12 4l9 15H3zM12 9v4m0 3h.01',
 rain:'M6 5h12M7 9l-2 5m7-5-2 7m7-7-2 5',
 ice:'M12 4v16M5 8l14 8M5 16l14-8',
 jam:'M4 7h15m-2-2 2 2-2 2M4 12h12m-2-2 2 2-2 2M4 17h8m-2-2 2 2-2 2',
 laneClosed:'M5 20V4m7 16v-6l6-6m-2-4 4 4m0-4-4 4',
 roadClosed:'M4 8h16v8H4zM7 14l4-4m2 4 4-4M7 16v4m10-4v4',
 roadWorks:'M6 19h12M8 16l4-12 4 12zM10 10h4',
 wind:'M4 9h12q4 0 3-3-1-2-3 0m-12 7h15m-15 4h11q3 0 2 2',
 flooding:'M4 10q2-3 4 0t4 0t4 0t4 0M4 15q2-3 4 0t4 0t4 0t4 0',
 brokenDownVehicle:'M5 14l2-5h10l2 5v4H5zM7 18v2m10-2v2m-9-5h.01m8 0h.01M20 5v4m0 3h.01',
 slow:'M5 18a8 8 0 1 1 14 0M12 13l-4 2m4-2h.01',
 shoulder_vehicle:'M4 5v14m3-4 2-4h7l2 4v3H7zM9 18v2m7-2v2m-6-5h.01m5 0h.01'
};
export const tomtomKinds=Object.freeze({
 unknown:'Incidente de tipo não indicado',accident:'Acidente',fog:'Nevoeiro',dangerousConditions:'Condições perigosas',
 rain:'Chuva',ice:'Gelo',jam:'Congestionamento',laneClosed:'Via fechada',roadClosed:'Estrada cortada',
 roadWorks:'Obras',wind:'Vento',flooding:'Inundação',brokenDownVehicle:'Veículo avariado'
});
export const incidentPalette=Object.freeze({
 unknown:'#475569',accident:'#B42318',slow:'#806014',jam:'#A4420A',laneClosed:'#17212B',roadClosed:'#17212B',
 roadWorks:'#A94E15',dangerousConditions:'#765300',fog:'#17588B',rain:'#17588B',ice:'#17588B',wind:'#17588B',
 flooding:'#17588B',brokenDownVehicle:'#4C478F',shoulder_vehicle:'#4C478F'
});
export const communityKinds=Object.freeze({accident:'accident',closure:'roadClosed',hazard:'dangerousConditions',jam:'jam',slow:'slow',shoulder_vehicle:'shoulder_vehicle'});
const routeTime=value=>{
 if(typeof value!=='string'||value.length>40||!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}.*(?:Z|[+-]\d{2}:?\d{2})$/i.test(value))return null;
 const n=Date.parse(value);return Number.isFinite(n)?new Date(n).toISOString().slice(0,16).replace('T',' ')+' UTC':null;
};
const bounded=value=>typeof value==='string'?value.slice(0,400).replace(/[\x00-\x1f\x7f]/g,' ').replace(/\b[^\s@]+@[^\s@]+\.[^\s@]+\b/g,'[omitido]').trim():null;
export function tomtomDetails(feature){
 const p=feature?.properties||{},point=feature?.geometry?.coordinates;
 if(feature?.geometry?.type!=='Point'||!Array.isArray(point)||point.length<2||!point.slice(0,2).every(Number.isFinite))return null;
 const category=Object.hasOwn(tomtomKinds,p.icon_category_0)?p.icon_category_0:'unknown';
 const extras=[];
 for(let i=1;i<5;i++){
  const extra=p['icon_category_'+i];if(Object.hasOwn(tomtomKinds,extra)&&extra!==category&&!extras.includes(tomtomKinds[extra]))extras.push(tomtomKinds[extra]);
 }
 return {id:typeof p.id==='string'&&p.id.length<=150?p.id:null,category,title:tomtomKinds[category],point:point.slice(0,2),extras,
  description:bounded(p.description_0),start:routeTime(p.start_time),end:routeTime(p.end_time),updated:routeTime(p.last_report_time)};
}
export function attachCommunityIcon(node,type){
 const path=document.createElementNS(svg,'path'),icon=document.createElementNS(svg,'svg');
 node.style.setProperty('--incident-color',incidentPalette[communityKinds[type]]||incidentPalette.unknown);
 icon.setAttribute('viewBox','0 0 24 24');icon.setAttribute('aria-hidden','true');
 path.setAttribute('d',glyphs[communityKinds[type]]||glyphs.unknown);
 path.setAttribute('fill','none');path.setAttribute('stroke','currentColor');path.setAttribute('stroke-width','1.65');
 path.setAttribute('stroke-linecap','round');path.setAttribute('stroke-linejoin','round');icon.append(path);node.replaceChildren(icon);
}
export function installIncidentIcons(map){
 for(const kind of Object.keys(tomtomKinds)){
  const id='drive-incident-'+kind;if(map.hasImage(id))continue;
  const canvas=document.createElement('canvas');canvas.width=canvas.height=64;
  const ctx=canvas.getContext('2d');if(!ctx)continue;
  ctx.scale(2,2);
  ctx.fillStyle='#17212B';ctx.beginPath();ctx.arc(16,16,15.8,0,Math.PI*2);ctx.fill();
  ctx.fillStyle=incidentPalette[kind];ctx.strokeStyle='#fff';ctx.lineWidth=2;
  ctx.beginPath();ctx.arc(16,16,13.8,0,Math.PI*2);ctx.fill();ctx.stroke();
  ctx.save();ctx.translate(4,4);
  ctx.strokeStyle='#fff';ctx.lineWidth=1.6;ctx.lineJoin='round';ctx.lineCap='round';
  ctx.stroke(new Path2D(glyphs[kind]||glyphs.unknown));ctx.restore();
  map.addImage(id,ctx.getImageData(0,0,64,64),{pixelRatio:2});
 }
}
export function tomtomPopup(det){
 const box=document.createElement('div'),heading=document.createElement('strong');
 heading.textContent=det.title;box.append(heading);
 const entries=[det.description,det.extras.length?'Também indica: '+det.extras.join(', '):null,
  det.start?'Início: '+det.start:null,det.end?'Fim previsto: '+det.end:null,det.updated?'Último relato: '+det.updated:null];
 for(const item of entries.filter(Boolean)){const row=document.createElement('div');row.textContent=item;box.append(row);}
 const source=document.createElement('a');source.href='https://www.tomtom.com/legal/';source.textContent='Fonte: TomTom';source.target='_blank';source.rel='noopener noreferrer';box.append(source);
 return box;
}
