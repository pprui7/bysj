<script setup lang="ts">
import { ArrowRight, ArrowUpRight, BookOpenCheck, ListChecks, UsersRound } from 'lucide-vue-next'
import { teachingModules } from '../../config/modules'
import { useSessionStore } from '../../stores/session'
const session = useSessionStore()
</script>

<template>
  <div class="dashboard teacher-dashboard">
    <div class="page-heading"><div><p class="eyebrow">TEACHER / TEACHING WORKSPACE</p><h1>{{ session.displayName }}老师，欢迎回来。</h1><p>组织章节练习，了解学生作答，让教学与反馈相连。</p></div><span class="semester-label">计算概论 · 教师工作台</span></div>
    <section class="teacher-hero"><div><span class="hero-tag">课程教学与实践</span><h2>从一份章节练习开始，<br />看见学生的理解。</h2><p>按章节发布，自动判分，逐题查看作答结果。</p><div class="form-actions"><RouterLink to="/teacher/practices/new" class="button primary">发布练习<ArrowRight :size="17" /></RouterLink><RouterLink to="/teacher/practices" class="button secondary">管理练习</RouterLink></div></div><div class="teaching-flow"><span><BookOpenCheck :size="23" /><strong>01</strong>浏览章节题库</span><span><ListChecks :size="23" /><strong>02</strong>发布练习与分值</span><span><UsersRound :size="23" /><strong>03</strong>查看提交与排名</span></div></section>
    <div class="section-title"><div><span class="section-index">01 /</span><h2>教学管理</h2></div><span>教师专属工作空间</span></div>
    <div class="teaching-grid"><RouterLink v-for="item in teachingModules" :key="item.id" :to="item.path" class="teaching-link"><component :is="item.icon" :size="22" /><span>{{ item.title }}<small>{{ item.description }}</small></span><ArrowUpRight :size="18" /></RouterLink></div>
    <section class="panel practice-section teacher-note"><h2>练习如何发布</h2><p>选择章节后，该章节全部题目加入练习。每题默认 1 分，可为个别题目设置分值。学生每份练习提交一次，结果自动保存；发布教师可以查看提交明细。</p><RouterLink to="/teaching/questions" class="text-link">先浏览题库 <ArrowRight :size="15" /></RouterLink></section>
  </div>
</template>
