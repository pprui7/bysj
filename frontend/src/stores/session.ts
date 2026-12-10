import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { authApi, validateTokens } from '../api/auth'
import { ApiError, errorMessage } from '../api/http'
import type { User } from '../types'
import { clearTabSessionId, currentTabSessionId, ensureTabSessionId, restoreTabSessionId } from '../api/tabSession'

let queue: Promise<unknown> = Promise.resolve()
function withAuthLock(action: () => Promise<void>): Promise<void> {
  const pending = queue.then(async () => {
    if (navigator.locks) await navigator.locks.request(`bysj-auth-session-${currentTabSessionId() || 'new'}`, action)
    else await action()
  })
  queue = pending.catch(() => undefined)
  return pending
}

export const useSessionStore = defineStore('session', () => {
  const accessToken = ref<string | null>(null)
  const user = ref<User | null>(null)
  const initialized = ref(false)
  const restoring = ref(false)
  const restoreError = ref('')
  const busy = ref(false)
  const authenticated = computed(() => Boolean(user.value && accessToken.value))
  const isTeacher = computed(() => user.value?.role === 'TEACHER')
  const displayName = computed(() => user.value?.realName || user.value?.username || '同学')
  let generation = 0
  let refreshPromise: Promise<void> | null = null
  let initializePromise: Promise<void> | null = null

  function clear() {
    generation++
    accessToken.value = null
    user.value = null
  }

  function getVersion() { return generation }

  async function install(token: string, version: number) {
    const profile = await authApi.info(token)
    if (version !== generation) throw new ApiError('登录状态已变化，请重试', 409)
    accessToken.value = token
    user.value = profile
    restoreError.value = ''
  }

  async function refreshUnlocked(version: number) {
    if (version !== generation) throw new ApiError('登录状态已变化，请重试', 409)
    const token = validateTokens(await authApi.refresh())
    await install(token, version)
  }

  function refresh(): Promise<void> {
    if (refreshPromise) return refreshPromise
    const version = generation
    refreshPromise = withAuthLock(() => refreshUnlocked(version)).catch(error => {
      if (error instanceof ApiError && error.status === 401 && version === generation) { clear(); clearTabSessionId() }
      throw error
    }).finally(() => { refreshPromise = null })
    return refreshPromise
  }

  function initialize(force = false): Promise<void> {
    if (initializePromise) return initializePromise
    if (initialized.value && !force) return Promise.resolve()
    restoring.value = true
    restoreError.value = ''
    initializePromise = restoreTabSessionId().then(id => id ? refresh() : undefined).catch(error => {
      if (!(error instanceof ApiError && error.status === 401)) restoreError.value = errorMessage(error)
    }).finally(() => {
      initialized.value = true
      restoring.value = false
      initializePromise = null
    })
    return initializePromise
  }

  async function login(username: string, password: string) {
    if (busy.value) return
    busy.value = true
    try {
      ensureTabSessionId()
      await withAuthLock(async () => {
        clear()
        const version = generation
        const token = validateTokens(await authApi.login(username, password))
        await install(token, version)
        initialized.value = true
      })
    } finally { busy.value = false }
  }

  async function logout() {
    if (busy.value) return
    busy.value = true
    try {
      await withAuthLock(async () => {
        try {
          if (!accessToken.value) await refreshUnlocked(generation)
          try { await authApi.logout(accessToken.value!) }
          catch (error) {
            if (!(error instanceof ApiError) || error.status !== 401) throw error
            await refreshUnlocked(generation)
            await authApi.logout(accessToken.value!)
          }
        } catch (error) {
          // An invalid refresh means the session has already ended.
          if (!(error instanceof ApiError) || error.status !== 401) throw error
        }
        clear()
        clearTabSessionId()
      })
    } finally { busy.value = false }
  }

  async function reloadProfile() {
    if (!accessToken.value) return refresh()
    const version = generation
    try { await install(accessToken.value, version) }
    catch (error) {
      if (error instanceof ApiError && error.status === 401) await refresh()
      else throw error
    }
  }

  return { accessToken, user, initialized, restoring, restoreError, busy, authenticated,
    isTeacher, displayName, getVersion, clear, initialize, login, logout, refresh, reloadProfile }
})
