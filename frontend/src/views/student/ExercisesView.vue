<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ChevronDown } from 'lucide-vue-next'
import { practiceApi } from '../../api/practice'
import { errorMessage } from '../../api/http'
import { useRemote } from '../../composables/useRemote'
import { choices, type Exercise } from '../../types/practice'
import EmptyState from '../../components/EmptyState.vue'
import PageNav from '../../components/practice/PageNav.vue'
import PracticeList from '../../components/practice/PracticeList.vue'

const router = useRouter()
const availableChapters = useRemote(signal => practiceApi.chapters(signal))
const title = ref('')
const chapters = ref<number[]>([])
const selectedChapter = ref<number>()
const sectionFilter = ref<number | null>(null)
const page = ref(1)
const chapterQuestions = ref<Record<number, Exercise[]>>({})
const chosenIds = ref<Set<string>>(new Set())
const expandedIds = ref<Set<string>>(new Set())
const loadingChapter = ref(false)
const creating = ref(false)
const createError = ref('')
const mutation = new AbortController()
let active = true

const currentQuestions = computed(() => selectedChapter.value ? chapterQuestions.value[selectedChapter.value] || [] : [])
const sections = computed(() => {
  const unique = new Map<number, string>()
  for (const question of currentQuestions.value) {
    if (question.sectionId != null) unique.set(question.sectionId, question.sectionName || '节 ID ' + question.sectionId)
  }
  return [...unique].sort((a, b) => a[0] - b[0]).map(([id, name]) => ({ id, name }))
})
const filteredQuestions = computed(() => sectionFilter.value === null ? currentQuestions.value : currentQuestions.value.filter(question => question.sectionId === sectionFilter.value))
const visibleQuestions = computed(() => filteredQuestions.value.slice((page.value - 1) * 10, page.value * 10))
const currentSelectedCount = computed(() => currentQuestions.value.filter(question => chosenIds.value.has(String(question.id))).length)
const filteredSelectedCount = computed(() => filteredQuestions.value.filter(question => chosenIds.value.has(String(question.id))).length)
const chapterFullySelected = computed(() => currentQuestions.value.length > 0 && currentSelectedCount.value === currentQuestions.value.length)
const sectionFullySelected = computed(() => filteredQuestions.value.length > 0 && filteredSelectedCount.value === filteredQuestions.value.length)
watch([selectedChapter, sectionFilter], () => { page.value = 1 })
void availableChapters.load()

async function toggleChapter(chapterNo: number) {
  if (loadingChapter.value || creating.value) return
  if (chapters.value.includes(chapterNo)) {
    const next = new Set(chosenIds.value)
    for (const question of chapterQuestions.value[chapterNo] || []) next.delete(String(question.id))
    chosenIds.value = next
    chapters.value = chapters.value.filter(chapter => chapter !== chapterNo)
    if (selectedChapter.value === chapterNo) selectedChapter.value = chapters.value[0]
    sectionFilter.value = null
    createError.value = ''
    return
  }
  if (chapters.value.length >= 100) { createError.value = '最多选择 100 个章节'; return }
  loadingChapter.value = true
  createError.value = ''
  try {
    const questions = await practiceApi.candidates(chapterNo, mutation.signal)
    if (!active) return
    if (!questions.length) throw new Error('本章没有可选题目')
    chapterQuestions.value = { ...chapterQuestions.value, [chapterNo]: questions }
    chapters.value = [...chapters.value, chapterNo].sort((a, b) => a - b)
    chosenIds.value = new Set([...chosenIds.value, ...questions.map(question => String(question.id))])
    selectedChapter.value = chapterNo
    sectionFilter.value = null
  } catch (cause) { if (active) createError.value = errorMessage(cause) }
  finally { loadingChapter.value = false }
}

function selectQuestions(questions: Exercise[], select: boolean) {
  const next = new Set(chosenIds.value)
  for (const question of questions) {
    if (select) next.add(String(question.id))
    else next.delete(String(question.id))
  }
  chosenIds.value = next
}

function toggleDetails(question: Exercise) {
  const next = new Set(expandedIds.value)
  const id = String(question.id)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  expandedIds.value = next
}

async function createPractice() {
  if (creating.value || loadingChapter.value) return
  createError.value = ''
  if (!title.value.trim()) { createError.value = '请输入练习题目'; return }
  const selected = Object.values(chapterQuestions.value).flat().filter(question => chosenIds.value.has(String(question.id)))
  if (!selected.length) { createError.value = '请至少选择一道题目'; return }
  creating.value = true
  try {
    const result = await practiceApi.createSelfStudy({
      title: title.value.trim(),
      chapterNos: [...new Set(selected.map(question => question.chapterNo))].sort((a, b) => a - b),
      exerciseIds: selected.map(question => question.id),
    }, mutation.signal)
    if (active) await router.push('/student/practices/' + result.id)
  } catch (cause) { if (active) createError.value = errorMessage(cause) }
  finally { if (active) creating.value = false }
}

onBeforeUnmount(() => { active = false; mutation.abort() })
</script>

<template>
  <div>
    <div class="page-heading"><div><p class="eyebrow">STUDENT / SELF STUDY</p><h1>题库自学</h1></div><RouterLink class="button secondary" to="/student/practices">返回章节练习</RouterLink></div>
    <form class="publish-form panel practice-section self-study-create" @submit.prevent="createPractice">
      <fieldset :disabled="creating">
        <div class="practice-toolbar"><h2>生成练习</h2></div>
        <section class="self-study-chapter-section">
          <div class="form-field"><span id="self-study-chapters-label">选择章节</span><div class="chapter-picker" role="group" aria-labelledby="self-study-chapters-label">
            <p v-if="availableChapters.loading.value || loadingChapter" class="muted-copy" role="status">正在加载章节题目…</p>
            <div v-if="availableChapters.error.value" class="chapter-picker-error" role="alert"><span>{{ availableChapters.error.value }}</span><button type="button" class="button secondary" @click="availableChapters.load">重试</button></div>
            <p v-else-if="!availableChapters.loading.value && !availableChapters.data.value?.length" class="muted-copy">题库暂无可选章节。</p>
            <div v-else class="chapter-choice-grid"><label v-for="chapter in availableChapters.data.value || []" :key="chapter" class="chapter-choice"><input type="checkbox" :checked="chapters.includes(chapter)" :disabled="loadingChapter" @change="toggleChapter(chapter)"><span>第 {{ chapter }} 章</span></label></div>
          </div></div>
        </section>
        <section class="self-study-question-section">
          <div class="practice-toolbar"><h2>选择题目</h2></div>
          <label class="form-field"><span>练习题目</span><input v-model="title" class="form-input" type="text" required maxlength="200" placeholder="例如：第八章自测" /></label>
          <template v-if="chapters.length">
            <div class="publish-selection-toolbar">
              <label class="inline-form" for="self-preview-chapter">章节<select id="self-preview-chapter" v-model.number="selectedChapter" class="form-input short-input" @change="sectionFilter = null"><option v-for="chapter in chapters" :key="chapter" :value="chapter">第 {{ chapter }} 章</option></select></label>
              <label class="inline-form" for="self-preview-section">节<select id="self-preview-section" v-model="sectionFilter" class="form-input"><option :value="null">全部节</option><option v-for="section in sections" :key="section.id" :value="section.id">{{ section.name }}</option></select></label>
              <span class="muted-copy">已选 {{ chosenIds.size }} 题</span>
              <label class="check-label publish-select-all"><input type="checkbox" :checked="chapterFullySelected" :indeterminate="currentSelectedCount > 0 && !chapterFullySelected" @change="selectQuestions(currentQuestions, !chapterFullySelected)" /><span>全选本章</span></label>
              <label v-if="sectionFilter !== null" class="check-label publish-select-all"><input type="checkbox" :checked="sectionFullySelected" :indeterminate="filteredSelectedCount > 0 && !sectionFullySelected" @change="selectQuestions(filteredQuestions, !sectionFullySelected)" /><span>全选本节</span></label>
            </div>
            <div v-if="visibleQuestions.length" class="publish-question-list">
              <div v-for="question in visibleQuestions" :key="question.id" class="publish-question">
                <div class="publish-question-row">
                  <label class="check-label publish-question-check"><input type="checkbox" :checked="chosenIds.has(String(question.id))" @change="selectQuestions([question], !chosenIds.has(String(question.id)))" /><span>选入</span></label>
                  <div class="publish-question-summary"><span class="eyebrow">{{ question.sectionName || (question.sectionId ? '节 ID ' + question.sectionId : '未分节') }}</span><p class="preserve-text">{{ question.stem }}</p></div>
                  <button type="button" class="publish-detail-toggle" :aria-expanded="expandedIds.has(String(question.id))" :aria-controls="'self-details-' + question.id" :title="expandedIds.has(String(question.id)) ? '收起题目明细' : '展开题目明细'" @click="toggleDetails(question)"><ChevronDown :size="18" /></button>
                </div>
                <div v-show="expandedIds.has(String(question.id))" :id="'self-details-' + question.id" class="publish-question-details">
                  <div v-for="choice in choices" :key="choice" class="publish-question-option"><span class="option-letter">{{ choice }}</span><span class="preserve-text">{{ question.options[choice] || '（选项为空）' }}</span></div>
                </div>
              </div>
            </div>
            <EmptyState v-else compact title="本节暂无题目" description="请选择其他节或章节。" />
            <PageNav :page="page" :size="10" :total="filteredQuestions.length" @change="page = $event" />
          </template>
          <p v-if="createError" class="error-banner" role="alert">{{ createError }}</p>
          <div class="form-actions"><button type="submit" class="button primary" :disabled="creating || loadingChapter || !title.trim() || !chosenIds.size">{{ creating ? '正在生成…' : '生成练习' }}</button></div>
        </section>
      </fieldset>
    </form>
    <PracticeList self-study />
  </div>
</template>
