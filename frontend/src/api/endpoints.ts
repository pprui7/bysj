/** Configure only implemented backend endpoints. Undefined means unpublished content. */
export const endpoints = {
  exercises: '/api/exercises',
  practices: '/api/practices',
  knowledgeGraph: '/api/knowledge-graph',
  auth: {
    login: '/auth/login',
    refresh: '/auth/refresh',
    info: '/auth/info',
    logout: '/auth/logout',
  },
  modules: {
    knowledge: undefined,
    practice: undefined,
    homework: undefined,
    reports: undefined,
    feedback: undefined,
    resources: undefined,
    questions: undefined,
    review: undefined,
    analytics: undefined,
  } satisfies Record<string, string | undefined> as Record<string, string | undefined>,
  ask: undefined as string | undefined,
}
