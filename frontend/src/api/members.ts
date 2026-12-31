import type { PageResult } from './contracts'

export type Role = 'ADMIN' | 'OPERATOR'
export interface Account {
  id: number
  displayName: string
  loginName: string
  roleCode: Role
  status: 'INVITED' | 'ACTIVE' | 'DISABLED'
  version: number
  lastLoginAt: string | null
  expiresAt: string | null
}
export interface Grant {
  storeId: number
  canViewProfit: boolean
  canExport: boolean
  canVoid: boolean
}
export interface Directory {
  accounts: Account[]
  assignments: (Grant & { userId: number })[]
}
export interface Details {
  displayName: string
  roleCode: Role
  grants: Grant[]
}
export interface Ticket {
  token: string
  expiresAt: string
}
export interface Audit {
  occurredAt: string
  member: string
  actor: string
  storeName: string | null
  action: string
  changes: string | null
}

const base = '/api/settings/members'

async function request<T>(url: string, csrf?: string, data?: unknown): Promise<T> {
  const response = await fetch(
    url,
    csrf
      ? {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrf },
          body: JSON.stringify(data),
        }
      : { cache: 'no-store' },
  )
  const text = await response.text()
  const result = text ? JSON.parse(text) : null
  if (!response.ok) throw new Error(result?.message ?? '请求失败，请重试')
  return result
}

export const members = {
  list: () => request<Directory>(base),
  history: (page: number) =>
    request<PageResult<Audit>>(base + '/history?page=' + page + '&size=15'),
  invite: (loginName: string, details: Details, csrf: string) =>
    request<Ticket>(base, csrf, { loginName, details }),
  update: (user: Account, details: Details, csrf: string) =>
    request<void>(base + '/' + user.id, csrf, { version: user.version, details }),
  toggle: (user: Account, csrf: string) =>
    request<void>(base + '/' + user.id + '/toggle', csrf, { version: user.version }),
  reissue: (user: Account, csrf: string) =>
    request<Ticket>(base + '/' + user.id + '/reissue', csrf, { version: user.version }),
  activate: (token: string, password: string, csrf: string) =>
    request<void>('/api/auth/activate', csrf, { token, password }),
}

export function inviteUrl(token: string) {
  return location.origin + location.pathname + '#/activate?token=' + encodeURIComponent(token)
}

export function localTime(value: string | null) {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '—'
}

export function describeChanges(event: Audit) {
  if (!event.changes) return ''
  const changes = JSON.parse(event.changes)
  if (changes.role) return changes.role === 'ADMIN' ? '管理员' : '运营成员'
  return [
    '本人订单',
    changes.canViewProfit && '查看利润',
    changes.canExport && '导出',
    changes.canVoid && '作废',
  ]
    .filter(Boolean)
    .join(' · ')
}
