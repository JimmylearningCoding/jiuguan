import { createApp } from 'vue'
import { createPinia } from 'pinia'
import '@somtop/ui/src/tokens.css'
import '@somtop/ui/src/design.css'
import App from './App.vue'

createApp(App).use(createPinia()).mount('#app')
