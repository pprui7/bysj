import { api, ApiError } from './http'
import { endpoints } from './endpoints'
import type { User } from '../types'
import { currentTabSessionId, ensureTabSessionId } from './tabSession'

interface Tokens { accessToken: string }

export function validateTokens(data: Tokens) {
  if (!data || typeof data.accessToken !== 'string' || !data.accessToken) {
    throw new ApiError('未能获取登录凭证，请重新登录', 502)
  }
  return data.accessToken
}

export const authApi = {
  login: (username: string, password: string) => api.post<Tokens>(endpoints.auth.login, { username, password }, { auth: false, retry: false, headers: { 'X-Tab-Session': ensureTabSessionId() } }),
  refresh: () => api.post<Tokens>(endpoints.auth.refresh, undefined, { auth: false, retry: false, headers: { 'X-Tab-Session': currentTabSessionId() || '' } }),
  info: async (token: string): Promise<User> => {
    const user = await api.get<User>(endpoints.auth.info, { auth: false, retry: false, headers: { Authorization: `Bearer ${token}` } })
    if (!user || user.id == null || !user.username || !['STUDENT', 'TEACHER'].includes(user.role)) {
      throw new ApiError('账号信息不完整，请联系课程管理员', 502)
    }
    return user
  },
  logout: (token: string) => api.post<void>(endpoints.auth.logout, undefined, {
    auth: false, retry: false, headers: { Authorization: `Bearer ${token}`, 'X-Tab-Session': currentTabSessionId() || '' },
  }),
}
