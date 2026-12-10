<script setup lang="ts">
import { ref, watch } from 'vue'
import { practiceApi } from '../../api/practice'
import { useRemote } from '../../composables/useRemote'
import { useSessionStore } from '../../stores/session'
import { formatTime, hasExpired } from '../../utils/practice'
import EmptyState from '../EmptyState.vue'
import PageNav from './PageNav.vue'
import RequestState from './RequestState.vue'

const props = defineProps<{ teacher?: boolean; selfStudy?: boolean }>()
const session = useSessionStore()
const page = ref(1)
const { data, loading, error, load } = useRemote(signal => practiceApi.list(page.value, 12, props.selfStudy ? 0 : 1, signal))
watch(page, load, { immediate: true })
</script>

<template>
  <section class="panel practice-list-panel">
    <div class="practice-toolbar"><h2>{{ props.teacher ? '已发布练习' : props.selfStudy ? '我的自学练习' : '课程练习' }}</h2><button class="button secondary" :disabled="loading" @click="load">刷新列表</button></div>
    <RequestState :loading="loading" :error="error" @retry="load">
      <div v-if="data?.records.length" class="practice-grid">
        <RouterLink v-for="item in data.records" :key="item.id" :to="`${teacher ? '/teacher' : '/student'}/practices/${item.id}`" class="practice-card">
          <div class="practice-card-top"><span class="eyebrow">第 {{ item.chapterNos.join('、') }} 章</span><span class="soft-badge" :class="{ 'badge-complete': item.submitted }">{{ teacher ? String(item.publisherId) === String(session.user?.id) ? '我发布的' : '其他教师发布' : item.submitted ? '已提交' : !selfStudy && hasExpired(item.deadline) ? '已截止' : '待完成' }}</span></div>
          <h3>{{ item.title }}</h3><p class="practice-description">{{ item.description || '章节单选题练习' }}</p>
          <div class="practice-card-stats"><span>{{ item.questionCount }} 道题</span><span>满分 {{ item.totalScore }}</span><strong v-if="!teacher && item.submitted">得分 {{ item.myScore }}</strong></div>
          <div class="practice-card-footer"><span>{{ selfStudy ? '创建：' : '截止：' }}{{ formatTime(selfStudy ? item.publishedAt : item.deadline) }}</span><strong>{{ teacher ? '查看练习 →' : item.submitted ? '查看结果 →' : hasExpired(item.deadline) && !selfStudy ? '查看题目 →' : '开始作答 →' }}</strong></div>
        </RouterLink>
      </div>
      <EmptyState v-else title="暂无练习" :description="teacher ? '按章节发布第一份练习，学生即可开始作答。' : selfStudy ? '选择章节生成一份自学练习。' : '教师发布的章节练习将显示在这里。'" />
      <PageNav v-if="data" :page="data.current" :size="data.size" :total="data.total" @change="page = $event" />
    </RequestState>
  </section>
</template>
