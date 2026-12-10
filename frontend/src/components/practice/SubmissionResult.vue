<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import type { PracticeQuestion, SubmissionResult, SubmittedAnswer } from '../../types/practice'
import { formatTime } from '../../utils/practice'
import QuestionCard from './QuestionCard.vue'
import PracticePageNav from './PracticePageNav.vue'
const props = defineProps<{ result: SubmissionResult; questions: PracticeQuestion[]; teacher?: boolean; view: 'summary' | 'review' }>()
type ReviewEntry = { answer: SubmittedAnswer; index: number }
const onlyIncorrect = ref(false)
const page = ref(1)
const activeQuestion = ref(0)
const questionList = ref<HTMLElement | null>(null)
const pageSize = 5
const questionsById = computed(() => new Map(props.questions.map(question => [String(question.practiceQuestionId), question])))
const entries = computed(() => props.result.answers.map((answer, index) => ({ answer, index })))
const filteredEntries = computed(() => entries.value.filter(entry => !onlyIncorrect.value || !entry.answer.isCorrect))
const pageCount = computed(() => Math.max(1, Math.ceil(filteredEntries.value.length / pageSize)))
const visibleEntries = computed(() => filteredEntries.value.slice((page.value - 1) * pageSize, page.value * pageSize))
const chapterGroups = computed(() => {
  const groups = new Map<number | null, { chapterNo: number | null; entries: ReviewEntry[] }>()
  for (const entry of filteredEntries.value) {
    const chapterNo = questionsById.value.get(String(entry.answer.practiceQuestionId))?.chapterNo ?? null
    let group = groups.get(chapterNo)
    if (!group) {
      group = { chapterNo, entries: [] }
      groups.set(chapterNo, group)
    }
    group.entries.push(entry)
  }
  return [...groups.values()].sort((a, b) => {
    if (a.chapterNo === null) return 1
    if (b.chapterNo === null) return -1
    return a.chapterNo - b.chapterNo
  })
})

watch(onlyIncorrect, () => {
  page.value = 1
  activeQuestion.value = filteredEntries.value[0]?.index ?? 0
})

function changePage(target: number) {
  if (target < 1 || target > pageCount.value) return
  page.value = target
  activeQuestion.value = filteredEntries.value[(target - 1) * pageSize]?.index ?? 0
  void nextTick(() => questionList.value?.scrollIntoView({ behavior: 'smooth', block: 'start' }))
}

async function goToQuestion(index: number) {
  const position = filteredEntries.value.findIndex(entry => entry.index === index)
  if (position < 0) return
  activeQuestion.value = index
  page.value = Math.floor(position / pageSize) + 1
  await nextTick()
  document.getElementById(`result-question-${index}`)?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}
</script>

<template>
  <section v-if="view !== 'review'" class="panel result-summary">
    <div><p class="eyebrow">{{ teacher ? 'SUBMISSION RESULT' : 'PRACTICE COMPLETED' }}</p><h2>{{ teacher ? '学生提交结果' : '练习已提交' }}</h2><p>提交时间：{{ formatTime(result.submittedAt) }}</p></div>
    <div class="result-score"><strong>{{ result.score }}</strong><span>/ {{ result.maxScore }} 分</span></div>
    <div class="result-counts"><span>答对 {{ result.correctCount }} / {{ result.questionCount }} 题</span><span>未答 {{ result.unansweredCount }} 题</span></div>
  </section>
  <section v-if="view !== 'review'" class="chapter-accuracy" aria-labelledby="chapter-accuracy-title">
    <h2 id="chapter-accuracy-title">各章正确率</h2>
    <div v-for="chapter in result.chapters" :key="chapter.chapterNo" class="chapter-accuracy-row">
      <div class="chapter-accuracy-label"><strong>第 {{ chapter.chapterNo }} 章</strong><span>{{ chapter.correctCount }} / {{ chapter.questionCount }} 题</span></div>
      <div class="chapter-accuracy-track" role="progressbar" :aria-label="`第 ${chapter.chapterNo} 章正确率`" :aria-valuenow="chapter.accuracyPercent" aria-valuemin="0" aria-valuemax="100"><div class="chapter-accuracy-fill" :class="{ low: chapter.accuracyPercent < 40, mid: chapter.accuracyPercent >= 40 && chapter.accuracyPercent < 70 }" :style="{ width: `${chapter.accuracyPercent}%` }"></div></div>
      <strong class="chapter-accuracy-percent">{{ chapter.accuracyPercent }}%</strong>
    </div>
  </section>
  <template v-if="view !== 'summary'">
  <div class="practice-toolbar"><h2>{{ teacher ? '做题详情' : '逐题回顾' }}</h2><label class="check-label"><input v-model="onlyIncorrect" type="checkbox" />只看错题与未答</label></div>
  <p class="info-banner">正确答案、得分与正误为提交时保存的结果；题干和选项展示题库当前内容。</p>
  <div class="practice-answer-layout">
    <aside class="answer-status" aria-label="答题情况">
      <div class="answer-status-heading"><h2>答题情况</h2><span>{{ onlyIncorrect ? `错题与未答 ${filteredEntries.length} 题` : `答对 ${result.correctCount} / ${result.questionCount}` }}</span></div>
      <div v-for="group in chapterGroups" :key="group.chapterNo ?? 'other'" class="answer-status-chapter">
        <h3>{{ group.chapterNo === null ? '其他题目' : `第 ${group.chapterNo} 章` }}</h3>
        <div class="answer-status-grid">
          <button v-for="entry in group.entries" :key="entry.answer.practiceQuestionId" type="button" class="answer-status-item" :class="{ correct: entry.answer.isCorrect, incorrect: !entry.answer.isCorrect, current: entry.index === activeQuestion }" :aria-label="`第 ${entry.index + 1} 题，${entry.answer.isCorrect ? '正确' : '错误或未作答'}`" :aria-current="entry.index === activeQuestion ? 'location' : undefined" @click="goToQuestion(entry.index)">{{ entry.index + 1 }}</button>
        </div>
      </div>
      <p v-if="!filteredEntries.length" class="muted-copy">没有错题或未答题。</p>
      <div v-if="filteredEntries.length" class="answer-status-legend"><span v-if="!onlyIncorrect" class="correct">正确</span><span class="incorrect">错误或未作答</span></div>
    </aside>
    <div class="practice-answer-main">
      <div ref="questionList" class="question-list">
        <div v-for="entry in visibleEntries" :id="`result-question-${entry.index}`" :key="entry.answer.practiceQuestionId" class="question-anchor">
          <QuestionCard v-if="questionsById.get(String(entry.answer.practiceQuestionId))" :question="questionsById.get(String(entry.answer.practiceQuestionId))!" :index="entry.index" :result="entry.answer" />
          <div v-else class="panel practice-section">题目 {{ entry.answer.practiceQuestionId }}<p class="muted-copy">当前题目内容不可用。</p><div class="answer-feedback" :class="{ incorrect: !entry.answer.isCorrect }"><span>正确答案：{{ entry.answer.correctAnswer || '暂不可用' }}</span><span>你的选择：{{ entry.answer.answer || '未答' }}</span><span>得分：{{ entry.answer.score }}</span></div></div>
        </div>
        <p v-if="!filteredEntries.length" class="info-banner">{{ onlyIncorrect ? '没有错题或未答题。' : '暂无作答明细。' }}</p>
      </div>
      <PracticePageNav :page="page" :page-count="pageCount" input-id="practice-result-page-input" @change="changePage" />
    </div>
  </div>
  </template>
</template>
