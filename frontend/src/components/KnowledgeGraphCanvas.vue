<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { GraphEdge, GraphNode } from '../api/knowledgeGraph'

const props = defineProps<{
  nodes: GraphNode[]
  edges: GraphEdge[]
  chapterId: number | null
  collapsedIds: string[]
  enabledKinds: string[]
  selectedId: string | null
}>()
const emit = defineEmits<{ select: [id: string]; clear: [] }>()
interface Point { x: number; y: number }
interface GraphPath { edge: GraphEdge; d: string }

const stage = ref<HTMLElement | null>(null)
const width = ref(800)
const height = ref(620)
const positions = ref(new Map<string, Point>())
const transform = ref({ x: 0, y: 0, k: 1 })
const tooltip = ref<{ text: string; x: number; y: number } | null>(null)
const zoomLabel = computed(() => `${Math.round(transform.value.k * 100)}%`)
const palette = ['#68896a', '#7195b0', '#b19b62', '#947fa9', '#729f98', '#b98572', '#7d96ad', '#9eaa71']
let resizeObserver: ResizeObserver | undefined
let gesture: { id: string | null; x: number; y: number; startX: number; startY: number; moved: boolean; pointerId: number } | null = null

const nodeIndex = computed(() => new Map(props.nodes.map(node => [node.id, node])))
const chapterIds = computed(() => props.nodes.filter(node => node.nodeType === 'CHAPTER').map(node => node.id))
const colorIndex = computed(() => new Map(chapterIds.value.map((id, index) => [id, index])))
function color(node: GraphNode) { return palette[(colorIndex.value.get(`C:${node.chapterId}`) ?? Math.max(0, (node.chapterId || 1) - 1)) % palette.length] }
function kind(node: GraphNode) { return node.nodeType === 'CHAPTER' ? 'chapter' : node.nodeType === 'SECTION' ? 'section' : 'knowledge' }
function radius(node: GraphNode) { return node.nodeType === 'CHAPTER' ? 23 : node.nodeType === 'SECTION' ? 10 : 6 }
function shortChapter(name: string) { return name.replace(/^第\s*\d+\s*章\s*/, '') }
function labels(name: string, max: number) { const chars = [...name]; const lines: string[] = []; for (let i = 0; i < chars.length; i += max) lines.push(chars.slice(i, i + max).join('')); return lines }

function resetPositions() {
  if (!props.nodes.length) { positions.value = new Map(); return }
  const columns = width.value < 650 ? 2 : 4
  const next = new Map<string, Point>()
  const children = new Map<string | null, GraphNode[]>()
  for (const node of props.nodes) {
    const parent = node.nodeType === 'CHAPTER' ? null : node.nodeType === 'SECTION' ? `C:${node.chapterId}` : `S:${node.sectionId}`
    if (!children.has(parent)) children.set(parent, [])
    children.get(parent)!.push(node)
  }
  const chapters = props.nodes.filter(node => node.nodeType === 'CHAPTER')
  chapters.forEach((chapter, chapterIndex) => {
    const center = { x: (chapterIndex % columns) * 600 + 300, y: Math.floor(chapterIndex / columns) * 590 + 300 }
    next.set(chapter.id, center)
    const sections = children.get(chapter.id) || []
    const orbit = Math.max(150, sections.length * 20)
    sections.forEach((section, sectionIndex) => {
      const angle = -Math.PI / 2 + sectionIndex * Math.PI * 2 / Math.max(sections.length, 1)
      const sectionPoint = { x: center.x + orbit * Math.cos(angle), y: center.y + orbit * Math.sin(angle) }
      next.set(section.id, sectionPoint)
      const points = children.get(section.id) || []
      points.forEach((point, index) => {
        const theta = angle + (index - (points.length - 1) / 2) * Math.min(0.48, 2.4 / Math.max(1, points.length - 1))
        const distance = 60 + Math.floor(index / 8) * 30
        next.set(point.id, { x: sectionPoint.x + distance * Math.cos(theta), y: sectionPoint.y + distance * Math.sin(theta) })
      })
    })
  })
  positions.value = next
}

const visibleNodes = computed(() => {
  const collapsed = new Set(props.collapsedIds)
  return props.nodes.filter(node => {
    if (props.chapterId != null && node.chapterId !== props.chapterId) return false
    let parent = node.nodeType === 'CHAPTER' ? null : node.nodeType === 'SECTION' ? `C:${node.chapterId}` : `S:${node.sectionId}`
    while (parent) {
      if (collapsed.has(parent)) return false
      const parentNode = nodeIndex.value.get(parent)
      parent = parentNode?.nodeType === 'SECTION' ? `C:${parentNode.chapterId}` : null
    }
    return true
  })
})
const visibleIds = computed(() => new Set(visibleNodes.value.map(node => node.id)))
const visibleEdges = computed(() => props.edges.filter(edge => props.enabledKinds.includes(edge.edgeType.toLowerCase()) && visibleIds.value.has(edge.source) && visibleIds.value.has(edge.target)))
const paths = computed<GraphPath[]>(() => visibleEdges.value.flatMap((edge, index) => {
  const a = positions.value.get(edge.source), b = positions.value.get(edge.target)
  if (!a || !b) return []
  const source = nodeIndex.value.get(edge.source), target = nodeIndex.value.get(edge.target)
  if (!source || !target) return []
  const dx = b.x - a.x, dy = b.y - a.y, distance = Math.hypot(dx, dy) || 1
  const start = radius(source) + 2, end = radius(target) + (edge.edgeType === 'PREREQUISITE' ? 4 / transform.value.k : 2)
  const x1 = a.x + dx / distance * start, y1 = a.y + dy / distance * start
  const x2 = b.x - dx / distance * end, y2 = b.y - dy / distance * end
  const bend = edge.edgeType === 'CONTAINS' ? 0 : Math.min(38, distance * 0.07) * (index % 2 ? 1 : -1)
  const midX = (x1 + x2) / 2 - dy / distance * bend, midY = (y1 + y2) / 2 + dx / distance * bend
  return [{ edge, d: `M${x1},${y1} Q${midX},${midY} ${x2},${y2}` }]
}))
const neighbors = computed(() => {
  const ids = new Set<string>(), edgeIds = new Set<string>()
  if (!props.selectedId) return { ids, edgeIds }
  ids.add(props.selectedId)
  for (const edge of visibleEdges.value) if (edge.source === props.selectedId || edge.target === props.selectedId) {
    edgeIds.add(edge.id)
    ids.add(edge.source); ids.add(edge.target)
  }
  return { ids, edgeIds }
})
const visibleBounds = computed(() => {
  const points = visibleNodes.value.map(node => positions.value.get(node.id)).filter((point): point is Point => Boolean(point))
  if (!points.length) return null
  return { minX: Math.min(...points.map(point => point.x)) - 250, maxX: Math.max(...points.map(point => point.x)) + 250, minY: Math.min(...points.map(point => point.y)) - 250, maxY: Math.max(...points.map(point => point.y)) + 250 }
})

function applyFit() {
  const bounds = visibleBounds.value
  if (!bounds || !width.value || !height.value) return
  const k = Math.max(0.1, Math.min(1.4, (width.value - 50) / (bounds.maxX - bounds.minX), (height.value - 90) / (bounds.maxY - bounds.minY)) * 0.9)
  transform.value = { k, x: width.value / 2 - (bounds.minX + bounds.maxX) / 2 * k, y: height.value / 2 - 32 - (bounds.minY + bounds.maxY) / 2 * k }
}
function zoom(factor: number, anchor = { x: width.value / 2, y: height.value / 2 }) {
  const old = transform.value, k = Math.min(3, Math.max(0.1, old.k * factor))
  transform.value = { k, x: anchor.x - (anchor.x - old.x) / old.k * k, y: anchor.y - (anchor.y - old.y) / old.k * k }
}
function focusNode(id: string) {
  const point = positions.value.get(id), node = nodeIndex.value.get(id)
  if (!point || !node) return
  const k = Math.max(transform.value.k, node.nodeType === 'CHAPTER' ? 0.8 : 1.15)
  transform.value = { k, x: width.value / 2 - point.x * k, y: height.value / 2 - point.y * k }
}
function select(id: string) { emit('select', id) }
function startGesture(event: PointerEvent) {
  if (event.button !== 0) return
  const target = (event.target as Element).closest<SVGGElement>('[data-node]')
  gesture = { id: target?.dataset.node || null, x: event.clientX, y: event.clientY, startX: event.clientX, startY: event.clientY, moved: false, pointerId: event.pointerId }
  ;(event.currentTarget as SVGSVGElement).setPointerCapture(event.pointerId)
}
function moveGesture(event: PointerEvent) {
  if (!gesture) return
  const dx = event.clientX - gesture.x, dy = event.clientY - gesture.y
  if (Math.hypot(event.clientX - gesture.startX, event.clientY - gesture.startY) > 4) gesture.moved = true
  if (!gesture.moved) return
  if (gesture.id) {
    const current = positions.value.get(gesture.id)
    if (current) {
      const next = new Map(positions.value)
      next.set(gesture.id, { x: current.x + dx / transform.value.k, y: current.y + dy / transform.value.k })
      positions.value = next
    }
  } else transform.value = { ...transform.value, x: transform.value.x + dx, y: transform.value.y + dy }
  gesture.x = event.clientX; gesture.y = event.clientY
}
function endGesture(event: PointerEvent) {
  if (!gesture) return
  const current = gesture
  gesture = null
  if ((event.currentTarget as SVGSVGElement).hasPointerCapture(event.pointerId)) (event.currentTarget as SVGSVGElement).releasePointerCapture(event.pointerId)
  if (!current.moved) current.id ? select(current.id) : emit('clear')
}
function handleWheel(event: WheelEvent) {
  event.preventDefault()
  const rect = stage.value?.getBoundingClientRect()
  if (rect) zoom(Math.exp(-event.deltaY * 0.0015), { x: event.clientX - rect.left, y: event.clientY - rect.top })
}
function handleKeydown(event: KeyboardEvent) {
  if (!['Home', 'Escape', '+', '=', '-'].includes(event.key)) return
  event.preventDefault()
  if (event.key === 'Home') applyFit()
  else if (event.key === 'Escape') emit('clear')
  else zoom(event.key === '-' ? 0.8 : 1.25)
}
function showTooltip(event: PointerEvent, node: GraphNode) {
  const rect = stage.value?.getBoundingClientRect()
  if (!rect) return
  tooltip.value = { text: `${kind(node) === 'chapter' ? '章' : kind(node) === 'section' ? '节' : '知识点'} · ${node.name}`, x: Math.min(rect.width - 220, event.clientX - rect.left + 12), y: Math.min(rect.height - 55, event.clientY - rect.top + 12) }
}
function labelsVisible(node: GraphNode) {
  const k = transform.value.k
  return node.nodeType === 'CHAPTER' || props.selectedId === node.id || (node.nodeType === 'SECTION' && k > 0.72) || k > 1.45 || (neighbors.value.ids.has(node.id) && k > 0.85)
}

onMounted(() => {
  if (!stage.value) return
  const measure = () => { width.value = stage.value!.clientWidth; height.value = stage.value!.clientHeight }
  resizeObserver = new ResizeObserver(() => {
    const wasNarrow = width.value < 650
    measure()
    if (wasNarrow !== (width.value < 650)) resetPositions()
    if (props.selectedId) focusNode(props.selectedId)
    else applyFit()
  })
  resizeObserver.observe(stage.value)
  measure(); resetPositions(); applyFit()
})
watch(() => props.nodes, () => { resetPositions(); applyFit() }, { deep: true })
watch(() => [props.chapterId, props.collapsedIds, props.enabledKinds], applyFit, { deep: true })
onBeforeUnmount(() => resizeObserver?.disconnect())
defineExpose({ fit: applyFit, focus: focusNode, reset: () => { resetPositions(); applyFit() } })
</script>

<template>
  <div ref="stage" class="kg-stage">
    <svg class="kg-svg" role="group" aria-label="章、节和知识点关系图；可拖拽和缩放" tabindex="0" @pointerdown="startGesture" @pointermove="moveGesture" @pointerup="endGesture" @pointercancel="gesture = null" @wheel="handleWheel" @keydown="handleKeydown">
      <defs>
        <marker id="kg-arrow-prerequisite" viewBox="0 -4 8 8" refX="7" refY="0" markerWidth="6" markerHeight="6" orient="auto"><path d="M0,-3 L7,0 L0,3" fill="none" stroke="#bd7e3f" stroke-width="1.4" /></marker>
        <marker id="kg-arrow-contains" viewBox="0 -3 6 6" refX="5" refY="0" markerWidth="5" markerHeight="5" orient="auto"><path d="M0,-2 L5,0 L0,2" fill="none" stroke="#8a9991" /></marker>
      </defs>
      <g :transform="`translate(${transform.x} ${transform.y}) scale(${transform.k})`">
        <g class="kg-clusters"><circle v-for="chapter in visibleNodes.filter(node => node.nodeType === 'CHAPTER')" :key="chapter.id" class="kg-cluster-halo" :cx="positions.get(chapter.id)?.x" :cy="positions.get(chapter.id)?.y" r="245" :style="{ '--chapter-color': color(chapter) }" /></g>
        <g class="kg-edges"><path v-for="path in paths" :key="path.edge.id" :d="path.d" :class="['kg-edge', path.edge.edgeType.toLowerCase(), { highlighted: neighbors.edgeIds.has(path.edge.id), dimmed: Boolean(selectedId) && !neighbors.edgeIds.has(path.edge.id) }]" :marker-end="path.edge.edgeType === 'PREREQUISITE' ? 'url(#kg-arrow-prerequisite)' : path.edge.edgeType === 'CONTAINS' ? 'url(#kg-arrow-contains)' : undefined" /></g>
        <g class="kg-nodes">
          <g v-for="node in [...visibleNodes].sort((a, b) => radius(a) - radius(b))" :key="node.id" :data-node="node.id" :class="['kg-node', kind(node), { selected: selectedId === node.id, dimmed: Boolean(selectedId) && !neighbors.ids.has(node.id) }]" :style="{ '--chapter-color': color(node) }" :transform="`translate(${positions.get(node.id)?.x || 0} ${positions.get(node.id)?.y || 0})`" role="button" tabindex="0" :aria-label="`${kind(node) === 'chapter' ? '章' : kind(node) === 'section' ? '节' : '知识点'}：${node.name}`" @pointerenter="showTooltip($event, node)" @pointerleave="tooltip = null" @keydown.enter.stop.prevent="select(node.id)" @keydown.space.stop.prevent="select(node.id)">
            <circle :r="radius(node) + 7" class="kg-node-ring" :class="{ visible: node.nodeType === 'CHAPTER' || selectedId === node.id }" />
            <circle :r="radius(node)" class="kg-node-core" />
            <text v-if="node.nodeType === 'CHAPTER'" class="kg-chapter-number" text-anchor="middle" dominant-baseline="central">{{ String(node.chapterId || '').padStart(2, '0') }}</text>
            <text v-if="labelsVisible(node)" class="kg-node-label" :font-size="(node.nodeType === 'CHAPTER' || selectedId === node.id ? 12 : 10) / transform.k" :y="radius(node) + 8 / transform.k" :stroke-width="4 / transform.k">
              <tspan v-for="(line, index) in labels(node.nodeType === 'CHAPTER' ? shortChapter(node.name) : node.name, node.nodeType === 'CHAPTER' ? 11 : 13)" :key="index" x="0" :dy="index ? '1.4em' : 0">{{ line }}</tspan>
            </text>
          </g>
        </g>
      </g>
    </svg>
    <div class="kg-stage-note"><span>◉</span><div><strong>{{ selectedId ? '正在聚焦直接联系' : '每一条线，都是一条学习路径' }}</strong><small>{{ selectedId ? '点击空白处，回到完整图谱' : '选择节点，聚焦它与其他知识的联系' }}</small></div></div>
    <div v-if="tooltip" class="kg-tooltip" :style="{ left: `${tooltip.x}px`, top: `${tooltip.y}px` }">{{ tooltip.text }}</div>
    <div class="kg-zoom-controls"><button aria-label="放大图谱" @click.stop="zoom(1.25)">+</button><span>{{ zoomLabel }}</span><button aria-label="缩小图谱" @click.stop="zoom(0.8)">−</button><i></i><button aria-label="适应画布" title="适应画布" @click.stop="applyFit">⛶</button></div>
  </div>
</template>
