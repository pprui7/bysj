<script setup lang="ts">
import PracticeList from '../../components/practice/PracticeList.vue'
</script>
<template>
  <div><div class="page-heading"><div><p class="eyebrow">STUDENT / PRACTICE</p><h1>章节练习</h1><p>完成章节练习，查看得分，回顾每一次思考。</p></div><div class="practice-heading-actions"><RouterLink class="button secondary" to="/student/wrong-questions">查看所有错题</RouterLink><RouterLink class="button secondary" to="/student/exercises">题库自学</RouterLink></div></div><PracticeList /></div>
</template>
