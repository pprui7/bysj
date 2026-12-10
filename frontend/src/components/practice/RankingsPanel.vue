<script setup lang="ts">
import { ref, watch } from 'vue'
import { practiceApi } from '../../api/practice'
import type { Id } from '../../types/practice'
import { useRemote } from '../../composables/useRemote'
import EmptyState from '../EmptyState.vue'
import PageNav from './PageNav.vue'
import RequestState from './RequestState.vue'
const props = defineProps<{ practiceId: Id; showDetails?: boolean }>()
const page = ref(1)
const { data, loading, error, load } = useRemote(signal => practiceApi.rankings(props.practiceId, page.value, signal))
watch(page, load, { immediate: true })
</script>

<template>
  <section class="panel practice-section">
    <div class="practice-toolbar"><div><h2>练习排名</h2><p class="muted-copy">同分并列，未提交的同学并列排在最后。</p></div><button class="button secondary" :disabled="loading" @click="load">刷新</button></div>
    <RequestState :loading="loading" :error="error" @retry="load">
      <div v-if="data?.records.length" class="table-scroll"><table class="practice-table"><thead><tr><th>排名</th><th>姓名</th><th>得分</th><th v-if="showDetails">详情</th></tr></thead><tbody><tr v-for="(row, index) in data.records" :key="index" :class="{ 'my-ranking': row.isMe, 'ranking-unsubmitted': row.score == null }"><td><strong>{{ row.rank }}</strong></td><td>{{ row.displayName }} <span v-if="row.isMe" class="soft-badge">我</span></td><td>{{ row.score == null ? '未提交' : row.score }}</td><td v-if="showDetails"><RouterLink v-if="row.submissionId != null" class="text-link" :to="`/teacher/practices/${practiceId}/submissions/${row.submissionId}`">查看详情</RouterLink><span v-else class="muted-copy">暂无详情</span></td></tr></tbody></table></div>
      <EmptyState v-else compact title="暂无排名" description="当前没有学生账号。" />
      <PageNav v-if="data" :page="data.current" :size="data.size" :total="data.total" @change="page = $event" />
    </RequestState>
  </section>
</template>
