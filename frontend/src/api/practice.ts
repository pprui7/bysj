import { api, ApiError } from './http'
import { endpoints } from './endpoints'
import type { BackendPage, Choice, CreateExercise, Exercise, ExerciseKnowledge, Id, PracticeDetail, PracticeStatistics, PracticeSummary, PublishPractice, Ranking, SubmissionResult, WrongQuestion } from '../types/practice'

const practicePath = (id: Id) => `${endpoints.practices}/${encodeURIComponent(id)}`
const submissionPath = (id: Id) => `${practicePath(id)}/submissions`

async function page<T>(path: string, query: Record<string, string | number | boolean | undefined>, signal?: AbortSignal) {
  const data = await api.get<BackendPage<T>>(path, { query, signal })
  if (!data || !Array.isArray(data.records) || !Number.isFinite(data.total) || data.total < 0 || !Number.isFinite(data.current) || data.current < 1 || !Number.isFinite(data.size) || data.size < 1) {
    throw new ApiError('分页数据格式不正确，请稍后重试', 502)
  }
  return data
}

export const practiceApi = {
  chapters: (signal?: AbortSignal) => api.get<number[]>(`${endpoints.exercises}/chapters`, { signal }),
  candidates: (chapterNo: number, signal?: AbortSignal) => api.get<Exercise[]>(`${endpoints.exercises}/chapter/${chapterNo}/candidates`, { signal }),
  knowledge: (signal?: AbortSignal) => api.get<ExerciseKnowledge[]>(`${endpoints.exercises}/knowledge`, { signal }),
  createExercise: (body: CreateExercise, signal?: AbortSignal) => api.post<Exercise>(endpoints.exercises, body, { signal }),
  importExercises: (file: File, signal?: AbortSignal) => {
    const body = new FormData()
    body.append('file', file)
    return api.post<number>(`${endpoints.exercises}/import`, body, { signal, timeout: 90_000 })
  },
  exercises: (query: { page: number; size: number; chapterNo?: number; includeAnswer?: boolean }, signal?: AbortSignal) => page<Exercise>(endpoints.exercises, query, signal),
  exercise: (id: Id, includeAnswer = false, signal?: AbortSignal) => api.get<Exercise>(`${endpoints.exercises}/${encodeURIComponent(id)}`, { query: { includeAnswer }, signal }),
  list: (current = 1, size = 12, type: 0 | 1 = 1, signal?: AbortSignal) => page<PracticeSummary>(endpoints.practices, { page: current, size, type }, signal),
  createSelfStudy: (body: { title: string; chapterNos: number[]; exerciseIds: Id[] }, signal?: AbortSignal) => api.post<PracticeSummary>(`${endpoints.practices}/self-study`, body, { signal }),
  detail: (id: Id, signal?: AbortSignal) => api.get<PracticeDetail>(practicePath(id), { signal }),
  publish: (body: PublishPractice, signal?: AbortSignal) => api.post<PracticeSummary>(endpoints.practices, body, { signal, timeout: 45_000 }),
  submit: (id: Id, answers: { practiceQuestionId: Id; answer: Choice | null }[], signal?: AbortSignal) => api.post<SubmissionResult>(submissionPath(id), { answers }, { signal, timeout: 45_000 }),
  mine: (id: Id, signal?: AbortSignal) => api.get<SubmissionResult>(`${submissionPath(id)}/me`, { signal }),
  submission: (id: Id, submissionId: Id, signal?: AbortSignal) => api.get<SubmissionResult>(`${submissionPath(id)}/${encodeURIComponent(submissionId)}`, { signal }),
  rankings: (id: Id, current = 1, signal?: AbortSignal) => page<Ranking>(`${practicePath(id)}/rankings`, { page: current, size: 20 }, signal),
  statistics: (id: Id, signal?: AbortSignal) => api.get<PracticeStatistics>(`${practicePath(id)}/statistics`, { signal }),
  wrongFilters: (signal?: AbortSignal) => api.get<ExerciseKnowledge[]>('/api/wrong-questions/filters', { signal }),
  wrongQuestions: (query: { page: number; size: number; chapterNo?: number; sectionId?: number; knowledgePointId?: number; sort: 'count' | 'knowledge' }, signal?: AbortSignal) => page<WrongQuestion>('/api/wrong-questions', query, signal),
}
