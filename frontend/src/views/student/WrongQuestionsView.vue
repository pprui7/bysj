<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { practiceApi } from '../../api/practice'
import { useRemote } from '../../composables/useRemote'
import EmptyState from '../../components/EmptyState.vue'
import PracticePageNav from '../../components/practice/PracticePageNav.vue'
import QuestionCard from '../../components/practice/QuestionCard.vue'
import RequestState from '../../components/practice/RequestState.vue'

const chapterNo = ref(0)
const sectionId = ref(0)
const knowledgePointId = ref(0)
const sort = ref<'count' | 'knowledge'>('count')
const page = ref(1)
const filters = useRemote(signal => practiceApi.wrongFilters(signal))
const wrong = useRemote(signal => practiceApi.wrongQuestions({
  chapterNo: chapterNo.value || undefined,
  sectionId: sectionId.value || undefined,
  knowledgePointId: knowledgePointId.value || undefined,
  sort: sort.value, page: page.value, size: 10,
}, signal))
const chapters = computed(() => (filters.data.value || []).filter((item, index, items) =>
  items.findIndex(other => other.chapterNo === item.chapterNo) === index))
const sections = computed(() => (filters.data.value || []).filter((item, index, items) =>
  item.chapterNo === chapterNo.value && item.sectionId !== null &&
  items.findIndex(other => other.chapterNo === item.chapterNo && other.sectionId === item.sectionId) === index))
const points = computed(() => (filters.data.value || []).filter(item =>
  item.chapterNo === chapterNo.value && item.sectionId === sectionId.value && item.knowledgePointId !== null))
const pageCount = computed(() => Math.max(1, Math.ceil((wrong.data.value?.total || 0) / 10)))

watch(chapterNo, () => { sectionId.value = 0; knowledgePointId.value = 0 })
watch(sectionId, () => { knowledgePointId.value = 0 })
watch([chapterNo, sectionId, knowledgePointId, sort], () => { page.value = 1 })
watch([chapterNo, sectionId, knowledgePointId, sort, page], () => { void wrong.load() }, { immediate: true })
void filters.load()
</script>

<template>
  <div>
    <div class="page-heading"><div><p class="eyebrow">STUDENT / REVIEW</p><h1>我的错题</h1></div><RouterLink class="button secondary" to="/student/practices">返回章节练习</RouterLink></div>
    <section class="wrong-filters" aria-label="错题筛选">
      <label class="form-field"><span>章</span><select v-model.number="chapterNo" class="form-input"><option :value="0">全部章节</option><option v-for="chapter in chapters" :key="String(chapter.chapterNo ?? chapter.chapterName)" :value="chapter.chapterNo">{{ chapter.chapterName }}</option></select></label>
      <label class="form-field"><span>节</span><select v-model.number="sectionId" class="form-input" :disabled="!chapterNo"><option :value="0">全部节</option><option v-for="section in sections" :key="String(section.sectionId ?? section.sectionName)" :value="section.sectionId">{{ section.sectionName }}</option></select></label>
      <label class="form-field"><span>知识点</span><select v-model.number="knowledgePointId" class="form-input" :disabled="!sectionId"><option :value="0">全部知识点</option><option v-for="point in points" :key="String(point.knowledgePointId ?? point.knowledgePointName)" :value="point.knowledgePointId">{{ point.knowledgePointName }}</option></select></label>
      <label class="form-field"><span>排序</span><select v-model="sort" class="form-input"><option value="count">错误次数最多</option><option value="knowledge">按知识点</option></select></label>
    </section>
    <RequestState :loading="filters.loading.value" :error="filters.error.value" @retry="filters.load" />
    <div class="practice-toolbar"><h2>错题列表</h2><span v-if="wrong.data.value" class="muted-copy">共 {{ wrong.data.value.total }} 题</span></div>
    <RequestState :loading="wrong.loading.value" :error="wrong.error.value" @retry="wrong.load">
      <div v-if="wrong.data.value?.records.length" class="question-list">
        <QuestionCard v-for="item in wrong.data.value.records" :key="item.question.id" :question="item.question">
          <div class="wrong-question-history">
            <strong>错误或未答 {{ item.wrongCount }} 次</strong>
            <div class="wrong-practice-list"><RouterLink v-for="(practice, index) in item.practices" :key="`${practice.practiceId}-${index}`" :to="`/student/practices/${practice.practiceId}`" class="wrong-practice-link"><span>{{ practice.title }}</span><time :datetime="practice.submittedDate">{{ practice.submittedDate }}</time></RouterLink></div>
          </div>
        </QuestionCard>
      </div>
      <EmptyState v-else title="暂无错题" description="当前筛选范围内没有答错或未作答的题目。" />
      <PracticePageNav v-if="wrong.data.value" :page="page" :page-count="pageCount" input-id="wrong-questions-page-input" @change="page = $event" />
    </RequestState>
  </div>
</template>
