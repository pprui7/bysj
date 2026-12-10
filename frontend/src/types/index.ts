export type Role = 'STUDENT' | 'TEACHER'

export interface User {
  id: number | string
  username: string
  realName: string
  role: Role
}

export interface ApiResponse<T> {
  code: string | number
  message: string
  data: T
}

export interface Page<T> {
  items: T[]
  total: number
}

export interface ResourceItem {
  id: number | string
  title: string
  description?: string
  chapter?: string
  status?: string
  updatedAt?: string
}

export interface Citation {
  title: string
  location?: string
  excerpt?: string
}

export interface AgentReply {
  answer: string
  sources: Citation[]
  insufficientEvidence?: boolean
}
