import { createApp } from 'vue'
import '@somtop/ui/src/tokens.css'
import '@somtop/ui/src/design.css'
import App from './App.vue'
createApp(App).mount('#app')

if (import.meta.env.PROD && 'serviceWorker' in navigator) {
  let refreshed = false
  navigator.serviceWorker.addEventListener('controllerchange', () => {
    // A new worker has taken over (old cache-first releases had no update
    // path). Refresh once so the page uses the current HTML and hashed assets.
    if (refreshed) return
    refreshed = true
    window.location.reload()
  })
  window.addEventListener('load', () => navigator.serviceWorker.register('/sw.js').catch(() => {}))
}
