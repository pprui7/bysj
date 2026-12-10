<script setup lang="ts">
import type { PracticeSummary } from '../../types/practice'
import { formatTime } from '../../utils/practice'
defineProps<{ practice: PracticeSummary }>()
</script>

<template>
  <section class="panel practice-overview">
    <div class="page-heading"><div><p class="eyebrow">{{ practice.practiceType === 0 ? 'SELF STUDY' : 'CHAPTER PRACTICE' }}</p><h1>{{ practice.title }}</h1><p v-if="practice.description" class="preserve-text">{{ practice.description }}</p></div></div>
    <div class="practice-facts"><span>章节 <strong>{{ practice.chapterNos.join('、') }}</strong></span><span>题数 <strong>{{ practice.questionCount }}</strong></span><span>满分 <strong>{{ practice.totalScore }}</strong></span><span v-if="practice.practiceType === 1">截止 <strong>{{ formatTime(practice.deadline) }}</strong></span></div>
  </section>
</template>
