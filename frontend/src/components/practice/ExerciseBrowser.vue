<script setup lang="ts">
import { ref, watch } from 'vue'
import { practiceApi } from '../../api/practice'
import { useRemote } from '../../composables/useRemote'
import EmptyState from '../EmptyState.vue'
import PageNav from './PageNav.vue'
import RequestState from './RequestState.vue'
import QuestionCard from './QuestionCard.vue'
const chapterInput = ref('')
const chapter = ref<number | undefined>()
const idInput = ref('')
const selectedId = ref('')
const page = ref(1)
const filterError = ref('')
const { data, loading, error, load } = useRemote(signal => practiceApi.exercises({ page: page.value, size: 10, chapterNo: chapter.value, includeAnswer: true }, signal))
const detail = useRemote(signal => practiceApi.exercise(selectedId.value, true, signal))
watch(page, load, { immediate: true })
function filter() {
  filterError.value = ''
  const value = chapterInput.value.trim()
  if (value && (!/^\d+$/.test(value) || Number(value) < 1 || Number(value) > 2147483647)) { filterError.value = '章节编号必须是有效的正整数'; return }
  chapter.value = value ? Number(value) : undefined
  if (page.value === 1) void load()
  else page.value = 1
}
function findById() {
  filterError.value = ''
  const value = idInput.value.trim()
  if (!/^[1-9]\d*$/.test(value) || BigInt(value) > 9223372036854775807n) { filterError.value = '请输入有效的题库 ID'; return }
  selectedId.value = value
  void detail.load()
}
</script>

<template>
  <div>
    <div class="page-heading"><div><p class="eyebrow">TEACHER / QUESTION BANK</p><h1>题目管理</h1><p>按章节浏览题库，查看题目与参考答案。</p></div><RouterLink to="/teacher/practices/new" class="button secondary">去发布练习</RouterLink></div>
    <section class="panel practice-section">
      <div class="bank-filters">
        <form class="inline-form" @submit.prevent="filter"><label for="bank-chapter">章节编号</label><input id="bank-chapter" v-model="chapterInput" class="form-input short-input" inputmode="numeric" placeholder="全部章节" /><button class="button secondary" :disabled="loading">筛选</button></form>
        <form class="inline-form" @submit.prevent="findById"><label for="bank-id">题库 ID</label><input id="bank-id" v-model="idInput" class="form-input short-input" inputmode="numeric" placeholder="输入 ID" /><button class="button secondary" :disabled="detail.loading.value">查题</button></form>
        <span class="soft-badge">教师可见参考答案</span>
      </div>
      <p v-if="filterError" class="error-banner" role="alert">{{ filterError }}</p>
    </section>
    <section v-if="selectedId" class="bank-detail" aria-label="按 ID 查询结果"><div class="practice-toolbar"><h2>单题查询 · {{ selectedId }}</h2><button class="button secondary" @click="selectedId = ''">收起</button></div><RequestState :loading="detail.loading.value" :error="detail.error.value" @retry="detail.load"><QuestionCard v-if="detail.data.value" :question="detail.data.value" /></RequestState></section>
    <div class="practice-toolbar"><h2>{{ chapter ? `第 ${chapter} 章` : '全部题目' }}</h2><button class="text-button" :disabled="loading" @click="load">刷新题库</button></div>
    <RequestState :loading="loading" :error="error" @retry="load">
      <div v-if="data?.records.length" class="question-list"><QuestionCard v-for="question in data.records" :key="question.id" :question="question" /></div>
      <EmptyState v-else title="暂无题目" description="当前章节没有可显示的题目，可以切换章节或查看全部。" />
      <PageNav v-if="data" :page="data.current" :size="data.size" :total="data.total" @change="page = $event" />
    </RequestState>
  </div>
</template>
