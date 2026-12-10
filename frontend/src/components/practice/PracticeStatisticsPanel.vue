<script setup lang="ts">
import { computed } from 'vue'
import { practiceApi } from '../../api/practice'
import { useRemote } from '../../composables/useRemote'
import type { Id, PracticeQuestion } from '../../types/practice'
import RequestState from './RequestState.vue'

const props = defineProps<{ practiceId: Id; questions: PracticeQuestion[] }>()
const { data, loading, error, load } = useRemote(signal => practiceApi.statistics(props.practiceId, signal))
const bucketLabels = ['0-<20%', '20-<40%', '40-<60%', '60-<80%', '80-100%']
const questionsById = computed(() => new Map(props.questions.map(question => [String(question.practiceQuestionId), question])))
const wrongQuestions = computed(() => (data.value?.wrongTop5 ?? []).map(item => {
  const question = questionsById.value.get(String(item.practiceQuestionId))
  return {
    ...item,
    label: question ? `第 ${question.chapterNo} 章 · ${question.sectionName || (question.sectionId ? `节 ID ${question.sectionId}` : '未分节')} · 题 ${question.questionNo}` : `题目 ${item.practiceQuestionId}`,
    stem: question?.stem ?? '题目内容不可用',
  }
}))

void load()
</script>

<template>
  <section class="practice-statistics">
    <div class="practice-toolbar"><h2>结果统计</h2><button type="button" class="button secondary" :disabled="loading" @click="load">刷新</button></div>
    <RequestState :loading="loading" :error="error" @retry="load">
      <template v-if="data">
        <p class="statistics-count">已提交 <strong>{{ data.submissionCount }}</strong> 人</p>
        <section class="statistics-section" aria-labelledby="statistics-chapters-title">
          <h3 id="statistics-chapters-title">各章总正确率</h3>
          <div v-for="chapter in data.chapters" :key="chapter.chapterNo" class="chapter-accuracy-row">
            <div class="chapter-accuracy-label"><strong>第 {{ chapter.chapterNo }} 章</strong><span>{{ chapter.correctCount }} / {{ chapter.attemptCount }} 次</span></div>
            <div class="chapter-accuracy-track" role="progressbar" :aria-label="`第 ${chapter.chapterNo} 章总正确率`" :aria-valuenow="chapter.accuracyPercent" aria-valuemin="0" aria-valuemax="100"><div class="chapter-accuracy-fill" :style="{ width: `${chapter.accuracyPercent}%` }"></div></div>
            <strong class="chapter-accuracy-percent">{{ chapter.attemptCount ? `${chapter.accuracyPercent}%` : '—' }}</strong>
          </div>
        </section>
        <section class="statistics-section" aria-labelledby="statistics-scores-title">
          <h3 id="statistics-scores-title">得分率分布</h3>
          <div class="statistics-histogram">
            <div v-for="bucket in data.scoreBuckets" :key="bucket.bucket" class="statistics-histogram-item">
              <strong>{{ bucket.studentCount }} 人</strong>
              <div class="statistics-histogram-track"><div class="statistics-histogram-fill" :style="{ height: `${bucket.sharePercent}%` }"></div></div>
              <span>{{ bucketLabels[bucket.bucket] }}</span>
            </div>
          </div>
        </section>
        <section class="statistics-section" aria-labelledby="statistics-wrong-title">
          <h3 id="statistics-wrong-title">错题 Top 5</h3>
          <div v-if="wrongQuestions.length" class="statistics-wrong-list">
            <div v-for="item in wrongQuestions" :key="item.practiceQuestionId" class="statistics-wrong-row">
              <div class="statistics-wrong-heading"><strong>{{ item.label }}</strong><span>错误或未答 {{ item.wrongCount }} / {{ data.submissionCount }} 人 · {{ item.wrongRatePercent }}%</span></div>
              <p class="statistics-question-stem">{{ item.stem }}</p>
              <div class="statistics-wrong-track"><div :style="{ width: `${item.wrongRatePercent}%` }"></div></div>
            </div>
          </div>
          <p v-else class="muted-copy">{{ data.submissionCount ? '暂无错题或未答题。' : '暂无提交数据。' }}</p>
        </section>
      </template>
    </RequestState>
  </section>
</template>
