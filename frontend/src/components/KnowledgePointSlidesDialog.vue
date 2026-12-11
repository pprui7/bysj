<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { Maximize2, Minimize2, X } from 'lucide-vue-next'
import { init } from 'pptx-preview'
import { errorMessage } from '../api/http'
import { downloadCoursePptx, loadCourseSlides, type CourseSlides } from '../api/knowledgeGraph'

const props = defineProps<{ knowledgePointId: number; knowledgePointName: string }>()
const emit = defineEmits<{ close: [] }>()
const mountPoint = ref<HTMLElement | null>(null)
const canvasViewport = ref<HTMLElement | null>(null)
const panel = ref<HTMLElement | null>(null)
const isFullscreen = ref(false)
const fallbackFullscreen = ref(false)
const pages = ref<number[]>([])
const sourceFiles = ref<CourseSlides['sourceFiles']>([])
const activeSourceFile = ref('')
const activePage = ref<number | null>(null)
const slideCount = ref<number | null>(null)
const loading = ref(true)
const error = ref('')
const notice = ref('')
const pageLabel = computed(() => activePage.value == null ? '' : `第 ${activePage.value} 页`)
let controller: AbortController | undefined
let previewer: ReturnType<typeof init> | undefined
let selectionId = 0
let renderRequest = 0
let loadedFile: ArrayBuffer | null = null

async function renderSlides(file: ArrayBuffer, selection: number) {
  if (!mountPoint.value) return
  const request = ++renderRequest
  const pageToRestore = activePage.value ?? pages.value[0] ?? 1
  previewer?.destroy()
  mountPoint.value.innerHTML = ''
  const viewportWidth = canvasViewport.value?.clientWidth ?? mountPoint.value.clientWidth
  let renderWidth = Math.max(280, viewportWidth)
  previewer = init(mountPoint.value, { width: renderWidth, mode: 'list' })
  await previewer.load(file)
  if (selection !== selectionId || request !== renderRequest || !previewer || !mountPoint.value) return
  if (isFullscreen.value && canvasViewport.value) {
    const pageRatio = previewer.pptx.width / previewer.pptx.height
    const fitWidth = Math.min(viewportWidth, canvasViewport.value.clientHeight * pageRatio) * 0.96
    if (fitWidth > 0 && fitWidth < renderWidth) {
      previewer.destroy()
      mountPoint.value.innerHTML = ''
      renderWidth = fitWidth
      previewer = init(mountPoint.value, { width: renderWidth, mode: 'list' })
      await previewer.load(file)
      if (selection !== selectionId || request !== renderRequest || !previewer || !mountPoint.value) return
    }
  }
  mountPoint.value.style.setProperty('--kg-ppt-render-width', `${renderWidth}px`)
  mountPoint.value.style.setProperty('--kg-ppt-aspect-ratio', `${previewer.pptx.width} / ${previewer.pptx.height}`)
  mountPoint.value.style.setProperty('--kg-ppt-page-width', `${previewer.pptx.width}px`)
  mountPoint.value.style.setProperty('--kg-ppt-page-height', `${previewer.pptx.height}px`)
  slideCount.value = previewer.slideCount
  pages.value = pages.value.filter(page => page <= previewer!.slideCount)
  if (!pages.value.length) {
    notice.value = `记录的页码超出课件页数（${previewer.slideCount} 页）。`
    return
  }
  for (const page of pages.value) previewer.htmlRender.renderSlide(page - 1)
  const targetPage = pages.value.includes(pageToRestore) ? pageToRestore : pages.value[0]
  activePage.value = targetPage
  requestAnimationFrame(() => showPage(targetPage))
}

function rerenderAfterResize() {
  if (!loadedFile) return
  const selection = selectionId
  requestAnimationFrame(() => requestAnimationFrame(() => {
    if (loadedFile && selection === selectionId) {
      void renderSlides(loadedFile, selection).catch(cause => {
        if (selection === selectionId) error.value = errorMessage(cause)
      })
    }
  }))
}

async function toggleFullscreen() {
  if (!panel.value) return
  if (document.fullscreenElement === panel.value) {
    await document.exitFullscreen()
    return
  }
  if (fallbackFullscreen.value) {
    fallbackFullscreen.value = false
    isFullscreen.value = false
    return
  }
  if (document.fullscreenElement) await document.exitFullscreen()
  if (panel.value.requestFullscreen) {
    try {
      await panel.value.requestFullscreen()
      return
    } catch {
      // Fall back to a fixed overlay when browser fullscreen is unavailable.
    }
  }
  fallbackFullscreen.value = true
  isFullscreen.value = true
  rerenderAfterResize()
}

function syncFullscreen() {
  const next = document.fullscreenElement === panel.value
  if (isFullscreen.value !== next) rerenderAfterResize()
  isFullscreen.value = next
  if (next) fallbackFullscreen.value = false
}

function showPage(page: number) {
  if (!previewer || page < 1 || page > (slideCount.value ?? 0) || !mountPoint.value || !canvasViewport.value) return
  const slide = mountPoint.value.querySelector<HTMLElement>(`.pptx-preview-slide-wrapper-${page - 1}`)
  if (!slide) return
  activePage.value = page
  const top = slide.getBoundingClientRect().top - canvasViewport.value.getBoundingClientRect().top + canvasViewport.value.scrollTop
  canvasViewport.value.scrollTo({ top, behavior: 'smooth' })
}

function syncActivePage() {
  if (!mountPoint.value || !canvasViewport.value) return
  const viewport = canvasViewport.value.getBoundingClientRect()
  const anchor = viewport.top + Math.min(viewport.height / 2, 180)
  let current: number | null = null
  let distance = Number.POSITIVE_INFINITY
  for (const page of pages.value) {
    const slide = mountPoint.value.querySelector<HTMLElement>(`.pptx-preview-slide-wrapper-${page - 1}`)
    if (!slide) continue
    const rect = slide.getBoundingClientRect()
    const offset = anchor < rect.top ? rect.top - anchor : anchor > rect.bottom ? anchor - rect.bottom : 0
    if (offset < distance) { distance = offset; current = page }
  }
  if (current != null) activePage.value = current
}

async function selectSourceFile(sourceFile: string) {
  controller?.abort()
  controller = new AbortController()
  const current = ++selectionId
  loadedFile = null
  activeSourceFile.value = sourceFile
  const selected = sourceFiles.value.find(item => item.sourceFile === sourceFile)
  pages.value = [...new Set(selected?.pages ?? [])].filter(page => Number.isInteger(page) && page > 0).sort((a, b) => a - b)
  activePage.value = null
  slideCount.value = null
  notice.value = ''
  error.value = ''
  loading.value = true
  try {
    if (!pages.value.length) {
      notice.value = '这个来源文件没有有效的关联页码。'
      return
    }
    const file = await downloadCoursePptx(sourceFile, controller.signal)
    if (current !== selectionId || !mountPoint.value) return
    loadedFile = file
    await renderSlides(file, current)
  } catch (cause) {
    if (current === selectionId && !(cause instanceof DOMException && cause.name === 'AbortError')) error.value = errorMessage(cause)
  } finally { if (current === selectionId) loading.value = false }
}

async function loadSlides() {
  controller = new AbortController()
  loading.value = true
  try {
    const slides = await loadCourseSlides(props.knowledgePointId, controller.signal)
    sourceFiles.value = slides.sourceFiles
    if (!sourceFiles.value.length) {
      notice.value = 'course_chunks 中暂无这个知识点的来源文件记录。'
      return
    }
    await selectSourceFile(sourceFiles.value[0].sourceFile)
  } catch (cause) {
    if (!(cause instanceof DOMException && cause.name === 'AbortError')) error.value = errorMessage(cause)
  } finally { if (sourceFiles.value.length === 0) loading.value = false }
}

function onKeydown(event: KeyboardEvent) {
  const position = pages.value.indexOf(activePage.value ?? pages.value[0])
  if (event.key === 'Escape') emit('close')
  else if (event.key === 'ArrowDown' || event.key === 'PageDown') {
    event.preventDefault()
    const page = pages.value[Math.min(pages.value.length - 1, position + 1)]
    if (page !== undefined) showPage(page)
  } else if (event.key === 'ArrowUp' || event.key === 'PageUp') {
    event.preventDefault()
    const page = pages.value[Math.max(0, position - 1)]
    if (page !== undefined) showPage(page)
  }
}

onMounted(() => { void loadSlides(); document.addEventListener('fullscreenchange', syncFullscreen) })
onBeforeUnmount(() => { selectionId++; renderRequest++; loadedFile = null; controller?.abort(); previewer?.destroy(); document.removeEventListener('fullscreenchange', syncFullscreen) })
</script>

<template>
  <aside ref="panel" class="kg-ppt-panel" :class="{ 'is-fullscreen': fallbackFullscreen }" aria-label="知识点课件">
    <header class="kg-ppt-header">
      <div class="kg-ppt-title"><span>课件页面</span><h2>{{ knowledgePointName }}</h2><small>知识点 ID {{ knowledgePointId }}</small></div>
      <div class="kg-ppt-actions">
        <button class="kg-ppt-close" :aria-label="isFullscreen ? '退出课件全屏' : '课件全屏'" :title="isFullscreen ? '退出全屏' : '全屏显示课件'" @click="toggleFullscreen"><Minimize2 v-if="isFullscreen" :size="17" /><Maximize2 v-else :size="17" /></button>
        <button class="kg-ppt-close" aria-label="关闭课件面板" title="关闭" @click="emit('close')"><X :size="19" /></button>
      </div>
    </header>
    <div v-if="sourceFiles.length" class="kg-ppt-source-files" aria-label="来源文件">
      <span>来源文件</span><button v-for="item in sourceFiles" :key="item.sourceFile" :class="{ active: activeSourceFile === item.sourceFile }" @click="selectSourceFile(item.sourceFile)">{{ item.sourceFile }}</button>
    </div>
    <div v-if="pages.length" class="kg-ppt-pages" aria-label="知识点关联页码">
      <span>关联页</span><button v-for="page in pages" :key="page" :class="{ active: activePage === page }" :disabled="loading || !slideCount" @click="showPage(page)">{{ page }}</button>
      <small v-if="activePage && slideCount">{{ pageLabel }} / 共 {{ slideCount }} 页</small>
    </div>
    <div ref="canvasViewport" class="kg-ppt-canvas-wrap" tabindex="0" aria-label="课件页面列表，滚动查看关联幻灯片" @scroll.passive="syncActivePage" @keydown="onKeydown">
      <div v-if="loading" class="kg-ppt-state"><span class="kg-spinner"></span><strong>正在打开课件</strong><small>读取来源文件及知识点对应的幻灯片…</small></div>
      <div v-else-if="error || notice" class="kg-ppt-state"><strong>{{ error ? '课件暂时无法显示' : '没有可预览页面' }}</strong><small>{{ error || notice }}</small></div>
      <div ref="mountPoint" class="kg-ppt-canvas" :class="{ ready: !loading && !error && !notice }"></div>
    </div>
    <footer class="kg-ppt-footer"><span>滚动查看关联幻灯片</span><span>{{ activePage ? `${pageLabel} / ${pages.length} 个关联页` : '' }}</span></footer>
  </aside>
</template>
