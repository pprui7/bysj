<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowUpRight, ChevronDown, ChevronRight, LogOut, Menu, PanelLeftClose, PanelLeftOpen, UserRound, X, BookOpen } from 'lucide-vue-next'
import { learningModules, teachingModules, homeNavigation } from '../config/modules'
import { useSessionStore } from '../stores/session'
import { useNotifications } from '../stores/notifications'
import { errorMessage } from '../api/http'
import { roleHome } from '../router'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const notices = useNotifications()
const drawerOpen = ref(false)
const sidebarCollapsed = ref(localStorage.getItem('platform-sidebar-collapsed') === 'true')
const today = new Intl.DateTimeFormat('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' }).format(new Date())
const avatar = computed(() => session.displayName.trim().slice(0, 1).toUpperCase())
watch(() => route.fullPath, () => { drawerOpen.value = false })
watch(sidebarCollapsed, collapsed => localStorage.setItem('platform-sidebar-collapsed', String(collapsed)))
watch(drawerOpen, open => { document.body.style.overflow = open ? 'hidden' : '' })
function escape(event: KeyboardEvent) { if (event.key === 'Escape') drawerOpen.value = false }
window.addEventListener('keydown', escape)
onBeforeUnmount(() => { window.removeEventListener('keydown', escape); document.body.style.overflow = '' })

async function logout() {
  try { await session.logout(); await router.replace('/login'); notices.show('已退出登录') }
  catch (error) { notices.show(errorMessage(error), 'error') }
}
</script>

<template>
  <div class="platform-shell" :class="{ 'teacher-shell': session.isTeacher, 'sidebar-collapsed': sidebarCollapsed }">
    <button v-if="drawerOpen" class="sidebar-backdrop" aria-label="关闭导航" @click="drawerOpen = false"></button>
    <aside class="sidebar" :class="{ 'is-open': drawerOpen }" aria-label="课程导航">
      <RouterLink to="/" class="brand"><span class="brand-symbol">C<span>·</span></span><span>知序<small>COMPUTING & BEYOND</small></span></RouterLink>
      <button class="icon-button sidebar-close" aria-label="关闭导航" @click="drawerOpen = false"><X :size="20" /></button>
      <div class="course-selector" title="计算概论"><span class="course-icon"><BookOpen :size="20" /></span><span>计算概论<small>智能教学与实践平台</small></span><ChevronDown :size="14" /></div>
      <nav class="primary-navigation">
        <RouterLink :to="roleHome(session.user?.role)" class="nav-link" exact-active-class="is-active" :title="session.isTeacher ? '教师工作台' : '学生工作台'" :aria-label="session.isTeacher ? '教师工作台' : '学生工作台'"><component :is="homeNavigation.icon" :size="19" /><span>{{ session.isTeacher ? '教师工作台' : '学生工作台' }}</span></RouterLink>
        <template v-if="!session.isTeacher">
        <p class="nav-section-label">学习空间 <span>LEARN</span></p>
        <RouterLink v-for="item in learningModules" :key="item.id" :to="item.path" class="nav-link" active-class="is-active" :title="item.title" :aria-label="item.title">
          <component :is="item.icon" :size="19" :stroke-width="1.7" /><span>{{ item.title }}</span><span v-if="item.id === 'assistant'" class="ai-badge">AI</span>
        </RouterLink>
        </template>
        <template v-if="session.isTeacher">
          <p class="nav-section-label">教学管理 <span>TEACH</span></p>
          <RouterLink v-for="item in teachingModules" :key="item.id" :to="item.path" class="nav-link" active-class="is-active" :title="item.title" :aria-label="item.title"><component :is="item.icon" :size="19" /><span>{{ item.title }}</span></RouterLink>
        </template>
      </nav>
      <div class="sidebar-bottom">
        <RouterLink :to="session.isTeacher ? '/teacher/practices/new' : '/assistant'" class="sidebar-tip"><span>{{ session.isTeacher ? '发布一份练习，' : '每一个好问题，' }}<br />{{ session.isTeacher ? '连接教学与反馈。' : '都是理解的开始。' }}</span><ArrowUpRight :size="20" /></RouterLink>
        <RouterLink to="/account" class="sidebar-profile" title="个人账号"><span class="avatar">{{ avatar }}</span><span>{{ session.displayName }}<small>{{ session.isTeacher ? '教师账号' : '学生账号' }}</small></span><ChevronRight :size="16" /></RouterLink>
        <button class="sidebar-logout" :disabled="session.busy" :title="session.busy ? '正在处理…' : '退出登录'" :aria-label="session.busy ? '正在处理…' : '退出登录'" @click="logout"><LogOut :size="16" /><span>{{ session.busy ? '正在处理…' : '退出登录' }}</span></button>
      </div>
    </aside>

    <div class="platform-body">
      <header class="topbar">
        <div class="breadcrumb"><button class="icon-button mobile-menu" aria-label="打开导航" :aria-expanded="drawerOpen" @click="drawerOpen = true"><Menu :size="22" /></button><button class="icon-button desktop-panel-toggle" :aria-label="sidebarCollapsed ? '展开主导航' : '收起主导航'" :title="sidebarCollapsed ? '展开主导航' : '收起主导航'" :aria-expanded="!sidebarCollapsed" @click="sidebarCollapsed = !sidebarCollapsed"><PanelLeftOpen v-if="sidebarCollapsed" :size="19" /><PanelLeftClose v-else :size="19" /></button><span>课程空间</span><ChevronRight :size="14" /><strong>{{ route.meta.title }}</strong></div>
        <div class="topbar-actions"><span class="today">{{ today }}</span><span class="role-pill">{{ session.isTeacher ? '教师端' : '学生端' }}</span><RouterLink to="/account" class="icon-button profile-shortcut" aria-label="个人账号"><UserRound :size="19" /></RouterLink></div>
      </header>
      <main id="main-content" class="page-content" tabindex="-1"><RouterView v-if="session.authenticated && (!route.meta.roles || (session.user && route.meta.roles.includes(session.user.role)))" v-slot="{ Component }"><component :is="Component" :key="`${session.user?.id}:${session.user?.role}:${route.path}`" /></RouterView></main>
      <footer class="platform-footer"><span>知序 · 计算概论教学与实践平台</span><span>让学习有迹，让思考有序。<span class="footer-dot"></span></span></footer>
    </div>
  </div>
</template>
