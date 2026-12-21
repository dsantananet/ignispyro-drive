import {suggestions} from './iberia.mjs';
import {compact} from './routes.mjs';
import {makeMap,mapPoint} from './map.mjs';
let map = null;
makeMap().then(value=>{map=value;if(value&&!document.getElementById('result').hidden)value.markers(document.getElementById('origin').value,document.getElementById('destination').value)}).catch(()=>{document.getElementById('map-status').textContent='Mapa temporariamente indisponível; o planeador continua disponível.'});
const $=id=>document.getElementById(id);
const form=$('route'),origin=$('origin'),dest=$('destination'),gps=$('gps-status'),res=$('result');
const options=suggestions().map(value=>{const el=document.createElement('option');el.value=value;return el});$('iberia-places').replaceChildren(...options);
const clear=()=>{res.hidden=true;dest.setCustomValidity('');gps.textContent=''};
for(const el of [origin,dest])el.addEventListener('input',clear);
document.querySelectorAll('[data-place]').forEach(x=>x.addEventListener('click',()=>{dest.value=x.dataset.place;clear();dest.focus()}));
form.addEventListener('submit',e=>{e.preventDefault();try{
 if(!mapPoint(dest.value))throw Error('Escolhe uma localidade da lista ou escreve coordenadas.');
 if(origin.value.trim()&&!mapPoint(origin.value))throw Error('Indica a partida por localidade ou coordenadas, ou deixa o campo vazio.');
 $('destination-label').textContent=compact(dest.value);$('origin-label').textContent=origin.value.trim()?'Partida: '+compact(origin.value):'';
 res.hidden=false;map?.markers(origin.value,dest.value);res.scrollIntoView({block:'nearest'});
 }catch(err){dest.setCustomValidity(err.message);dest.reportValidity()}});
$('loc').addEventListener('click',()=>{
 if(!navigator.geolocation){gps.textContent='GPS indisponível neste navegador. Podes escrever a partida.';return;}
 const button=$('loc');button.disabled=true;gps.textContent='A obter a localização…';
 navigator.geolocation.getCurrentPosition(p=>{clear();origin.value=p.coords.latitude.toFixed(5)+','+p.coords.longitude.toFixed(5);gps.textContent='Localização disponível neste dispositivo.';button.disabled=false},
 ()=>{gps.textContent='Não consegui obter a localização. Podes escrever a partida.';button.disabled=false},{timeout:8000,maximumAge:20000,enableHighAccuracy:false});
});
let prompt;
window.addEventListener('beforeinstallprompt',e=>{e.preventDefault();prompt=e;$('install').hidden=false});
$('install').addEventListener('click',async()=>{if(prompt){await prompt.prompt();prompt=null;$('install').hidden=true}});
if('serviceWorker' in navigator&&window.isSecureContext)navigator.serviceWorker.register('./sw.js').catch(()=>{});

