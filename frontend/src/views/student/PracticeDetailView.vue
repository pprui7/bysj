<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute } from 'vue-router'
import { practiceApi } from '../../api/practice'
import { ApiError, errorMessage } from '../../api/http'
import { useRemote } from '../../composables/useRemote'
import { useSessionStore } from '../../stores/session'
import type { Choice, SubmissionResult } from '../../types/practice'
import { hasExpired } from '../../utils/practice'
import PracticeHeader from '../../components/practice/PracticeHeader.vue'
import RequestState from '../../components/practice/RequestState.vue'
import QuestionCard from '../../components/practice/QuestionCard.vue'
import PracticePageNav from '../../components/practice/PracticePageNav.vue'
import ResultPanel from '../../components/practice/SubmissionResult.vue'
import RankingsPanel from '../../components/practice/RankingsPanel.vue'

const route = useRoute()
const session = useSessionStore()
const accountVersion = session.getVersion()
const id = String(route.params.id)
const { data: practice, loading, error, load } = useRemote(signal => practiceApi.detail(id, signal))
const resultRequest = useRemote(signal => practiceApi.mine(id, signal))
const result = ref<SubmissionResult | null>(null)
const answers = ref<Record<string, Choice | null>>({})
const page = ref(1)
const activeQuestion = ref(0)
const pageSize = 5
const questionList = ref<HTMLElement | null>(null)
const tab = ref<'questions' | 'review' | 'rankings'>('questions')
const submitting = ref(false)
const checking = ref(false)
const confirmSubmit = ref(false)
const confirmationDialog = ref<HTMLDialogElement | null>(null)
const submitError = ref('')
const uncertain = ref(false)
const now = ref(Date.now())
const timer = window.setInterval(() => { now.value = Date.now() }, 1000)
const mutation = new AbortController()
let active = true
const expired = computed(() => practice.value?.practiceType === 1 && hasExpired(practice.value.deadline, now.value))
const completed = computed(() => Boolean(result.value || practice.value?.submitted))
const answered = computed(() => Object.values(answers.value).filter(Boolean).length)
const dirty = computed(() => answered.value > 0 && !completed.value)
const blocked = computed(() => submitting.value || checking.value || uncertain.value || completed.value || expired.value)
const pageCount = computed(() => Math.max(1, Math.ceil((practice.value?.questions.length ?? 0) / pageSize)))
const visibleQuestions = computed(() => (practice.value?.questions ?? []).slice((page.value - 1) * pageSize, page.value * pageSize).map((question, offset) => ({ question, index: (page.value - 1) * pageSize + offset })))

watch(practice, value => { if (value?.submitted) void resultRequest.load() })
watch(resultRequest.data, value => { if (value) result.value = value })
void load()

function changePage(target: number) {
  if (target < 1 || target > pageCount.value) return
  page.value = target
  activeQuestion.value = (target - 1) * pageSize
  void nextTick(() => questionList.value?.scrollIntoView({ behavior: 'smooth', block: 'start' }))
}

async function goToQuestion(index: number) {
  activeQuestion.value = index
  page.value = Math.floor(index / pageSize) + 1
  await nextTick()
  document.getElementById(`practice-question-${index}`)?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

function openConfirmation() {
  if (blocked.value || !practice.value || !confirmationDialog.value) return
  confirmationDialog.value.showModal()
  confirmSubmit.value = true
}

function closeConfirmation() {
  confirmationDialog.value?.close()
  confirmSubmit.value = false
}

async function checkSavedResult() {
  if (checking.value) return
  checking.value = true
  try {
    const saved = await practiceApi.mine(id, mutation.signal)
    if (!active) return
    result.value = saved
    uncertain.value = false
    submitError.value = '已查询到提交结果，本次练习不能再次提交。'
  } catch (cause) {
    if (!active) return
    if (cause instanceof ApiError && cause.status === 404) {
      uncertain.value = false
      submitError.value = '尚未查询到提交记录，已保留当前选择。请稍后再提交。'
    } else {
      uncertain.value = true
      submitError.value = `暂时无法确认提交结果：${errorMessage(cause)}。请先查询结果，避免重复提交。`
    }
  } finally { if (active) checking.value = false }
}

async function submit() {
  if (blocked.value || !practice.value) return
  submitting.value = true
  closeConfirmation()
  submitError.value = ''
  try {
    const saved = await practiceApi.submit(id, practice.value.questions.map(question => ({
      practiceQuestionId: question.practiceQuestionId, answer: answers.value[String(question.practiceQuestionId)] || null,
    })), mutation.signal)
    if (!active) return
    result.value = saved
    window.scrollTo({ top: 0, behavior: 'smooth' })
  } catch (cause) {
    if (!active) return
    submitError.value = errorMessage(cause)
    if (cause instanceof ApiError && (cause.status === 0 || cause.status === 408 || cause.status === 409 || cause.status >= 500)) {
      const message = submitError.value
      uncertain.value = true
      await checkSavedResult()
      if (active) submitError.value = `${message}。${submitError.value}`
    }
  } finally { if (active) submitting.value = false }
}

onBeforeRouteLeave(() => {
  if (!session.authenticated || session.getVersion() !== accountVersion || session.isTeacher) return true
  if (submitting.value || checking.value) return window.confirm('正在确认提交结果，离开后可重新进入查看。确定离开吗？')
  if (dirty.value) return window.confirm('当前作答尚未提交，离开会丢失选择。确定离开吗？')
})
function beforeUnload(event: BeforeUnloadEvent) { if (dirty.value || submitting.value) { event.preventDefault(); event.returnValue = '' } }
window.addEventListener('beforeunload', beforeUnload)
onBeforeUnmount(() => { active = false; mutation.abort(); window.clearInterval(timer); window.removeEventListener('beforeunload', beforeUnload) })
</script>

<template>
  <div>
    <RouterLink :to="practice?.practiceType === 0 ? '/student/exercises' : '/student/practices'" class="back-link">← 返回{{ practice?.practiceType === 0 ? '题库自学' : '章节练习' }}</RouterLink>
    <RequestState :loading="loading" :error="error" @retry="load">
      <template v-if="practice">
        <PracticeHeader :practice="practice" />
        <div class="practice-tabs" aria-label="练习内容"><button :class="{ active: tab === 'questions' }" :aria-pressed="tab === 'questions'" @click="tab = 'questions'">{{ completed ? '我的结果' : '题目与作答' }}</button><button v-if="completed" :class="{ active: tab === 'review' }" :aria-pressed="tab === 'review'" @click="tab = 'review'">逐题回顾</button><button v-if="practice.practiceType === 1" :class="{ active: tab === 'rankings' }" :aria-pressed="tab === 'rankings'" @click="tab = 'rankings'">练习排名</button></div>
        <RankingsPanel v-if="practice.practiceType === 1 && tab === 'rankings'" :practice-id="practice.id" />
        <div v-else>
          <p v-if="submitError" class="info-banner" role="alert">{{ submitError }}</p>
          <ResultPanel v-if="result" :result="result" :questions="practice.questions" :view="tab === 'review' ? 'review' : 'summary'" />
          <RequestState v-else-if="practice.submitted" :loading="resultRequest.loading.value" :error="resultRequest.error.value" @retry="resultRequest.load" />
          <template v-else>
            <p v-if="expired" class="info-banner">练习已截止，可浏览题目，不能提交作答。</p>
            <p v-else class="info-banner">每份练习只能提交一次，未答题计 0 分。作答暂存在当前页面，刷新或离开后不会保留。</p>
            <div class="practice-answer-layout">
              <aside class="answer-status" aria-label="答题情况">
                <div class="answer-status-heading"><h2>答题情况</h2><span>已答 {{ answered }} / {{ practice.questions.length }}</span></div>
                <div class="answer-status-grid">
                  <button v-for="(question, index) in practice.questions" :key="question.practiceQuestionId" type="button" class="answer-status-item" :class="{ answered: Boolean(answers[String(question.practiceQuestionId)]), current: index === activeQuestion }" :aria-label="`第 ${index + 1} 题，${answers[String(question.practiceQuestionId)] ? '已作答' : '未作答'}`" :aria-current="index === activeQuestion ? 'location' : undefined" @click="goToQuestion(index)">{{ index + 1 }}</button>
                </div>
              </aside>
              <div class="practice-answer-main">
                <div ref="questionList" class="question-list"><div v-for="item in visibleQuestions" :id="`practice-question-${item.index}`" :key="item.question.practiceQuestionId" class="question-anchor"><QuestionCard v-model="answers[String(item.question.practiceQuestionId)]" :question="item.question" :index="item.index" editable :disabled="blocked" /></div></div>
                <PracticePageNav :page="page" :page-count="pageCount" input-id="practice-page-input" @change="changePage" />
              </div>
            </div>
            <dialog ref="confirmationDialog" class="panel submit-confirm submission-dialog" aria-labelledby="submission-confirm-title" aria-describedby="submission-confirm-description" @cancel.prevent="closeConfirmation" @close="confirmSubmit = false">
              <h2 id="submission-confirm-title">确认提交本次练习？</h2><p id="submission-confirm-description">已答 {{ answered }} / {{ practice.questionCount }} 题，{{ practice.questionCount - answered }} 题未答。提交后不能修改。</p>
              <p v-if="expired" class="info-banner" role="alert">练习已截止，无法提交。</p>
              <div class="form-actions"><button type="button" class="button secondary" autofocus @click="closeConfirmation">继续检查</button><button type="button" class="button primary" :disabled="blocked" @click="submit">确认提交</button></div>
            </dialog>
            <div class="answer-action-bar"><span>已答 <strong>{{ answered }}</strong> / {{ practice.questionCount }} 题</span><button v-if="uncertain" type="button" class="button secondary" :disabled="checking || submitting" @click="checkSavedResult">{{ checking ? '正在查询…' : '查询提交结果' }}</button><button v-else-if="!expired" type="button" class="button primary" :disabled="blocked || confirmSubmit" @click="openConfirmation">{{ submitting ? '正在提交…' : '提交练习' }}</button><span v-else>已截止</span></div>
          </template>
        </div>
      </template>
    </RequestState>
  </div>
</template>
