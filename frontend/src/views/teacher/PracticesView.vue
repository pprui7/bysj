<script setup lang="ts">
import PracticeList from '../../components/practice/PracticeList.vue'
</script>
<template>
  <div><div class="page-heading"><div><p class="eyebrow">TEACHER / PRACTICE</p><h1>练习管理</h1><p>按章节发布练习，跟进学生提交与学习表现。</p></div><div class="practice-heading-actions"><RouterLink class="button secondary" to="/teacher/practices/questions/new">插入题目</RouterLink><RouterLink class="button primary" to="/teacher/practices/new">发布练习</RouterLink></div></div><PracticeList teacher /></div>
</template>
