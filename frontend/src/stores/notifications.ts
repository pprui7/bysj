import { ref } from 'vue'
import { defineStore } from 'pinia'

export const useNotifications = defineStore('notifications', () => {
  const message = ref('')
  const tone = ref<'success' | 'error'>('success')
  let timer: ReturnType<typeof setTimeout> | undefined
  function show(text: string, type: 'success' | 'error' = 'success') {
    clearTimeout(timer)
    message.value = text
    tone.value = type
    timer = setTimeout(() => { message.value = '' }, 6000)
  }
  return { message, tone, show }
})
