<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { practiceApi } from '../../api/practice'
import { useRemote } from '../../composables/useRemote'
import { useSessionStore } from '../../stores/session'
import PracticeHeader from '../../components/practice/PracticeHeader.vue'
import RequestState from '../../components/practice/RequestState.vue'
import QuestionCard from '../../components/practice/QuestionCard.vue'
import PracticePageNav from '../../components/practice/PracticePageNav.vue'
import PracticeStatisticsPanel from '../../components/practice/PracticeStatisticsPanel.vue'
import RankingsPanel from '../../components/practice/RankingsPanel.vue'
const route = useRoute()
const session = useSessionStore()
const { data, loading, error, load } = useRemote(signal => practiceApi.detail(String(route.params.id), signal))
const tab = ref<'questions' | 'rankings' | 'statistics'>(route.query.tab === 'rankings' ? 'rankings' : 'questions')
const owner = computed(() => data.value && String(data.value.publisherId) === String(session.user?.id))
const questionPage = ref(1)
const questionList = ref<HTMLElement | null>(null)
const pageCount = computed(() => Math.max(1, Math.ceil((data.value?.questions.length ?? 0) / 5)))
const visibleQuestions = computed(() => (data.value?.questions ?? []).slice((questionPage.value - 1) * 5, questionPage.value * 5)
  .map((question, offset) => ({ question, index: (questionPage.value - 1) * 5 + offset })))
watch(data, () => { questionPage.value = 1 })
function changeQuestionPage(target: number) {
  if (target < 1 || target > pageCount.value) return
  questionPage.value = target
  void nextTick(() => questionList.value?.scrollIntoView({ behavior: 'smooth', block: 'start' }))
}
void load()
</script>

<template>
  <div><RouterLink to="/teacher/practices" class="back-link">← 返回练习管理</RouterLink><RequestState :loading="loading" :error="error" @retry="load"><template v-if="data">
    <PracticeHeader :practice="data" />
    <p v-if="!owner" class="info-banner">此练习由其他教师发布，你可以查看题目与排名。学生作答详情仅发布教师可见。</p>
    <div class="practice-tabs" aria-label="练习管理"><button :class="{ active: tab === 'questions' }" :aria-pressed="tab === 'questions'" @click="tab = 'questions'">题目与分值</button><button :class="{ active: tab === 'rankings' }" :aria-pressed="tab === 'rankings'" @click="tab = 'rankings'">练习排名</button><button v-if="owner" :class="{ active: tab === 'statistics' }" :aria-pressed="tab === 'statistics'" @click="tab = 'statistics'">结果统计</button></div>
    <RankingsPanel v-if="tab === 'rankings'" :practice-id="data.id" :show-details="Boolean(owner)" />
    <PracticeStatisticsPanel v-else-if="tab === 'statistics' && owner" :practice-id="data.id" :questions="data.questions" />
    <template v-else><p class="info-banner">展示题库当前内容与答案。发布后的题目集合、分值固定，题库内容的修改会同步到此处。</p><div ref="questionList" class="question-list"><QuestionCard v-for="item in visibleQuestions" :key="item.question.practiceQuestionId" :question="item.question" :index="item.index" /></div><PracticePageNav :page="questionPage" :page-count="pageCount" input-id="teacher-practice-page-input" @change="changeQuestionPage" /></template>
  </template></RequestState></div>
</template>
