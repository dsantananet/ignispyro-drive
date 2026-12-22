export function compact(s){return String(s??'').trim().replace(/\s+/gu,' ').slice(0,160)}
export function coord(raw){const m=compact(raw).match(/^([+-]?\d+(?:\.\d+)?)\s*,\s*([+-]?\d+(?:\.\d+)?)$/);if(!m)return null;const [lat,lon]=m.slice(1).map(Number);return Math.abs(lat)<=90&&Math.abs(lon)<=180?[lat,lon]:null}
