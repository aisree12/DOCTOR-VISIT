const CACHE_NAME = 'doctor-appointment-pwa-v10';
const SHELL_ASSETS = ['/', '/index.html', '/manifest.webmanifest', '/config.js', '/icons/doctor-visit.svg'];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) => cache.addAll(SHELL_ASSETS))
  );
  self.skipWaiting();
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))
    )
  );
  self.clients.claim();
});

self.addEventListener('fetch', (event) => {
  const url = new URL(event.request.url);
  // Never cache or spoof API booking mutations; let client handle offline draft saving safely
  if (url.pathname.startsWith('/api/')) {
    event.respondWith(fetch(event.request));
    return;
  }
  // Always prefer the current network version for app shell pages; use cache only offline.
  event.respondWith(
    fetch(event.request, { cache: 'no-store' }).then((response) => {
      if (response && response.ok && event.request.method === 'GET') {
        const copy = response.clone();
        caches.open(CACHE_NAME).then((cache) => cache.put(event.request, copy));
      }
      return response;
    }).catch(() => caches.match(event.request))
  );
});
