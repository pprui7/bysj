<script setup lang="ts">
defineProps<{ page: number; size: number; total: number; loading?: boolean }>()
defineEmits<{ change: [page: number] }>()
</script>

<template>
  <nav class="pagination" aria-label="分页">
    <span>共 {{ total }} 条</span>
    <div>
      <button type="button" class="button secondary" :disabled="loading || page <= 1" @click="$emit('change', page - 1)">上一页</button>
      <span>{{ page }} / {{ Math.max(1, Math.ceil(total / size)) }}</span>
      <button type="button" class="button secondary" :disabled="loading || page * size >= total" @click="$emit('change', page + 1)">下一页</button>
    </div>
  </nav>
</template>
