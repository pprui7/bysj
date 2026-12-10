<script setup lang="ts">
import { nextTick, onBeforeUnmount, ref } from 'vue'
import { ArrowUp, BookOpen, CornerDownLeft, LoaderCircle, MessagesSquare, Plus, Sparkles } from 'lucide-vue-next'
import { endpoints } from '../api/endpoints'
import { askCourse } from '../api/platform'
import { errorMessage } from '../api/http'
import type { Citation } from '../types'

interface Message { role: 'user' | 'assistant'; content: string; sources?: Citation[] }
const messages = ref<Message[]>([])
const question = ref('')
const pendingQuestion = ref('')
const busy = ref(false)
const error = ref('')
const conversation = ref<HTMLElement>()
const available = Boolean(endpoints.ask)
const suggestions = ['如何建立计算思维？', '怎样理解算法的基本特征？', '帮我梳理一个章节的知识联系']
let controller: AbortController | undefined
async function scroll() { await nextTick(); conversation.value?.scrollTo({ top: conversation.value.scrollHeight, behavior: 'smooth' }) }
async function submit() {
  const content = question.value.trim()
  if (!available || !content || busy.value) return
  busy.value = true
  pendingQuestion.value = content
  error.value = ''
  controller = new AbortController()
  void scroll()
  try {
    const reply = await askCourse(content, messages.value.map(({ role, content }) => ({ role, content })), controller.signal)
    messages.value.push({ role: 'user', content }, {
      role: 'assistant', content: reply.answer, sources: reply.sources,
    })
    question.value = ''
  } catch (cause) {
    if (!(cause instanceof DOMException && cause.name === 'AbortError')) error.value = errorMessage(cause)
  } finally { busy.value = false; pendingQuestion.value = ''; void scroll() }
}
function newConversation() { messages.value = []; question.value = ''; error.value = '' }
onBeforeUnmount(() => controller?.abort())
</script>

<template>
  <div class="assistant-page">
    <div class="page-heading"><div><p class="eyebrow">THINK TOGETHER, LEARN DEEPER</p><h1>课程问答</h1><p>从一个好问题开始，把知识想得更明白。</p></div><button class="button secondary" :disabled="busy || !messages.length" @click="newConversation"><Plus :size="17" />新的对话</button></div>
    <section class="panel chat-panel">
      <div class="chat-topline"><span><span class="assistant-avatar"><Sparkles :size="17" /></span>知序课程助教</span><span class="quiet-label"><span class="status-dot" :class="{ muted: !available }"></span>{{ available ? '依据课程材料回答' : '课程助教准备中' }}</span></div>
      <div ref="conversation" class="chat-conversation" aria-live="polite" aria-relevant="additions text">
        <div v-if="!messages.length && !pendingQuestion" class="chat-welcome"><span class="chat-welcome-symbol"><MessagesSquare :size="37" :stroke-width="1.25" /></span><p class="eyebrow">A LITTLE CURIOSITY GOES A LONG WAY</p><h2>今天，有什么想一起探索？</h2><p>{{ available ? '提出课程中的疑问，我们一起从材料中寻找答案。' : '课程材料准备好后，我会陪你梳理概念、理解知识，并为每个回答标注来源。' }}</p><div class="question-suggestions"><button v-for="suggestion in suggestions" :key="suggestion" @click="question = suggestion"><span>{{ suggestion }}</span><CornerDownLeft :size="15" /></button></div></div>
        <div v-for="(message, index) in messages" :key="index" class="chat-message" :class="message.role"><span class="message-label">{{ message.role === 'user' ? '你' : '知序助教' }}</span><p>{{ message.content }}</p><div v-if="message.sources?.length" class="citations"><span><BookOpen :size="14" />材料来源</span><details v-for="(source, sourceIndex) in message.sources" :key="sourceIndex"><summary>{{ sourceIndex + 1 }}. {{ source.title }} <small>{{ source.location }}</small></summary><p>{{ source.excerpt || '请根据标注位置查阅课程材料。' }}</p></details></div></div>
        <template v-if="busy"><div class="chat-message user"><span class="message-label">你</span><p>{{ pendingQuestion }}</p></div><div class="chat-thinking" role="status"><LoaderCircle class="spin" :size="17" />正在查阅课程材料…</div></template>
      </div>
      <div class="chat-input-area"><p v-if="error" class="error-banner" role="alert">{{ error }}，可以重新发送。</p><form class="chat-composer" @submit.prevent="submit"><textarea v-model="question" aria-label="课程问题" maxlength="4000" :disabled="busy" rows="2" placeholder="写下你的问题，让理解再进一步…" @keydown.enter.exact.prevent="submit"></textarea><div><span>{{ available ? 'Enter 发送 · Shift + Enter 换行' : '助教开放后，即可发送问题' }}</span><button class="send-button" :disabled="!available || busy || !question.trim()" aria-label="发送问题"><LoaderCircle v-if="busy" class="spin" :size="19" /><ArrowUp v-else :size="20" /></button></div></form><p class="chat-disclaimer">回答以课程材料为依据；材料未覆盖时会明确说明。请结合来源理解与判断。</p></div>
    </section>
  </div>
</template>
