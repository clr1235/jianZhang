import type { ApiError } from './contracts'

export interface SessionState {
  setupRequired: boolean
  user: { id: number; loginName: string; displayName: string; roleCode: string } | null
  csrfToken: string
}

export async function readSession(): Promise<SessionState> {
  const response = await fetch('/api/auth/state', { cache: 'no-store' })
  if (!response.ok) throw new Error('无法读取登录状态')
  return response.json()
}

export type Action =
  | { path: 'setup'; body: { login: string; secret: string; password: string } }
  | { path: 'login'; body: { login: string; password: string } }
  | { path: 'password'; body: { current: string; replacement: string } }
  | { path: 'logout'; body: null }

export async function submitAction(action: Action, csrfToken: string): Promise<ApiError | null> {
  const response = await fetch('/api/auth/' + action.path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrfToken },
    body: JSON.stringify(action.body),
  })
  return response.ok ? null : response.json()
}
