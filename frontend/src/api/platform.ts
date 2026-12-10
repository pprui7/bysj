import { api, ApiError } from './http'
import { endpoints } from './endpoints'
import type { AgentReply, Page, ResourceItem } from '../types'

/** Keep backend DTO differences here; components only consume Page<ResourceItem>. */
export function normalizePage(data: unknown): Page<ResourceItem> {
  if (Array.isArray(data)) return { items: validateItems(data), total: data.length }
  if (!data || typeof data !== 'object') throw new ApiError('课程内容格式不正确，请稍后重试', 502)
  const page = data as Record<string, unknown>
  const items = page.items ?? page.records ?? page.content
  if (!Array.isArray(items)) throw new ApiError('课程列表格式不正确，请稍后重试', 502)
  const total = page.total ?? page.totalElements ?? items.length
  if (typeof total !== 'number' || !Number.isFinite(total) || total < 0) throw new ApiError('课程分页信息不正确', 502)
  return { items: validateItems(items), total }
}

function validateItems(items: unknown[]): ResourceItem[] {
  return items.map(item => {
    if (!item || typeof item !== 'object') throw new ApiError('课程条目信息不完整', 502)
    const data = item as ResourceItem
    if (data.id == null || typeof data.title !== 'string') throw new ApiError('课程条目信息不完整', 502)
    return data
  })
}

export async function loadResources(module: string, query: { page: number; size: number; q: string }, signal: AbortSignal) {
  const endpoint = endpoints.modules[module]
  if (!endpoint) return { items: [], total: 0 }
  return normalizePage(await api.get<unknown>(endpoint, { query, signal }))
}

export async function askCourse(question: string, history: { role: 'user' | 'assistant'; content: string }[], signal: AbortSignal) {
  if (!endpoints.ask) throw new ApiError('课程助教正在准备，请稍后再来')
  const reply = await api.post<AgentReply>(endpoints.ask, { question, history }, { signal, timeout: 60_000 })
  if (!reply || typeof reply.answer !== 'string' || !Array.isArray(reply.sources)) {
    throw new ApiError('暂时无法获取有效回答，请稍后重试', 502)
  }
  return reply
}
