<script setup lang="ts">
import { ArrowRight, ArrowUpRight } from 'lucide-vue-next'
import { learningModules } from '../../config/modules'
import { useSessionStore } from '../../stores/session'
import ConceptArt from '../../components/ConceptArt.vue'
const session = useSessionStore()
</script>

<template>
  <div class="dashboard">
    <div class="page-heading"><div><p class="eyebrow">STUDENT / YOUR LEARNING SPACE</p><h1>你好，{{ session.displayName }}<span class="greeting-dot">。</span></h1><p>从理解一个概念，到完成一次练习，每一步都在积累。</p></div><span class="semester-label">计算概论 · 学生工作台</span></div>
    <section class="dashboard-hero"><div class="hero-copy"><span class="hero-tag"><span></span>理解 · 练习 · 回顾</span><h2>用练习检验理解，<br />让知识真正留下。</h2><p>完成教师发布的章节练习，<br />查看自己的得分与逐题反馈。</p><RouterLink to="/student/practices" class="button primary">进入章节练习<ArrowRight :size="17" /></RouterLink><span class="hero-footnote">LEARN WITH PURPOSE. THINK WITH CLARITY.</span></div><ConceptArt /></section>
    <div class="section-title"><div><span class="section-index">01 /</span><h2>你的学习空间</h2></div><span>找到今天的下一步</span></div>
    <div class="module-grid"><RouterLink v-for="(item, index) in learningModules" :key="item.id" :to="item.path" class="module-card" :class="`module-tone-${index % 3}`"><div class="module-card-top"><span class="module-icon"><component :is="item.icon" :size="23" :stroke-width="1.6" /></span><ArrowUpRight class="module-arrow" :size="18" /></div><div class="module-card-title"><h3>{{ item.title }}</h3></div><p>{{ item.description }}</p><small>{{ item.eyebrow }}</small></RouterLink></div>
  </div>
</template>
