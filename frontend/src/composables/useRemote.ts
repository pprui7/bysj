import { onBeforeUnmount, ref, shallowRef } from 'vue'
import { errorMessage } from '../api/http'

/** Only the latest request may update this view; navigation cancels pending reads. */
export function useRemote<T>(loader: (signal: AbortSignal) => Promise<T>) {
  const data = shallowRef<T | null>(null)
  const loading = ref(false)
  const error = ref('')
  let controller: AbortController | undefined
  let sequence = 0
  async function load() {
    controller?.abort()
    controller = new AbortController()
    const current = ++sequence
    loading.value = true
    error.value = ''
    data.value = null
    try {
      const result = await loader(controller.signal)
      if (current === sequence) data.value = result
    } catch (cause) {
      if (current === sequence && !controller.signal.aborted) error.value = errorMessage(cause)
    } finally {
      if (current === sequence) loading.value = false
    }
  }
  onBeforeUnmount(() => { sequence++; controller?.abort() })
  return { data, loading, error, load }
}
