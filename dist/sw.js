const NAME='ignis-drive-shell-v28-account-avatar-sync';
const ASSETS=['./','./index.html','./drive.css','./vendor/leaflet.css','./vendor/leaflet.js','./drive.mjs','./free-gps.mjs','./fire-satellite.mjs','./fire-official.mjs','./community.mjs','./map.mjs','./routes.mjs','./routing.mjs','./routing-ui.mjs','./traffic-map.mjs','./incident-icons.mjs','./favourites.mjs','./favorites-merge.mjs','./google-favorites-web.mjs','./google-favorites-panel.mjs','./account-avatars.mjs','./place-search.mjs','./local-pois.mjs','./local-poi-store.mjs','./feedback.mjs','./iberia.mjs','./data/geo-iberia.mjs','./manifest.webmanifest','./ignispyro-logo.webp','./icon.svg','./icon-drive-192.png','./icon-drive-512.png','./apple-touch-icon.png'];
self.addEventListener('install',e=>e.waitUntil(caches.open(NAME).then(c=>c.addAll(ASSETS))));
self.addEventListener('activate',e=>e.waitUntil(caches.keys().then(keys=>Promise.all(keys.filter(k=>k.startsWith('ignis-drive-shell-')&&k!==NAME).map(k=>caches.delete(k)))).then(()=>self.clients.claim())));
self.addEventListener('fetch',e=>{
 const u=new URL(e.request.url),scope=new URL(self.registration.scope);
 if(e.request.method!=='GET'||u.origin!==scope.origin||u.search||!ASSETS.some(x=>new URL(x,scope).pathname===u.pathname))return;
 e.respondWith(fetch(e.request).catch(()=>caches.match(e.request).then(r=>r||Response.error())));
});

self.addEventListener('message',e=>{if(e.data?.type==='IGNIS_UPDATE')e.waitUntil(self.skipWaiting());});
