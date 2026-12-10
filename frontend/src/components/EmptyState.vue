<script setup lang="ts">
import { Sprout } from 'lucide-vue-next'
defineProps<{ title: string; description: string; compact?: boolean }>()
</script>

<template>
  <div class="empty-state" :class="{ compact }">
    <div class="empty-illustration" aria-hidden="true"><span></span><Sprout :size="38" :stroke-width="1.2" /><i></i></div>
    <h3>{{ title }}</h3>
    <p>{{ description }}</p>
    <slot />
  </div>
</template>
