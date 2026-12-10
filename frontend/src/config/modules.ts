import { BookOpen, Network, ListChecks, MessagesSquare, NotebookPen, FlaskConical,
  ChartNoAxesCombined, FolderOpen, LibraryBig, ClipboardCheck, LayoutDashboard } from 'lucide-vue-next'
import type { Component } from 'vue'
import type { Role } from '../types'

export interface PlatformModule {
  id: string
  path: string
  title: string
  eyebrow: string
  description: string
  emptyTitle: string
  emptyDescription: string
  icon: Component
  roles?: Role[]
}

export const learningModules: PlatformModule[] = [
  { id: 'knowledge', path: '/knowledge', title: '知识探索', eyebrow: 'KNOWLEDGE', icon: Network,
    description: '让零散的概念，连接成自己的知识网络。', emptyTitle: '从第一个知识点开始',
    emptyDescription: '课程资料发布后，你可以按章节探索知识点，查看它们的联系与材料来源。' },
  { id: 'practice', path: '/student/practices', title: '章节练习', eyebrow: 'PRACTICE', icon: ListChecks,
    description: '在一次次练习中，确认理解，发现新的问题。', emptyTitle: '新的练习正在准备',
    emptyDescription: '教师发布章节练习后，你可以在这里作答、查看结果并回顾错题。' },
  { id: 'wrong-questions', path: '/student/wrong-questions', title: '我的错题', eyebrow: 'REVIEW', icon: ClipboardCheck,
    description: '集中回顾答错和未作答的题目。', emptyTitle: '暂无错题', emptyDescription: '完成练习后，可在这里回顾需要巩固的题目。' },
  { id: 'exercises', path: '/student/exercises', title: '题库自学', eyebrow: 'SELF STUDY', icon: LibraryBig,
    description: '按章、节选择题目并生成私人练习。', emptyTitle: '暂无题目', emptyDescription: '课程题目建立后可在这里选择并练习。' },
  { id: 'assistant', path: '/assistant', title: '课程问答', eyebrow: 'COURSE ASSISTANT', icon: MessagesSquare,
    description: '带着问题出发，让课程材料成为回答的依据。', emptyTitle: '课程助教正在准备',
    emptyDescription: '课程知识准备好后，助教将依据课程材料答疑，并附上可追溯的来源。' },
  { id: 'homework', path: '/homework', title: '课后作业', eyebrow: 'HOMEWORK', icon: NotebookPen,
    description: '记录思考过程，让每一份作业都有迹可循。', emptyTitle: '暂时没有发布的作业',
    emptyDescription: '新的课后作业会显示在这里。提交手写作业后，可核对识别文本并查看教师反馈。' },
  { id: 'reports', path: '/reports', title: '实验报告', eyebrow: 'EXPERIMENTS', icon: FlaskConical,
    description: '从理解到实践，把想法变成可验证的结果。', emptyTitle: '等待下一次实践探索',
    emptyDescription: '实验发布后，你可以查看实验要求、提交报告并跟进教师的验收反馈。' },
  { id: 'feedback', path: '/feedback', title: '学习反馈', eyebrow: 'LEARNING INSIGHTS', icon: ChartNoAxesCombined,
    description: '回看每一步积累，找到下一步的方向。', emptyTitle: '你的成长，将在这里留下记录',
    emptyDescription: '完成练习、作业或实验后，可在这里查看学习记录与教师确认的评价。' },
]

export const teachingModules: PlatformModule[] = [
  { id: 'teaching-practice', path: '/teacher/practices', title: '练习管理', eyebrow: 'PRACTICE MANAGEMENT', icon: ListChecks,
    description: '按章节发布练习，查看学生提交和排名。', emptyTitle: '暂无练习', emptyDescription: '发布第一份章节练习。', roles: ['TEACHER'] },
  { id: 'resources', path: '/teaching/resources', title: '资源管理', eyebrow: 'COURSE RESOURCES', icon: FolderOpen,
    description: '组织课程内容，建立有来源的知识体系。', emptyTitle: '为课程准备第一份资料',
    emptyDescription: '教材、课件与章节资源发布后，将汇集在这里供你管理。', roles: ['TEACHER'] },
  { id: 'questions', path: '/teaching/questions', title: '题目管理', eyebrow: 'QUESTION BANK', icon: LibraryBig,
    description: '围绕知识点组织练习，让评价有据可依。', emptyTitle: '题库等待充实',
    emptyDescription: '课程题目建立后，可以在这里按章节和知识点进行管理。', roles: ['TEACHER'] },
  { id: 'review', path: '/teaching/review', title: '评分复核', eyebrow: 'TEACHER REVIEW', icon: ClipboardCheck,
    description: '结合证据与评分标准，给出有温度的教学反馈。', emptyTitle: '暂时没有待复核的提交',
    emptyDescription: '学生提交的作业与实验报告进入复核后，将显示在这里。教师确认结果作为最终评价。', roles: ['TEACHER'] },
  { id: 'analytics', path: '/teaching/analytics', title: '学情统计', eyebrow: 'CLASS INSIGHTS', icon: ChartNoAxesCombined,
    description: '了解学习中的共性问题，为教学调整提供依据。', emptyTitle: '等待课程学习数据',
    emptyDescription: '学生参与课程活动后，章节表现与学习情况会逐步汇集于此。', roles: ['TEACHER'] },
]

export const allModules = [...learningModules, ...teachingModules]
export const homeNavigation = { title: '课程工作台', path: '/', icon: LayoutDashboard }
export const course = { name: '计算概论', fullName: '《计算概论》', icon: BookOpen }
