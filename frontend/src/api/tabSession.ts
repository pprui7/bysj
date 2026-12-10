const storageKey = 'bysj-tab-session-id'
let tabId = sessionStorage.getItem(storageKey)
if (window.opener && tabId) {
  sessionStorage.removeItem(storageKey)
  tabId = null
}
const instanceId = crypto.randomUUID()
const channel = typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel('bysj-tab-session-check')

channel?.addEventListener('message', event => {
  const message = event.data
  if (message?.type === 'probe' && message.id === tabId && message.instance !== instanceId) {
    channel?.postMessage({ type: 'present', id: tabId, nonce: message.nonce })
  }
})

export function currentTabSessionId() { return tabId }

export function ensureTabSessionId() {
  if (!tabId) {
    tabId = crypto.randomUUID()
    sessionStorage.setItem(storageKey, tabId)
  }
  return tabId
}

export function clearTabSessionId() {
  tabId = null
  sessionStorage.removeItem(storageKey)
}

// A duplicated tab may inherit sessionStorage. Only the original tab keeps
// the copied identifier, so the duplicate cannot rotate its refresh token.
export async function restoreTabSessionId() {
  if (!tabId || !channel) return tabId
  const candidate = tabId
  const nonce = crypto.randomUUID()
  const duplicate = await new Promise<boolean>(resolve => {
    let timer: ReturnType<typeof setTimeout>
    const onMessage = (event: MessageEvent) => {
      const message = event.data
      if (message?.type !== 'present' || message.id !== candidate || message.nonce !== nonce) return
      clearTimeout(timer)
      channel.removeEventListener('message', onMessage)
      resolve(true)
    }
    channel.addEventListener('message', onMessage)
    timer = setTimeout(() => {
      channel.removeEventListener('message', onMessage)
      resolve(false)
    }, 120)
    channel.postMessage({ type: 'probe', id: candidate, instance: instanceId, nonce })
  })
  if (duplicate && tabId === candidate) clearTabSessionId()
  return tabId
}
