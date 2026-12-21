export function compact(s){return String(s??'').trim().replace(/\s+/gu,' ').slice(0,160)}
export function coord(raw){const m=compact(raw).match(/^([+-]?\d+(?:\.\d+)?)\s*,\s*([+-]?\d+(?:\.\d+)?)$/);if(!m)return null;const [lat,lon]=m.slice(1).map(Number);return Math.abs(lat)<=90&&Math.abs(lon)<=180?[lat,lon]:null}
export function navLinks(origin,dest){
 origin=compact(origin);dest=compact(dest);
 if(!dest)throw new TypeError('Escreve um destino.');
 for(const v of [origin,dest]){if(/^[+-]?\d+(?:\.\d+)?\s*,\s*[+-]?\d+(?:\.\d+)?$/.test(v)&&!coord(v))throw new RangeError('Coordenadas fora dos limites.');}
 const point=coord(dest),target=point?.join(',')??dest;
 const google=new URL('https://www.google.com/maps/dir/'); Object.entries({api:'1',destination:target,travelmode:'driving',dir_action:'navigate'}).forEach(([k,v])=>google.searchParams.set(k,v));if(origin)google.searchParams.set('origin',origin);
 const apple=new URL('https://maps.apple.com/');apple.searchParams.set('daddr',target);apple.searchParams.set('dirflg','d');if(origin)apple.searchParams.set('saddr',origin);
 const waze=new URL('https://waze.com/ul');waze.searchParams.set(point?'ll':'q',target);waze.searchParams.set('navigate','yes');
 return {google:String(google),apple:String(apple),waze:String(waze)};
}
