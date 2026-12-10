import type { ApiResponse } from '../types'

export class ApiError extends Error {
  constructor(message: string, public status = 0, public code: string = String(status)) {
    super(message)
    this.name = 'ApiError'
  }
}

interface SessionHooks {
  token: () => string | null
  version: () => number
  refresh: () => Promise<void>
  expired: () => void
}

let session: SessionHooks | undefined
export function configureSession(hooks: SessionHooks) { session = hooks }

export interface RequestOptions extends Omit<RequestInit, 'body'> {
  body?: unknown
  query?: Record<string, string | number | boolean | undefined>
  auth?: boolean
  retry?: boolean
  timeout?: number
  responseType?: 'json' | 'blob'
}

const baseUrl = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '')
const csrfEndpoint = import.meta.env.VITE_CSRF_ENDPOINT as string | undefined

function requestUrl(path: string, query?: RequestOptions['query']) {
  const url = new URL(`${baseUrl}${path}`, window.location.origin)
  Object.entries(query || {}).forEach(([key, value]) => {
    if (value !== undefined) url.searchParams.set(key, String(value))
  })
  return url.toString()
}

async function send<T>(path: string, options: RequestOptions, token: string | null): Promise<T> {
  const { body, query, auth = true, retry: _retry, timeout = 15_000,
    responseType = 'json', signal, ...init } = options
  const method = (init.method || 'GET').toUpperCase()
  const headers = new Headers(init.headers)
  headers.set('Accept', responseType === 'blob' ? '*/*' : 'application/json')
  if (auth && token) headers.set('Authorization', `Bearer ${token}`)

  if (csrfEndpoint && !['GET', 'HEAD', 'OPTIONS'].includes(method)) {
    const csrf = await request<{ headerName: string; token: string }>(csrfEndpoint, {
      auth: false, retry: false, signal,
    })
    if (!csrf?.headerName || !csrf?.token) throw new ApiError('请求校验暂时不可用，请稍后重试', 502)
    headers.set(csrf.headerName, csrf.token)
  }

  let payload: BodyInit | undefined
  if (body instanceof FormData || body instanceof Blob || typeof body === 'string') payload = body
  else if (body !== undefined) {
    headers.set('Content-Type', 'application/json')
    payload = JSON.stringify(body)
  }

  const controller = new AbortController()
  let timedOut = false
  const abort = () => controller.abort()
  if (signal?.aborted) controller.abort()
  signal?.addEventListener('abort', abort, { once: true })
  const timer = window.setTimeout(() => { timedOut = true; controller.abort() }, timeout)
  try {
    const response = await fetch(requestUrl(path, query), {
      ...init, method, headers, body: payload, signal: controller.signal,
      credentials: 'include', cache: 'no-store',
    })
    if (responseType === 'blob' && response.ok) return await response.blob() as T
    const text = await response.text()
    let data: ApiResponse<T> | undefined
    try { data = text ? JSON.parse(text) : undefined } catch {
      if (response.ok) throw new ApiError('服务返回了无法识别的数据，请稍后重试', 502)
    }
    if (!response.ok) {
      throw new ApiError(data?.message || (response.status === 503 ? '服务暂时不可用，请稍后重试' : `请求失败（${response.status}）`), response.status)
    }
    if (response.status === 204) return undefined as T
    if (!data || typeof data !== 'object' || !('code' in data) || !('data' in data)) {
      throw new ApiError('服务响应格式不正确，请联系管理员', 502)
    }
    const code = String(data.code)
    if (code !== '200' && code !== '0') {
      throw new ApiError(data.message || '操作未完成，请稍后重试', Number(code) || 400, code)
    }
    return data.data
  } catch (error) {
    if (error instanceof ApiError) throw error
    if (timedOut) throw new ApiError('请求超时，请稍后重试', 408)
    if (signal?.aborted) throw new DOMException('请求已取消', 'AbortError')
    throw new ApiError('暂时无法连接服务，请检查网络后重试')
  } finally {
    window.clearTimeout(timer)
    signal?.removeEventListener('abort', abort)
  }
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const token = session?.token() || null
  const version = session?.version()
  const accountChanged = () => options.auth !== false && session && session.version() !== version
  try {
    const result = await send<T>(path, options, token)
    if (accountChanged()) throw new ApiError('账号状态已变化，请重新操作', 409)
    return result
  }
  catch (error) {
    if (!(error instanceof ApiError) || error.status !== 401 || options.auth === false || !session) throw error
    if (accountChanged()) throw new ApiError('账号状态已变化，请重新操作', 409)
    if (options.retry === false) { session.expired(); throw error }
    try {
      // Another concurrent request may already have obtained a newer Access Token.
      if (session.token() === token || !session.token()) await session.refresh()
      if (accountChanged()) throw new ApiError('账号状态已变化，请重新操作', 409)
      return await request<T>(path, { ...options, retry: false })
    } catch (refreshError) {
      if (refreshError instanceof ApiError && refreshError.status === 401 && !accountChanged()) session.expired()
      throw refreshError
    }
  }
}

export const api = {
  get: <T>(path: string, options: RequestOptions = {}) => request<T>(path, options),
  post: <T>(path: string, body?: unknown, options: RequestOptions = {}) => request<T>(path, { ...options, method: 'POST', body }),
  put: <T>(path: string, body?: unknown, options: RequestOptions = {}) => request<T>(path, { ...options, method: 'PUT', body }),
  patch: <T>(path: string, body?: unknown, options: RequestOptions = {}) => request<T>(path, { ...options, method: 'PATCH', body }),
  delete: <T>(path: string, options: RequestOptions = {}) => request<T>(path, { ...options, method: 'DELETE' }),
  download: (path: string, options: RequestOptions = {}) => request<Blob>(path, { ...options, responseType: 'blob' }),
}

export function errorMessage(error: unknown) {
  return error instanceof Error ? error.message : '操作未完成，请稍后重试'
}
