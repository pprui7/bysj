<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRouter } from 'vue-router'
import { practiceApi } from '../../api/practice'
import { ApiError, errorMessage } from '../../api/http'
import { useRemote } from '../../composables/useRemote'
import { useNotifications } from '../../stores/notifications'
import { useSessionStore } from '../../stores/session'
import { choices, type Exercise, type PublishPractice } from '../../types/practice'
import { ChevronDown } from 'lucide-vue-next'
import PageNav from '../../components/practice/PageNav.vue'
import EmptyState from '../../components/EmptyState.vue'

const router = useRouter()
const notices = useNotifications()
const session = useSessionStore()
const accountVersion = session.getVersion()
const title = ref('')
const description = ref('')
const deadline = ref('')
const chapters = ref<number[]>([])
const selectedChapter = ref<number>()
const sectionFilter = ref<number | null>(null)
const page = ref(1)
const chapterQuestions = ref<Record<number, Exercise[]>>({})
const chosenIds = ref<Set<string>>(new Set())
const expandedIds = ref<Set<string>>(new Set())
const overrides = ref<Record<string, { exercise: Exercise; score: string }>>({})
const loadingChapter = ref(false)
const formError = ref('')
const publishing = ref(false)
const uncertain = ref(false)
const published = ref(false)
const mutation = new AbortController()
let active = true

const dirty = computed(() => !published.value && Boolean(title.value || description.value || chapters.value.length || deadline.value || chosenIds.value.size || Object.keys(overrides.value).length))
const availableChapters = useRemote(signal => practiceApi.chapters(signal))
const currentQuestions = computed(() => selectedChapter.value ? chapterQuestions.value[selectedChapter.value] || [] : [])
const sections = computed(() => {
  const unique = new Map<number, string>()
  for (const question of currentQuestions.value) {
    if (question.sectionId != null) unique.set(question.sectionId, question.sectionName || `节 ID ${question.sectionId}`)
  }
  return [...unique].sort((a, b) => a[0] - b[0]).map(([id, name]) => ({ id, name }))
})
const filteredQuestions = computed(() => sectionFilter.value === null
  ? currentQuestions.value
  : currentQuestions.value.filter(question => question.sectionId === sectionFilter.value))
const visibleQuestions = computed(() => filteredQuestions.value.slice((page.value - 1) * 10, page.value * 10))
const currentSelectedCount = computed(() => currentQuestions.value.filter(question => chosenIds.value.has(String(question.id))).length)
const filteredSelectedCount = computed(() => filteredQuestions.value.filter(question => chosenIds.value.has(String(question.id))).length)
const chapterFullySelected = computed(() => currentQuestions.value.length > 0 && currentSelectedCount.value === currentQuestions.value.length)
const sectionFullySelected = computed(() => filteredQuestions.value.length > 0 && filteredSelectedCount.value === filteredQuestions.value.length)
watch([selectedChapter, sectionFilter], () => { page.value = 1 })
void availableChapters.load()

async function toggleChapter(chapterNo: number) {
  if (loadingChapter.value) return
  if (chapters.value.includes(chapterNo)) {
    const next = new Set(chosenIds.value)
    for (const question of chapterQuestions.value[chapterNo] || []) {
      next.delete(String(question.id))
      delete overrides.value[String(question.id)]
    }
    chosenIds.value = next
    chapters.value = chapters.value.filter(chapter => chapter !== chapterNo)
    if (selectedChapter.value === chapterNo) selectedChapter.value = chapters.value[0]
    sectionFilter.value = null
    formError.value = ''
    return
  }
  if (chapters.value.length >= 100) { formError.value = '最多选择 100 个章节'; return }
  loadingChapter.value = true
  formError.value = ''
  try {
    const questions = await practiceApi.candidates(chapterNo, mutation.signal)
    if (!active) return
    if (!questions.length) throw new Error('本章没有可发布的题目')
    chapterQuestions.value = { ...chapterQuestions.value, [chapterNo]: questions }
    chapters.value = [...chapters.value, chapterNo].sort((a, b) => a - b)
    chosenIds.value = new Set([...chosenIds.value, ...questions.map(question => String(question.id))])
    selectedChapter.value = chapterNo
    sectionFilter.value = null
  } catch (cause) { if (active) formError.value = errorMessage(cause) }
  finally { loadingChapter.value = false }
}

function selectQuestions(questions: Exercise[], select: boolean) {
  const next = new Set(chosenIds.value)
  for (const question of questions) {
    const id = String(question.id)
    if (select) next.add(id)
    else { next.delete(id); delete overrides.value[id] }
  }
  chosenIds.value = next
}

function toggleQuestion(question: Exercise) {
  selectQuestions([question], !chosenIds.value.has(String(question.id)))
}

function toggleDetails(question: Exercise) {
  const next = new Set(expandedIds.value)
  const id = String(question.id)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  expandedIds.value = next
}

function customize(question: Exercise) {
  overrides.value[String(question.id)] = { exercise: question, score: '1' }
}

function payload(): PublishPractice {
  const selected = Object.values(chapterQuestions.value).flat()
    .filter(question => chosenIds.value.has(String(question.id)))
  if (!selected.length) throw new Error('请至少选择一道题目')
  if (!title.value.trim()) throw new Error('请填写练习标题')
  const chapterNos = [...new Set(selected.map(question => question.chapterNo))].sort((a, b) => a - b)
  const questionScores = Object.values(overrides.value).filter(item => chosenIds.value.has(String(item.exercise.id))).map(item => {
    const value = item.score.trim()
    if (!/^\d{1,8}(\.\d{1,2})?$/.test(value) || Number(value) < 0.01) throw new Error(`题库 ID ${item.exercise.id} 的分值须为 0.01–99999999.99，最多两位小数`)
    return { exerciseId: item.exercise.id, score: Number(value) }
  }).filter(item => item.score !== 1)
  let end: string | undefined
  if (deadline.value) {
    const date = new Date(deadline.value)
    if (!Number.isFinite(date.getTime()) || date.getTime() <= Date.now()) throw new Error('截止时间必须晚于当前时间')
    end = date.toISOString()
  }
  return { title: title.value.trim(), description: description.value.trim() || undefined,
    chapterNos, exerciseIds: selected.map(question => question.id), questionScores, deadline: end }
}

async function publish() {
  if (publishing.value || loadingChapter.value || uncertain.value) return
  formError.value = ''
  let body: PublishPractice
  try { body = payload() } catch (cause) { formError.value = errorMessage(cause); return }
  publishing.value = true
  try {
    const result = await practiceApi.publish(body, mutation.signal)
    if (!active) return
    published.value = true
    notices.show('练习已发布')
    await router.push(`/teacher/practices/${result.id}`)
  } catch (cause) {
    if (!active) return
    formError.value = errorMessage(cause)
    if (cause instanceof ApiError && (cause.status === 0 || cause.status === 408 || cause.status >= 500)) {
      uncertain.value = true
      formError.value += '。发布结果暂不确定，请先在练习列表确认是否已发布，避免重复发布。'
    }
  } finally { if (active) publishing.value = false }
}

onBeforeRouteLeave(() => !session.authenticated || session.getVersion() !== accountVersion || !session.isTeacher || !dirty.value || window.confirm('离开将丢失当前发布表单。确定离开吗？'))
function beforeUnload(event: BeforeUnloadEvent) { if (dirty.value) { event.preventDefault(); event.returnValue = '' } }
window.addEventListener('beforeunload', beforeUnload)
onBeforeUnmount(() => { active = false; mutation.abort(); window.removeEventListener('beforeunload', beforeUnload) })
</script>

<template>
  <div>
    <RouterLink class="back-link" to="/teacher/practices">← 返回练习管理</RouterLink>
    <div class="page-heading"><div><p class="eyebrow">TEACHER / NEW PRACTICE</p><h1>发布章节练习</h1><p>按章、节选择题目，默认每题 1 分。</p></div></div>
    <form class="publish-form" @submit.prevent="publish">
      <fieldset :disabled="publishing">
        <section class="panel practice-section form-grid">
          <label class="form-field"><span>练习标题 <b>*</b></span><input v-model="title" class="form-input" required maxlength="200" placeholder="例如：第一、二章巩固练习" /></label>
          <label class="form-field"><span>练习说明</span><textarea v-model="description" class="form-input" rows="3" maxlength="10000" placeholder="填写学习目标或作答要求（选填）"></textarea></label>
          <div class="form-two-columns"><div class="form-field"><span id="publish-chapters-label">选择章节 <b>*</b></span><div class="chapter-picker" role="group" aria-labelledby="publish-chapters-label"><p v-if="availableChapters.loading.value || loadingChapter" class="muted-copy" role="status">正在加载章节题目…</p><div v-if="availableChapters.error.value" class="chapter-picker-error" role="alert"><span>{{ availableChapters.error.value }}</span><button type="button" class="button secondary" @click="availableChapters.load">重试</button></div><p v-else-if="!availableChapters.loading.value && !availableChapters.data.value?.length" class="muted-copy">题库暂无可选章节。</p><div v-else class="chapter-choice-grid"><label v-for="chapter in availableChapters.data.value || []" :key="chapter" class="chapter-choice"><input type="checkbox" :checked="chapters.includes(chapter)" :disabled="loadingChapter" @change="toggleChapter(chapter)"><span>第 {{ chapter }} 章</span></label></div></div><small>勾选章节时默认全选该章题目，可在下方调整。</small></div><label class="form-field"><span>截止时间</span><input v-model="deadline" class="form-input" type="datetime-local" /><small>按当前设备时区填写；不填则不限时间。</small></label></div>
        </section>
        <section class="panel practice-section">
          <div class="practice-toolbar"><div><h2>题目与分值</h2><p class="muted-copy">已选择 {{ chosenIds.size }} 题。仅已勾选的题目会发布。</p></div></div>
          <template v-if="chapters.length">
            <div class="publish-selection-toolbar">
              <label class="inline-form" for="preview-chapter">章节<select id="preview-chapter" v-model.number="selectedChapter" class="form-input short-input" @change="sectionFilter = null"><option v-for="chapter in chapters" :key="chapter" :value="chapter">第 {{ chapter }} 章</option></select></label>
              <label class="inline-form" for="preview-section">节<select id="preview-section" v-model="sectionFilter" class="form-input"><option :value="null">全部节</option><option v-for="section in sections" :key="section.id" :value="section.id">{{ section.name }}</option></select></label>
              <span class="muted-copy">当前 {{ filteredSelectedCount }} / {{ filteredQuestions.length }} 题</span>
              <label class="check-label publish-select-all"><input type="checkbox" :checked="chapterFullySelected" :indeterminate="currentSelectedCount > 0 && !chapterFullySelected" @change="selectQuestions(currentQuestions, !chapterFullySelected)" /><span>全选本章</span></label>
              <label v-if="sectionFilter !== null" class="check-label publish-select-all"><input type="checkbox" :checked="sectionFullySelected" :indeterminate="filteredSelectedCount > 0 && !sectionFullySelected" @change="selectQuestions(filteredQuestions, !sectionFullySelected)" /><span>全选本节</span></label>
            </div>
            <div v-if="visibleQuestions.length" class="publish-question-list">
              <div v-for="question in visibleQuestions" :key="question.id" class="publish-question">
                <div class="publish-question-row">
                  <label class="check-label publish-question-check"><input type="checkbox" :checked="chosenIds.has(String(question.id))" @change="toggleQuestion(question)" /><span>发布</span></label>
                  <div class="publish-question-summary"><span class="eyebrow">{{ question.sectionName || (question.sectionId ? `节 ID ${question.sectionId}` : '未分节') }}</span><p class="preserve-text">{{ question.stem }}</p></div>
                  <template v-if="chosenIds.has(String(question.id))">
                    <label v-if="overrides[String(question.id)]" class="inline-form">分值<input v-model="overrides[String(question.id)].score" class="form-input short-input" inputmode="decimal" required /></label>
                    <button v-else type="button" class="button secondary" @click="customize(question)">设置分值</button>
                  </template>
                  <button type="button" class="publish-detail-toggle" :aria-expanded="expandedIds.has(String(question.id))" :aria-controls="`publish-details-${question.id}`" :title="expandedIds.has(String(question.id)) ? '收起题目明细' : '展开题目明细'" @click="toggleDetails(question)"><ChevronDown :size="18" /></button>
                </div>
                <div v-show="expandedIds.has(String(question.id))" :id="`publish-details-${question.id}`" class="publish-question-details">
                  <div v-for="choice in choices" :key="choice" class="publish-question-option"><span class="option-letter">{{ choice }}</span><span class="preserve-text">{{ question.options[choice] || '（选项为空）' }}</span></div>
                  <p class="publish-question-answer">正确答案：{{ question.answer || '暂无' }}</p>
                </div>
              </div>
            </div>
            <EmptyState v-else compact title="本节暂无题目" description="请选择其他节或章节。" />
            <PageNav :page="page" :size="10" :total="filteredQuestions.length" @change="page = $event" />
          </template>
          <p v-else class="info-banner">选择章节后可按节筛选并调整题目和分值。</p>
        </section>
        <p v-if="formError" class="error-banner" role="alert">{{ formError }}</p>
        <div v-if="uncertain" class="info-banner"><RouterLink to="/teacher/practices" target="_blank" rel="noopener" class="text-link">打开练习列表确认 ↗</RouterLink><button type="button" class="button secondary" @click="uncertain = false">已确认未发布，允许重试</button></div>
        <div class="form-actions"><p class="muted-copy">发布后，学生即可查看并提交一次作答。</p><button type="submit" class="button primary" :disabled="publishing || loadingChapter || uncertain">{{ publishing ? '正在发布…' : '发布练习' }}</button></div>
      </fieldset>
    </form>
  </div>
</template>
