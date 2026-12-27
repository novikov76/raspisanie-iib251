const CACHE = 'rasp-iib251-v15';
const ASSETS = ['./look.js?v=15','./palettes.js?v=15','./look.css','./settings.html','./settings.css','./settings.js?v=15','./','./design.css?v=12','./design.css?v=11', './index.html', './notes.html', './notes.js', './base.html', './base.js', './manifest.webmanifest', './icon-192.png', './icon-512.png', './data/rasp.html'];

self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(ASSETS)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(keys =>
    Promise.all(keys.filter(k => k.startsWith('rasp-iib251-') && k !== CACHE).map(k => caches.delete(k)))
  ).then(() => self.clients.claim()));
});

self.addEventListener('fetch', e => {
  if (e.request.method !== 'GET') return;
  const url = new URL(e.request.url);
  if(e.request.cache==='reload'||url.origin!==self.location.origin || url.pathname.includes('/data/')) return;
  const update=caches.open(CACHE).then(async cache=>{
    const response=await fetch(e.request);
    if(response.ok)await cache.put(e.request,response.clone());
    return response;
  });
  e.waitUntil(update.catch(()=>{}));
  e.respondWith(caches.match(e.request,{cacheName:CACHE,ignoreSearch:e.request.mode==='navigate'}).then(hit=>hit||update));
});
