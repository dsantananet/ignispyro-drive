import cities from './data/geo-iberia.mjs';
import {coord,compact} from './routes.mjs';
export const regions={
 iberia:[[-9.7,35.8],[3.6,44.1]],
 pt:[[-9.55,36.9],[-6.15,42.2]],
 es:[[-9.4,35.8],[3.55,43.95]],
 az:[[-31.4,36.85],[-24.65,40.02]],
 md:[[-17.35,32.35],[-16.15,33.18]],
 ic:[[-18.24,27.50],[-13.20,29.52]],
 ib:[[-1.85,38.55],[4.56,40.25]],
};
const normal=v=>compact(v).normalize('NFD').replace(/[\u0300-\u036f]/g,'').trim().toLowerCase();
const country={PT:'Portugal',ES:'Espanha'};
const aliases={'lisbon':'lisboa','corunha':'a coruna','sao sebastiao':'donostia / san sebastian','seville':'sevilla','valencia':'valencia','merida':'merida','madrid':'madrid'};
const names=new Map;
const pilot={fundao:[-7.5014,40.1392],'castelo branco':[-7.4915,39.8222],covilha:[-7.5039,40.2804]};
for(const t of cities){for(const key of new Set(t.slice(0,2).map(normal))){
 const by=names.get(key)||[];
 by.push(t); names.set(key,by);
}}
function pick(q,cc){
 if((!cc||cc==='PT') && Object.hasOwn(pilot,q))return pilot[q];
 const v=aliases[q]||q;
 const a=(names.get(v)||[]).filter(t=>!cc||t[2]===cc);
 return a.length===1 ? [a[0][3],a[0][4]] : null;
}
export function localPoint(input){
 const x=compact(input),p=coord(x);
 if(p)return [p[1],p[0]];
 const n=normal(x);
 const m=n.match(/^(.+),\s*(portugal|espanha|espana|spain)$/);
 if(m)return pick(m[1].trim(),m[2]==='portugal'?'PT':'ES');
 return pick(n,undefined);
}
export function suggestions(){
 return cities.slice(0,320).map(t=>t[0]+', '+country[t[2]]);
}
