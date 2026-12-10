<script setup lang="ts">
import { ArrowLeft, Compass } from 'lucide-vue-next'
defineProps<{ status: number }>()
</script>

<template>
  <main id="main-content" class="status-page"><span class="brand-symbol">C<span>·</span></span><Compass :size="58" :stroke-width="1" /><span class="status-code">{{ status }}</span><h1>{{ status === 403 ? '这个空间暂未向你开放' : '这条路径，暂时没有抵达的地方' }}</h1><p>{{ status === 403 ? '当前账号没有访问权限。如果需要教学管理权限，请联系课程管理员。' : '页面可能已调整位置，让我们回到课程空间，继续探索。' }}</p><RouterLink to="/" class="button primary"><ArrowLeft :size="17" />回到课程空间</RouterLink></main>
</template>
