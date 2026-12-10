<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, Eye, EyeOff, LockKeyhole, UserRound, LoaderCircle, ArrowUpRight } from 'lucide-vue-next'
import ConceptArt from '../components/ConceptArt.vue'
import { useSessionStore } from '../stores/session'
import { errorMessage } from '../api/http'
import { safeDestination } from '../router'

const session = useSessionStore()
const route = useRoute()
const router = useRouter()
const username = ref('')
const password = ref('')
const visible = ref(false)
const error = ref('')
const help = ref(false)
watch(() => session.authenticated, value => {
  if (value) void router.replace(safeDestination(route.query.redirect))
})
async function submit() {
  if (session.busy || session.restoring) return
  error.value = ''
  if (!username.value.trim() || !password.value.trim()) { error.value = '请输入账号和密码'; return }
  try {
    await session.login(username.value.trim(), password.value)
    password.value = ''
    await router.replace(safeDestination(route.query.redirect))
  } catch (cause) { error.value = errorMessage(cause) }
}
</script>

<template>
  <div class="login-shell">
    <section class="login-story" aria-label="平台介绍">
      <div class="brand"><span class="brand-symbol">C<span>·</span></span><span>知序<small>COMPUTING & BEYOND</small></span></div>
      <div class="login-story-content"><p class="eyebrow">A SPACE FOR CURIOUS MINDS</p><h1>从一个问题出发，<br />连接更大的<span>世界。</span></h1><p class="story-description">理解知识，建立连接，在实践中探索。<br />你的计算思维之旅，从这里开始。</p><ConceptArt large /></div>
      <div class="story-footer"><span>《计算概论》智能教学与实践平台</span><ArrowUpRight :size="18" /></div>
    </section>
    <main id="main-content" class="login-workspace">
      <div class="login-topnote"><span class="status-dot"></span>为学习而连接</div>
      <div class="login-form-wrap">
        <span class="login-welcome-icon"><ArrowUpRight :size="26" :stroke-width="1.5" /></span>
        <p class="eyebrow">WELCOME TO ZHIXU</p><h2>欢迎回来</h2><p class="login-subtitle">登录课程账号，继续你的学习与探索。</p>
        <form @submit.prevent="submit">
          <fieldset :disabled="session.busy || session.restoring">
            <label for="username">账号 <small>ACCOUNT</small></label>
            <div class="input-with-icon"><UserRound :size="18" /><input id="username" v-model="username" autocomplete="username" autocapitalize="none" :spellcheck="false" placeholder="请输入学生或教师账号" required /></div>
            <div class="label-row"><label for="password">密码 <small>PASSWORD</small></label><button type="button" class="text-button" :aria-expanded="help" aria-controls="account-help" @click="help = !help">忘记密码？</button></div>
            <div class="input-with-icon"><LockKeyhole :size="18" /><input id="password" v-model="password" :type="visible ? 'text' : 'password'" autocomplete="current-password" placeholder="请输入密码" required /><button type="button" class="icon-button password-toggle" :aria-label="visible ? '隐藏密码' : '显示密码'" :aria-pressed="visible" @click="visible = !visible"><EyeOff v-if="visible" :size="18" /><Eye v-else :size="18" /></button></div>
            <p v-if="help" id="account-help" class="help-note">账号由课程管理员统一分配。如忘记密码，请联系管理员协助重置。</p>
            <p v-if="error" class="error-banner" role="alert">{{ error }}</p>
            <button type="submit" class="button primary login-submit"><LoaderCircle v-if="session.busy || session.restoring" class="spin" :size="18" /><span>{{ session.busy ? '正在登录' : session.restoring ? '正在恢复登录' : '进入课程空间' }}</span><ArrowRight v-if="!session.busy" :size="18" /></button>
          </fieldset>
        </form>
        <div v-if="session.restoreError" class="restore-notice" role="status"><p>{{ session.restoreError }}</p><button class="text-button" :disabled="session.restoring" @click="session.initialize(true)">重新连接</button></div>
        <div class="login-account-note"><span class="mini-divider"></span><p>学生与教师共用此入口<br /><span>登录后将自动进入对应的课程空间</span></p></div>
      </div>
      <footer class="login-footer"><span>学有所思 · 思有所行</span><span>ZHIXU / 知序</span></footer>
    </main>
  </div>
</template>
