<script setup lang="ts">
import { computed, defineAsyncComponent, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { BookOpen, ChevronDown, ChevronRight, CircleHelp, Layers3, PanelLeftOpen, PanelRightClose, PanelRightOpen, Search, X } from 'lucide-vue-next'
import { errorMessage } from '../api/http'
import { loadKnowledgeGraph, type GraphEdge, type GraphNode, type KnowledgeGraphData } from '../api/knowledgeGraph'
import KnowledgeGraphCanvas from '../components/KnowledgeGraphCanvas.vue'
import '../styles/knowledge-graph.css'

const KnowledgePointSlidesDialog = defineAsyncComponent(() => import('../components/KnowledgePointSlidesDialog.vue'))

const graphData = ref<KnowledgeGraphData>({ nodes: [], edges: [] })
const query = ref('')
const catalogCollapsed = ref(localStorage.getItem('knowledge-graph-catalog-collapsed') === 'true')
const activeChapter = ref<number | null>(null)
const expandedTree = ref(new Set<string>())
const collapsedIds = ref<string[]>([])
const enabledKinds = ref(['contains', 'prerequisite', 'related'])
const selectedId = ref<string | null>(null)
const detailsCollapsed = ref(false)
const slidesKnowledgePointId = ref<number | null>(null)
const loading = ref(true)
const error = ref('')
const canvas = ref<InstanceType<typeof KnowledgeGraphCanvas> | null>(null)
let controller: AbortController | undefined
let requestId = 0

watch(catalogCollapsed, collapsed => localStorage.setItem('knowledge-graph-catalog-collapsed', String(collapsed)))

const chapters = computed(() => graphData.value.nodes.filter(node => node.nodeType === 'CHAPTER'))
const index = computed(() => new Map(graphData.value.nodes.map(node => [node.id, node])))
const sectionsFor = (chapter: GraphNode) => graphData.value.nodes.filter(node => node.nodeType === 'SECTION' && node.chapterId === chapter.chapterId)
const pointsFor = (section: GraphNode) => graphData.value.nodes.filter(node => node.nodeType === 'KNOWLEDGE_POINT' && node.sectionId === section.sectionId)
const hits = computed(() => query.value.trim() ? graphData.value.nodes.filter(node => node.name.toLocaleLowerCase().includes(query.value.trim().toLocaleLowerCase())) : [])
const selectedNode = computed(() => graphData.value.nodes.find(node => node.id === selectedId.value) || null)
const stats = computed(() => ({
  chapters: chapters.value.length,
  sections: graphData.value.nodes.filter(node => node.nodeType === 'SECTION').length,
  points: graphData.value.nodes.filter(node => node.nodeType === 'KNOWLEDGE_POINT').length,
  relations: graphData.value.edges.filter(edge => edge.edgeType !== 'CONTAINS').length,
  nodes: graphData.value.nodes.length,
  contains: graphData.value.edges.filter(edge => edge.edgeType === 'CONTAINS').length,
  prerequisites: graphData.value.edges.filter(edge => edge.edgeType === 'PREREQUISITE').length,
  related: graphData.value.edges.filter(edge => edge.edgeType === 'RELATED').length,
}))
const selectedLinks = computed(() => {
  if (!selectedNode.value) return []
  return graphData.value.edges.filter(edge => edge.source === selectedId.value || edge.target === selectedId.value).map(edge => {
    const otherId = edge.source === selectedId.value ? edge.target : edge.source
    const node = index.value.get(otherId)
    if (!node) return null
    const direction = edge.edgeType === 'PREREQUISITE' ? edge.target === selectedId.value ? '先修知识' : '后续知识' : edge.edgeType === 'RELATED' ? '关联知识' : edge.target === selectedId.value ? (node.nodeType === 'CHAPTER' ? '所属章节' : '所属小节') : (node.nodeType === 'SECTION' ? '包含小节' : '包含知识点')
    return { edge, node, direction }
  }).filter((item): item is { edge: GraphEdge; node: GraphNode; direction: string } => Boolean(item))
})
const chapterNumber = (node: GraphNode) => String(node.chapterId || '').padStart(2, '0')
const nodeLabel = (node: GraphNode) => node.nodeType === 'CHAPTER' ? '章' : node.nodeType === 'SECTION' ? '节' : '知识点'
const chapterColor = (chapterId: number | null) => {
  const position = chapters.value.findIndex(chapter => chapter.chapterId === chapterId)
  return ['#68896a', '#7195b0', '#b19b62', '#947fa9', '#729f98', '#b98572', '#7d96ad', '#9eaa71'][(Math.max(0, position) % 8)]
}

async function load() {
  controller?.abort()
  controller = new AbortController()
  const current = ++requestId
  loading.value = true
  error.value = ''
  try {
    const data = await loadKnowledgeGraph(controller.signal)
    if (current !== requestId) return
    if (!data || !Array.isArray(data.nodes) || !Array.isArray(data.edges)) throw new Error('知识图谱数据格式不正确')
    graphData.value = data
    activeChapter.value = activeChapter.value && data.nodes.some(node => node.nodeType === 'CHAPTER' && node.chapterId === activeChapter.value) ? activeChapter.value : null
    selectedId.value = data.nodes.some(node => node.id === selectedId.value) ? selectedId.value : null
    expandedTree.value = new Set([...expandedTree.value].filter(id => data.nodes.some(node => node.id === id)))
    collapsedIds.value = collapsedIds.value.filter(id => data.nodes.some(node => node.id === id))
  } catch (cause) {
    if (current === requestId && !(cause instanceof DOMException && cause.name === 'AbortError')) {
      error.value = errorMessage(cause)
    }
  } finally { if (current === requestId) loading.value = false }
}

function toggleExpanded(id: string) {
  const next = new Set(expandedTree.value)
  next.has(id) ? next.delete(id) : next.add(id)
  expandedTree.value = next
}
function toggleCollapsed(id: string) {
  collapsedIds.value = collapsedIds.value.includes(id) ? collapsedIds.value.filter(value => value !== id) : [...collapsedIds.value, id]
  if (selectedId.value === id) selectedId.value = null
}
function chooseChapter(chapter: GraphNode | null) {
  activeChapter.value = chapter?.chapterId ?? null
  selectedId.value = null
  if (chapter) {
    collapsedIds.value = collapsedIds.value.filter(id => id !== chapter.id)
    expandedTree.value = new Set([...expandedTree.value, chapter.id])
  }
  void nextFrameFit()
}
async function chooseNode(id: string) {
  const node = index.value.get(id)
  if (!node) return
  detailsCollapsed.value = false
  if (activeChapter.value && activeChapter.value !== node.chapterId) activeChapter.value = node.chapterId
  selectedId.value = id
  slidesKnowledgePointId.value = node.nodeType === 'KNOWLEDGE_POINT' ? Number(id.slice(2)) : null
  let parent = node.nodeType === 'KNOWLEDGE_POINT' ? `S:${node.sectionId}` : node.nodeType === 'SECTION' ? `C:${node.chapterId}` : null
  const expanded = new Set(expandedTree.value)
  const ancestors = new Set<string>()
  while (parent) {
    expanded.add(parent)
    ancestors.add(parent)
    parent = index.value.get(parent)?.nodeType === 'SECTION' ? `C:${index.value.get(parent)?.chapterId}` : null
  }
  expandedTree.value = expanded
  collapsedIds.value = collapsedIds.value.filter(value => !ancestors.has(value))
  await nextTick()
  canvas.value?.focus(id)
}
function clearSelection() { selectedId.value = null; slidesKnowledgePointId.value = null }
function toggleKind(kind: string) {
  enabledKinds.value = enabledKinds.value.includes(kind) ? enabledKinds.value.filter(value => value !== kind) : [...enabledKinds.value, kind]
}
function nextFrameFit() { requestAnimationFrame(() => canvas.value?.fit()) }
function relationName(type: string) { return type === 'CONTAINS' ? '包含' : type === 'PREREQUISITE' ? '先修' : '关联' }

onMounted(load)
onBeforeUnmount(() => { requestId++; controller?.abort() })
</script>

<template>
  <section class="kg-page">
    <div class="kg-page-heading">
      <div><div class="kg-eyebrow">EXPLORE THE CONNECTIONS</div><h1>看见知识之间的联系<span>.</span></h1><p>从章节脉络出发，探索每一个知识点的前置基础与延伸。</p></div>
    </div>

    <div class="kg-layout" :class="{ 'is-catalog-collapsed': catalogCollapsed }">
      <aside class="kg-catalog" :class="{ 'is-collapsed': catalogCollapsed }" aria-label="课程目录">
        <div v-if="catalogCollapsed" class="kg-catalog-collapsed-control"><button class="kg-icon-button" aria-label="展开课程目录" title="展开课程目录" @click="catalogCollapsed = false"><PanelLeftOpen :size="16" /><span>目录</span></button></div>
        <template v-else>
        <div class="kg-catalog-head"><span>课程目录</span><div><b>{{ String(chapters.length).padStart(2, '0') }}</b><button class="kg-icon-button" aria-label="收起课程目录" title="收起课程目录" @click="catalogCollapsed = true"><PanelLeftOpen :size="15" /></button></div></div>
        <label class="kg-search"><Search :size="15" /><input v-model="query" type="search" aria-label="搜索章、节或知识点" placeholder="搜索章、节或知识点" autocomplete="off" /><button v-if="query" aria-label="清空搜索" @click="query = ''"><X :size="14" /></button></label>
        <div v-if="query" class="kg-search-results">
          <button v-for="node in hits" :key="node.id" class="kg-search-result" @click="chooseNode(node.id)"><span>{{ node.name }}</span><small>{{ nodeLabel(node) }} · {{ node.chapterName }}<template v-if="node.sectionName"> / {{ node.sectionName }}</template></small></button>
          <p v-if="!hits.length" class="kg-tree-empty">没有找到匹配的节点。</p>
        </div>
        <div v-else class="kg-tree">
          <div v-for="chapter in chapters" :key="chapter.id" class="kg-chapter-group" :style="{ '--chapter-color': chapterColor(chapter.chapterId) }">
            <div class="kg-chapter-row" :class="{ active: activeChapter === chapter.chapterId }">
              <button class="kg-tree-toggle" :aria-label="`${expandedTree.has(chapter.id) ? '收起' : '展开'}${chapter.name}`" :aria-expanded="expandedTree.has(chapter.id)" @click="toggleExpanded(chapter.id)"><ChevronDown v-if="expandedTree.has(chapter.id)" :size="14" /><ChevronRight v-else :size="14" /></button>
              <button class="kg-chapter-button" @click="chooseChapter(activeChapter === chapter.chapterId ? null : chapter)"><span class="kg-chapter-number">{{ chapterNumber(chapter) }}</span><span class="kg-chapter-name">{{ chapter.name.replace(/^第\s*\d+\s*章\s*/, '') }}</span><span class="kg-chapter-count">{{ sectionsFor(chapter).length }}</span></button>
              <button class="kg-collapse" :aria-label="`${collapsedIds.includes(chapter.id) ? '展开' : '折叠'}图中${chapter.name}`" :title="collapsedIds.includes(chapter.id) ? '展开子节点' : '折叠子节点'" @click="toggleCollapsed(chapter.id)"><Layers3 :size="13" /></button>
            </div>
            <div v-if="expandedTree.has(chapter.id)" class="kg-chapter-children">
              <template v-for="section in sectionsFor(chapter)" :key="section.id">
                <div class="kg-section-row">
                  <button class="kg-tree-toggle" :aria-label="`${expandedTree.has(section.id) ? '收起' : '展开'}${section.name}`" :aria-expanded="expandedTree.has(section.id)" @click="toggleExpanded(section.id)"><ChevronDown v-if="expandedTree.has(section.id)" :size="13" /><ChevronRight v-else :size="13" /></button>
                  <button class="kg-section-button" :class="{ selected: selectedId === section.id }" @click="chooseNode(section.id)">{{ section.name }}</button>
                </div>
                <div v-if="expandedTree.has(section.id)" class="kg-point-list">
                  <button v-for="point in pointsFor(section)" :key="point.id" class="kg-point-row" :class="{ selected: selectedId === point.id }" :aria-current="selectedId === point.id ? 'true' : undefined" @click="chooseNode(point.id)">{{ point.name }}</button>
                </div>
              </template>
            </div>
          </div>
        </div>
        <div class="kg-catalog-footer"><i></i><span>从课程数据库读取<small>刷新可获取最新图谱</small></span></div>
        </template>
      </aside>

      <main class="kg-main">
        <div v-if="error" class="kg-error" role="alert"><CircleHelp :size="17" />{{ error }}<button @click="load">重试</button></div>
        <div class="kg-graph-workspace" :class="{ 'has-ppt': slidesKnowledgePointId && selectedNode?.nodeType === 'KNOWLEDGE_POINT' }">
        <section class="kg-graph-card" aria-label="交互知识图谱">
          <div class="kg-graph-toolbar">
            <div class="kg-filter-bar"><span class="kg-filter-title">关系</span><label><input type="checkbox" :checked="enabledKinds.includes('contains')" @change="toggleKind('contains')"><i class="kg-line-key contains"></i>包含</label><label><input type="checkbox" :checked="enabledKinds.includes('prerequisite')" @change="toggleKind('prerequisite')"><i class="kg-line-key prerequisite"></i>先修 <span>→</span></label><label><input type="checkbox" :checked="enabledKinds.includes('related')" @change="toggleKind('related')"><i class="kg-line-key related"></i>关联</label><span class="kg-filter-separator"></span><span class="kg-node-legend"><i class="chapter"></i>章 <i class="section"></i>节 <i class="knowledge"></i>知识点</span></div>
            <div class="kg-view-actions"><button @click="chooseChapter(null)">全部课程</button><button @click="collapsedIds = []; void nextFrameFit()">展开全部</button><button @click="canvas?.reset()">重置布局</button></div>
          </div>
          <div class="kg-stage-wrap">
            <KnowledgeGraphCanvas v-if="!loading && graphData.nodes.length" ref="canvas" :nodes="graphData.nodes" :edges="graphData.edges" :chapter-id="activeChapter" :collapsed-ids="collapsedIds" :enabled-kinds="enabledKinds" :selected-id="selectedId" @select="chooseNode" @clear="clearSelection" />
            <div v-if="loading" class="kg-canvas-state" role="status"><span class="kg-spinner"></span><strong>正在构建知识图谱</strong><small>读取章节、知识点与关系…</small></div>
            <div v-else-if="!graphData.nodes.length && !error" class="kg-canvas-state"><span class="kg-empty-symbol">◇</span><strong>还没有可展示的课程</strong><small>请检查课程数据，然后刷新页面</small></div>
            <aside v-if="selectedNode" class="kg-details" :class="{ 'is-collapsed': detailsCollapsed }" aria-label="节点详情" aria-live="polite">
              <div v-if="detailsCollapsed" class="kg-details-collapsed"><button class="kg-details-toggle" aria-label="展开节点详情" title="展开节点详情" aria-expanded="false" @click="detailsCollapsed = false"><PanelRightOpen :size="16" /></button></div>
              <template v-else>
              <div class="kg-detail-top"><div class="kg-detail-overline"><span class="kg-type-badge">{{ nodeLabel(selectedNode) }}</span><div class="kg-detail-controls"><button class="kg-detail-toggle" aria-label="收起节点详情" title="收起节点详情" aria-expanded="true" @click="detailsCollapsed = true"><PanelRightClose :size="15" /></button><button class="kg-detail-close" aria-label="关闭节点详情" @click="clearSelection">×</button></div></div><h2>{{ selectedNode.name }}</h2><div class="kg-detail-path">{{ selectedNode.chapterName }}<template v-if="selectedNode.sectionName"> / {{ selectedNode.sectionName }}</template></div><div class="kg-detail-meta"><span>ID {{ selectedNode.id.replace(/^\D+/, '') }}</span><span>第 {{ selectedNode.nodeType === 'CHAPTER' ? 1 : selectedNode.nodeType === 'SECTION' ? 2 : 3 }} 层节点</span></div></div>
              <div class="kg-detail-body"><section class="kg-detail-section"><h3>直接联系 <small>{{ selectedLinks.length }}</small></h3><button v-for="item in selectedLinks" :key="item.edge.id" class="kg-detail-link" @click="chooseNode(item.node.id)"><span><small>{{ item.direction }}</small>{{ item.node.name }}</span><span>{{ relationName(item.edge.edgeType) }} ↗</span></button><div v-if="!selectedLinks.length" class="kg-detail-empty">暂无直接联系</div></section></div>
              <div class="kg-detail-footer"><button @click="canvas?.focus(selectedNode.id)">定位此节点</button><button v-if="selectedNode.nodeType === 'KNOWLEDGE_POINT'" @click="slidesKnowledgePointId = Number(selectedNode.id.slice(2))"><BookOpen :size="12" />查看课件</button><button v-if="selectedNode.nodeType !== 'KNOWLEDGE_POINT'" @click="toggleCollapsed(selectedNode.id)">{{ collapsedIds.includes(selectedNode.id) ? '展开子节点' : '折叠子节点' }}</button></div>
              </template>
            </aside>
          </div>
          <footer class="kg-graph-footer"><span><i></i>{{ stats.nodes }} 节点 · {{ stats.contains }} 包含 · {{ stats.prerequisites }} 先修 · {{ stats.related }} 关联</span><span>拖动画布移动 · 滚轮缩放 · 点击节点探索</span></footer>
        <KnowledgePointSlidesDialog
          v-if="slidesKnowledgePointId && selectedNode?.nodeType === 'KNOWLEDGE_POINT'"
          :key="slidesKnowledgePointId"
          :knowledge-point-id="slidesKnowledgePointId"
          :knowledge-point-name="selectedNode.name"
          @close="slidesKnowledgePointId = null"
        />
        </section>
        </div>
        <div class="kg-page-footer"><span>知识从来不是孤立的。</span><span>COURSE ATLAS <b>/</b> 知识之间</span></div>
      </main>
    </div>
  </section>
</template>
