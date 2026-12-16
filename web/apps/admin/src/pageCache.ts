// Lightweight session cache for admin pages. Values are kept only in browser
// memory so a page reload/logout cannot reuse another user's data.
const cache = new Map<string, unknown>()

export function cacheKey(base: string): string {
  const storeId = sessionStorage.getItem('somtop.storeId') || '0'
  return `${base}:${storeId}`
}

export function getPageCache<T>(key: string): T | undefined {
  return cache.get(key) as T | undefined
}

export function setPageCache<T>(key: string, value: T): void {
  cache.set(key, value)
}

export function clearPageCache(): void {
  cache.clear()
}
