import { createRouter, createWebHistory } from 'vue-router'
import { allModules } from '../config/modules'
import { useSessionStore } from '../stores/session'
import type { Role } from '../types'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    requiresAuth?: boolean
    roles?: Role[]
  }
}

export const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/login', name: 'login', component: () => import('../views/LoginView.vue'), meta: { title: '登录' } },
    {
      path: '/', component: () => import('../layouts/PlatformLayout.vue'), meta: { requiresAuth: true },
      children: [
        { path: '', name: 'dashboard', redirect: () => roleHome(useSessionStore().user?.role) },
        { path: 'student', name: 'student-home', component: () => import('../views/student/DashboardView.vue'), meta: { title: '学生工作台', roles: ['STUDENT'] } },
        { path: 'teacher', name: 'teacher-home', component: () => import('../views/teacher/DashboardView.vue'), meta: { title: '教师工作台', roles: ['TEACHER'] } },
        { path: 'practice', redirect: () => useSessionStore().isTeacher ? '/teacher/practices' : '/student/practices' },
        { path: 'student/practices', name: 'student-practices', component: () => import('../views/student/PracticesView.vue'), meta: { title: '章节练习', roles: ['STUDENT'] } },
        { path: 'student/practices/:id', component: () => import('../views/student/PracticeDetailView.vue'), meta: { title: '练习作答与结果', roles: ['STUDENT'] } },
        { path: 'student/wrong-questions', name: 'student-wrong-questions', component: () => import('../views/student/WrongQuestionsView.vue'), meta: { title: '我的错题', roles: ['STUDENT'] } },
        { path: 'student/exercises', name: 'student-exercises', component: () => import('../views/student/ExercisesView.vue'), meta: { title: '题库自学', roles: ['STUDENT'] } },
        { path: 'teacher/practices', name: 'teacher-practices', component: () => import('../views/teacher/PracticesView.vue'), meta: { title: '练习管理', roles: ['TEACHER'] } },
        { path: 'teacher/practices/new', name: 'publish-practice', component: () => import('../views/teacher/PublishPracticeView.vue'), meta: { title: '发布练习', roles: ['TEACHER'] } },
        { path: 'teacher/practices/questions/new', name: 'create-exercise', component: () => import('../views/teacher/CreateExerciseView.vue'), meta: { title: '插入题目', roles: ['TEACHER'] } },
        { path: 'teacher/practices/:id', component: () => import('../views/teacher/PracticeDetailView.vue'), meta: { title: '练习详情', roles: ['TEACHER'] } },
        { path: 'teacher/practices/:id/submissions/:submissionId', component: () => import('../views/teacher/SubmissionView.vue'), meta: { title: '提交详情', roles: ['TEACHER'] } },
        { path: 'teaching/questions', name: 'questions', component: () => import('../views/teacher/ExercisesView.vue'), meta: { title: '题目管理', roles: ['TEACHER'] } },
        ...allModules.filter(module => !['practice', 'wrong-questions', 'exercises', 'questions', 'teaching-practice'].includes(module.id)).map(module => ({
          path: module.path.slice(1), name: module.id,
          component: module.id === 'assistant' ? () => import('../views/AssistantView.vue')
            : module.id === 'knowledge' ? () => import('../views/KnowledgeGraphView.vue')
              : () => import('../views/ModuleView.vue'),
          props: { module }, meta: { title: module.title, roles: module.roles || ['STUDENT'] as Role[] },
        })),
        { path: 'account', name: 'account', component: () => import('../views/AccountView.vue'), meta: { title: '个人账号' } },
      ],
    },
    { path: '/forbidden', component: () => import('../views/StatusView.vue'), props: { status: 403 }, meta: { title: '暂无访问权限' } },
    { path: '/:pathMatch(.*)*', component: () => import('../views/StatusView.vue'), props: { status: 404 }, meta: { title: '页面未找到' } },
  ],
})

export function roleHome(role?: Role): string { return role === 'TEACHER' ? '/teacher' : '/student' }

export function safeDestination(value: unknown): string {
  const role = useSessionStore().user?.role
  const home = roleHome(role)
  if (typeof value !== 'string' || !value.startsWith('/') || value.startsWith('//') || value.includes('\\')) return home
  const resolved = router.resolve(value)
  if (resolved.meta.roles && (!role || !resolved.meta.roles.includes(role))) return home
  return resolved.meta.requiresAuth ? resolved.fullPath : home
}

router.beforeEach(async to => {
  const session = useSessionStore()
  if (to.meta.requiresAuth || to.name === 'login') await session.initialize()
  if (to.meta.requiresAuth && !session.authenticated) return { name: 'login', query: { redirect: to.fullPath } }
  // Redirect origins survive guard redirects to /login. Only choose a role
  // destination after restoration succeeds, otherwise anonymous visits loop.
  if (session.authenticated && to.redirectedFrom?.path === '/' && to.path !== roleHome(session.user?.role)) return roleHome(session.user?.role)
  if (session.authenticated && to.redirectedFrom?.path === '/practice') {
    const destination = session.isTeacher ? '/teacher/practices' : '/student/practices'
    if (to.path !== destination) return destination
  }
  if (to.name === 'login' && session.authenticated) return safeDestination(to.query.redirect)
  if (to.meta.roles && (!session.user || !to.meta.roles.includes(session.user.role))) return '/forbidden'
})

router.afterEach(to => { document.title = `${to.meta.title || '课程平台'} · 知序` })
