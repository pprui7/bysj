<script setup lang="ts">
import { LoaderCircle } from 'lucide-vue-next'
defineProps<{ loading: boolean; error: string }>()
defineEmits<{ retry: [] }>()
</script>

<template>
  <div v-if="loading" class="loading-state" role="status"><LoaderCircle class="spin" :size="24" /><p>正在加载…</p></div>
  <div v-else-if="error" class="content-error" role="alert"><p>{{ error }}</p><button type="button" class="button secondary" @click="$emit('retry')">重新加载</button></div>
  <slot v-else />
</template>
