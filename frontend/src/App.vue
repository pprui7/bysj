<script setup lang="ts">
import { X, CheckCircle2, CircleAlert, LoaderCircle } from 'lucide-vue-next'
import { useNotifications } from './stores/notifications'
import { useSessionStore } from './stores/session'
const notifications = useNotifications()
const session = useSessionStore()
</script>

<template>
  <a class="skip-link" href="#main-content">跳转到主要内容</a>
  <RouterView />
  <div v-if="session.restoring && !session.initialized" class="boot-screen" role="status">
    <span class="brand-symbol">C<span>·</span></span>
    <LoaderCircle class="spin" :size="22" />
    <p>正在连接你的课程空间</p>
  </div>
  <Transition name="toast">
    <div v-if="notifications.message" class="toast-message" :class="notifications.tone" role="status">
      <CheckCircle2 v-if="notifications.tone === 'success'" :size="20" />
      <CircleAlert v-else :size="20" />
      <span>{{ notifications.message }}</span>
      <button class="icon-button" aria-label="关闭提示" @click="notifications.message = ''"><X :size="16" /></button>
    </div>
  </Transition>
</template>
