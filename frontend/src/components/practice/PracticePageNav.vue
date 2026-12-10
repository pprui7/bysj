<script setup lang="ts">
import { computed, ref } from 'vue'

const props = defineProps<{ page: number; pageCount: number; inputId: string }>()
const emit = defineEmits<{ change: [page: number] }>()
const pageInput = ref('')
const pageNumbers = computed(() => {
  const start = Math.floor((props.page - 1) / 10) * 10 + 1
  return Array.from({ length: Math.min(10, props.pageCount - start + 1) }, (_, offset) => start + offset)
})

function jumpToPage() {
  const target = Number(pageInput.value)
  if (!Number.isInteger(target) || target < 1 || target > props.pageCount) return
  emit('change', target)
  pageInput.value = ''
}
</script>

<template>
  <nav v-if="pageCount > 1" class="answer-page-nav" aria-label="题目分页">
    <div class="answer-page-controls"><button type="button" class="button secondary" :disabled="page === 1" @click="emit('change', page - 1)">上一页</button><div class="answer-page-numbers"><button v-for="number in pageNumbers" :key="number" type="button" class="answer-page-number" :class="{ active: number === page }" :aria-label="`第 ${number} 页`" :aria-current="number === page ? 'page' : undefined" @click="emit('change', number)">{{ number }}</button></div><button type="button" class="button secondary" :disabled="page === pageCount" @click="emit('change', page + 1)">下一页</button></div>
    <form class="answer-page-jump" @submit.prevent="jumpToPage"><label :for="inputId">跳转到</label><input :id="inputId" v-model="pageInput" type="number" inputmode="numeric" min="1" :max="pageCount" step="1" required><span>页 / 共 {{ pageCount }} 页</span><button type="submit" class="button secondary">跳转</button></form>
  </nav>
</template>
