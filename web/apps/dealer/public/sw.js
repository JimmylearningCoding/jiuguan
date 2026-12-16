/* STARRIVER dealer H5 service worker：静态缓存优先；API 永远走网络。 */
const CACHE = 'somtop-dealer-v2'
self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll(['/', '/index.html', '/manifest.webmanifest'])).then(() => self.skipWaiting()))
})
self.addEventListener('activate', (event) => {
  event.waitUntil(caches.keys().then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k)))).then(() => self.clients.claim()))
})
self.addEventListener('fetch', (event) => {
  const req = event.request
  const url = new URL(req.url)
  if (url.pathname.startsWith('/api/')) return
  if (req.method !== 'GET') return
  if (req.mode === 'navigate') {
    event.respondWith(fetch(req).catch(() => caches.match('/index.html')))
    return
  }
  event.respondWith(caches.match(req).then((cached) => cached || fetch(req).then((res) => {
    const copy = res.clone()
    caches.open(CACHE).then((cache) => cache.put(req, copy)).catch(() => {})
    return res
  }).catch(() => caches.match('/index.html'))))
})
