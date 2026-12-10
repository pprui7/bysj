export function formatTime(value: string | null | undefined) {
  if (!value) return '不限时间'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '时间未知' : new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit', day: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit', hour12: false,
  }).format(date)
}

export function hasExpired(deadline: string | null, now = Date.now()) {
  return Boolean(deadline && new Date(deadline).getTime() <= now)
}

