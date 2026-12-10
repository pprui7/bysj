import { createApp, watch } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import { roleHome, router } from './router'
import { useSessionStore } from './stores/session'
import { configureSession } from './api/http'
import './styles/main.css'
import './styles/practice.css'

const app = createApp(App)
app.use(createPinia())
const session = useSessionStore()
configureSession({ token: () => session.accessToken, version: session.getVersion, refresh: session.refresh, expired: session.clear })
watch(() => session.authenticated, authenticated => {
  if (!authenticated && router.currentRoute.value.meta.requiresAuth) {
    void router.replace({ name: 'login', query: { redirect: router.currentRoute.value.fullPath } })
  }
})
watch(() => session.user?.role, role => {
  const allowed = router.currentRoute.value.meta.roles
  if (role && allowed && !allowed.includes(role)) void router.replace(roleHome(role))
})
app.use(router)
app.mount('#app')
