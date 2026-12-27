import { createApp } from 'vue'
import { createPinia, setActivePinia } from 'pinia'

import App from './App.vue'
import { mdiIcons } from '@/plugins/mdiIcons'
import { router } from './router'
import { reloadOnPreloadError } from './router/reloadOnPreloadError'
import { buefy } from '@/plugins/buefy'
import { useAuthStore } from '@/stores/auth'

import 'buefy/dist/css/buefy.css'
import '@/assets/theme.css'
import '@/assets/styles.css'

const app = createApp(App)
const pinia = createPinia()
app.use(pinia)
app.use(buefy)
app.use(mdiIcons)
reloadOnPreloadError(router)

setActivePinia(pinia)
const auth = useAuthStore()

auth.restoreSession().finally(() => {
  app.use(router)
  app.mount('#app')
})
