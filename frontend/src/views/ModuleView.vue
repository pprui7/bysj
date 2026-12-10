<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import { Search, RefreshCw, ChevronLeft, ChevronRight, ArrowUpRight, X, LoaderCircle } from 'lucide-vue-next'
import type { PlatformModule } from '../config/modules'
import type { ResourceItem } from '../types'
import { endpoints } from '../api/endpoints'
import { loadResources } from '../api/platform'
import { errorMessage } from '../api/http'
import EmptyState from '../components/EmptyState.vue'

const props = defineProps<{ module: PlatformModule }>()
const search = ref('')
const query = ref('')
const page = ref(1)
const size = 12
const total = ref(0)
const items = ref<ResourceItem[]>([])
const selected = ref<ResourceItem | null>(null)
const loading = ref(false)
const error = ref('')
let controller: AbortController | undefined
let sequence = 0
async function load() {
  controller?.abort()
  controller = new AbortController()
  const current = ++sequence
  loading.value = true
  error.value = ''
  selected.value = null
  try {
    const result = await loadResources(props.module.id, { page: page.value, size, q: query.value }, controller.signal)
    if (current !== sequence) return
    items.value = result.items
    total.value = result.total
  } catch (cause) {
    if (current === sequence && !(cause instanceof DOMException && cause.name === 'AbortError')) error.value = errorMessage(cause)
  } finally { if (current === sequence) loading.value = false }
}
function find() { query.value = search.value.trim(); page.value = 1; void load() }
function navigatePage(direction: number) { page.value += direction; void load() }
watch(() => props.module.id, () => { search.value = ''; query.value = ''; page.value = 1; items.value = []; void load() }, { immediate: true })
onBeforeUnmount(() => { sequence++; controller?.abort() })
</script>

<template>
  <div>
    <div class="page-heading"><div><p class="eyebrow">{{ module.eyebrow }}</p><h1>{{ module.title }}</h1><p>{{ module.description }}</p></div><span class="page-heading-icon"><component :is="module.icon" :size="30" :stroke-width="1.3" /></span></div>
    <section class="panel resources-panel">
      <div class="resource-toolbar"><div class="content-tab">全部内容 <span v-if="endpoints.modules[module.id]">{{ total }}</span></div><div class="resource-tools"><form class="search-input" @submit.prevent="find"><Search :size="17" /><input v-model="search" :disabled="!endpoints.modules[module.id]" aria-label="搜索章节或内容" placeholder="搜索章节或内容" /><button type="submit" class="text-button" :disabled="!endpoints.modules[module.id] || loading">搜索</button></form><button class="icon-button" aria-label="刷新列表" :disabled="loading" @click="load"><RefreshCw :size="18" :class="{ spin: loading }" /></button></div></div>
      <div v-if="loading" class="loading-state" role="status"><LoaderCircle class="spin" :size="25" /><p>正在加载课程内容</p></div>
      <div v-else-if="error" class="content-error" role="alert"><p>{{ error }}</p><button class="button secondary" @click="load">重新加载</button></div>
      <template v-else-if="items.length">
        <div class="resource-list"><button v-for="item in items" :key="item.id" class="resource-item" @click="selected = item"><span class="resource-item-icon"><component :is="module.icon" :size="22" /></span><span class="resource-item-copy"><span class="resource-chapter">{{ item.chapter || module.title }}</span><strong>{{ item.title }}</strong><span>{{ item.description || '查看内容详情' }}</span></span><span v-if="item.status" class="soft-badge">{{ item.status }}</span><ArrowUpRight :size="18" /></button></div>
        <div class="pagination"><span>共 {{ total }} 项内容</span><div><button class="icon-button" :disabled="page === 1" aria-label="上一页" @click="navigatePage(-1)"><ChevronLeft :size="18" /></button><span>{{ page }}</span><button class="icon-button" :disabled="page * size >= total" aria-label="下一页" @click="navigatePage(1)"><ChevronRight :size="18" /></button></div></div>
      </template>
      <EmptyState v-else :title="query ? '没有找到相关内容' : module.emptyTitle" :description="query ? '试试其他关键词，或清空搜索查看全部内容。' : module.emptyDescription"><button v-if="query" class="button secondary" @click="search = ''; find()">清空搜索</button></EmptyState>
    </section>
    <section v-if="selected" class="panel resource-detail" aria-live="polite"><div class="panel-heading"><h2>{{ selected.title }}</h2><button class="icon-button" aria-label="关闭详情" @click="selected = null"><X :size="18" /></button></div><p>{{ selected.description || '该内容暂无详细说明。' }}</p><dl><template v-if="selected.chapter"><dt>所属章节</dt><dd>{{ selected.chapter }}</dd></template><template v-if="selected.updatedAt"><dt>更新时间</dt><dd>{{ selected.updatedAt }}</dd></template></dl></section>
    <div class="module-bottom-note"><span class="status-dot"></span><p>{{ module.id === 'homework' || module.id === 'reports' || module.id === 'review' ? '智能辅助，教师终审。每一份最终评价，都以教师确认为准。' : '围绕课程内容，循序探索。知识与反馈，始终有据可依。' }}</p><span>COMPUTING & BEYOND</span></div>
  </div>
</template>
