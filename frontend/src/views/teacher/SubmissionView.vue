<script setup lang="ts">
import { ref } from 'vue'
import { useRoute } from 'vue-router'
import { practiceApi } from '../../api/practice'
import { useRemote } from '../../composables/useRemote'
import RequestState from '../../components/practice/RequestState.vue'
import ResultPanel from '../../components/practice/SubmissionResult.vue'
const route = useRoute()
const id = String(route.params.id)
const tab = ref<'summary' | 'review'>('summary')
const { data, loading, error, load } = useRemote(async signal => {
  const result = await practiceApi.submission(id, String(route.params.submissionId), signal)
  const practice = await practiceApi.detail(id, signal)
  return { result, practice }
})
void load()
</script>

<template>
  <div><RouterLink :to="{ path: `/teacher/practices/${id}`, query: { tab: 'rankings' } }" class="back-link">← 返回练习排名</RouterLink><RequestState :loading="loading" :error="error" @retry="load"><template v-if="data"><div class="page-heading"><div><p class="eyebrow">TEACHER / SUBMISSION</p><h1>{{ data.practice.title }}</h1><p>学生 ID {{ data.result.studentId }} · 提交编号 {{ data.result.submissionId }}</p></div></div><div class="practice-tabs" aria-label="学生练习结果"><button :class="{ active: tab === 'summary' }" :aria-pressed="tab === 'summary'" @click="tab = 'summary'">结果总览</button><button :class="{ active: tab === 'review' }" :aria-pressed="tab === 'review'" @click="tab = 'review'">做题详情</button></div><ResultPanel :result="data.result" :questions="data.practice.questions" :view="tab" teacher /></template></RequestState></div>
</template>
