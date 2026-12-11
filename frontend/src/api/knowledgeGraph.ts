import { api } from './http'
import { endpoints } from './endpoints'

export interface GraphNode {
  id: string
  name: string
  nodeType: 'CHAPTER' | 'SECTION' | 'KNOWLEDGE_POINT'
  chapterId: number | null
  chapterName: string | null
  sectionId: number | null
  sectionName: string | null
}

export interface GraphEdge {
  id: string
  source: string
  target: string
  edgeType: 'CONTAINS' | 'PREREQUISITE' | 'RELATED'
  relationType: number | null
}

export interface KnowledgeGraphData {
  nodes: GraphNode[]
  edges: GraphEdge[]
}

export interface GraphChapter {
  id: number
  chapterName: string
}

export interface CourseSlides {
  sourceFiles: Array<{ sourceFile: string; pages: number[] }>
}

export function loadKnowledgeGraph(signal: AbortSignal) {
  return api.get<KnowledgeGraphData>(endpoints.knowledgeGraph, { query: { includeRelations: true }, signal })
}

export function loadGraphChapters(signal: AbortSignal) {
  return api.get<GraphChapter[]>(`${endpoints.knowledgeGraph}/chapters`, { signal })
}

export function loadCourseSlides(knowledgePointId: number, signal: AbortSignal) {
  return api.get<CourseSlides>(`${endpoints.knowledgeGraph}/nodes/${knowledgePointId}/slides`, { signal })
}

let cachedPptx: { url: string; data: ArrayBuffer } | undefined
export async function downloadCoursePptx(sourceFile: string, signal: AbortSignal) {
  if (cachedPptx?.url === sourceFile) return cachedPptx.data
  const file = await api.download(`${endpoints.knowledgeGraph}/pptx`, {
    query: { sourceFile }, signal, timeout: 60_000,
  })
  const data = await file.arrayBuffer()
  cachedPptx = { url: sourceFile, data }
  return data
}
