<script setup lang="ts">
import { ref } from 'vue'
import { RefreshCw, LogOut, ShieldCheck, UserRound, ArrowUpRight } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { useSessionStore } from '../stores/session'
import { useNotifications } from '../stores/notifications'
import { errorMessage } from '../api/http'
const session = useSessionStore()
const notifications = useNotifications()
const router = useRouter()
const loading = ref(false)
async function update() {
  loading.value = true
  try { await session.reloadProfile(); notifications.show('个人信息已更新') }
  catch (error) { notifications.show(errorMessage(error), 'error') }
  finally { loading.value = false }
}
async function logout() {
  try { await session.logout(); await router.replace('/login'); notifications.show('已退出登录') }
  catch (error) { notifications.show(errorMessage(error), 'error') }
}
</script>

<template>
  <div>
    <div class="page-heading"><div><p class="eyebrow">YOUR ACCOUNT</p><h1>个人账号</h1><p>管理你的课程身份，安心投入每一次学习。</p></div><span class="page-heading-icon"><UserRound :size="28" :stroke-width="1.4" /></span></div>
    <div class="account-grid"><section class="panel account-card"><div class="account-profile"><span class="large-avatar">{{ session.displayName.slice(0, 1) }}</span><div><h2>{{ session.displayName }}</h2><span class="soft-badge">{{ session.isTeacher ? '教师' : '学生' }}</span></div></div><dl class="account-fields"><div><dt>课程账号</dt><dd>{{ session.user?.username }}</dd></div><div><dt>用户编号</dt><dd>{{ session.user?.id }}</dd></div><div><dt>所属课程</dt><dd>计算概论</dd></div><div><dt>账号身份</dt><dd>{{ session.isTeacher ? '教师账号' : '学生账号' }}</dd></div></dl><button class="button secondary" :disabled="loading || session.busy" @click="update"><RefreshCw :size="16" :class="{ spin: loading }" />{{ loading ? '正在更新' : '更新个人信息' }}</button></section><div class="account-side"><section class="panel account-safety"><ShieldCheck :size="28" :stroke-width="1.4" /><h2>安心学习，从保护账号开始</h2><p>使用公共设备时，请在离开前退出账号。如需修改账号信息或重置密码，请联系课程管理员。</p><button class="button danger-subtle" :disabled="session.busy" @click="logout"><LogOut :size="16" />{{ session.busy ? '正在退出' : '退出当前账号' }}</button></section><RouterLink to="/" class="account-back">回到课程工作台<ArrowUpRight :size="20" /></RouterLink></div></div>
  </div>
</template>
