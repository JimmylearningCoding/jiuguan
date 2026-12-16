// Session-scoped QR image cache. Keys include store/room/env so a store switch or
// QR environment change never reuses another image.
const cache = new Map<string, Blob>()
const MAX_ENTRIES = 300

export function getQrBlob(key: string): Blob | undefined {
  return cache.get(key)
}

export function setQrBlob(key: string, blob: Blob): void {
  if (cache.has(key)) cache.delete(key)
  cache.set(key, blob)
  while (cache.size > MAX_ENTRIES) {
    const oldest = cache.keys().next().value
    if (!oldest) break
    cache.delete(oldest)
  }
}

export function clearQrCache(): void {
  cache.clear()
}
