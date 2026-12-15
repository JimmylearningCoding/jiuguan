const CACHE = 'somtop-customer-v2'
const SHELL = ['/index.html', '/manifest.webmanifest']

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE)
      .then((cache) => cache.addAll(SHELL))
      .then(() => self.skipWaiting())
  )
})

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then(async (keys) => {
        const hadLegacyCache = keys.includes('somtop-customer-v1')
        await Promise.all(keys.filter((key) => key !== CACHE).map((key) => caches.delete(key)))
        await self.clients.claim()
        // Users still controlled by the old cache-first worker need one
        // navigation to pick up the network-first shell. Newer pages handle
        // updates through the controllerchange listener in main.ts.
        if (hadLegacyCache) {
          const clients = await self.clients.matchAll({ type: 'window', includeUncontrolled: true })
          await Promise.all(clients.map((client) => client.navigate(client.url).catch(() => {})))
        }
      })
  )
})

self.addEventListener('fetch', (event) => {
  const req = event.request
  const url = new URL(req.url)
  if (url.origin !== self.location.origin) return
  if (req.method !== 'GET') return
  if (url.pathname.startsWith('/api/')) return
  if (url.pathname === '/sw.js') return

  // HTML must always be fetched from the network. Cache-first HTML is what
  // kept old customer bundles alive after deployments; hashed assets remain
  // cache-first below.
  if (req.mode === 'navigate' || url.pathname === '/' || url.pathname === '/index.html') {
    event.respondWith(
      fetch(req, { cache: 'no-store' })
        .then((res) => {
          if (res && res.ok) {
            const copy = res.clone()
            caches.open(CACHE).then((cache) => cache.put('/index.html', copy)).catch(() => {})
          }
          return res
        })
        .catch(() => caches.match('/index.html'))
    )
    return
  }

  event.respondWith(
    caches.match(req).then((cached) => cached || fetch(req).then((res) => {
      if (res && res.ok) {
        const copy = res.clone()
        caches.open(CACHE).then((cache) => cache.put(req, copy)).catch(() => {})
      }
      return res
    }).catch(() => caches.match('/index.html')))
  )
})
