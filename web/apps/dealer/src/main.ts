import { createApp } from 'vue'
import '@somtop/ui/src/tokens.css'
import '@somtop/ui/src/design.css'
import App from './App.vue'
createApp(App).mount('#app')

if (import.meta.env.PROD && 'serviceWorker' in navigator) {
  window.addEventListener('load', () => navigator.serviceWorker.register('/sw.js').catch(() => {}))
}
