import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, expect, it, vi } from 'vitest'
import { readSession, submitAction } from '../api/auth'
import { useSessionStore } from './session'
import { useScopeStore } from './scope'

vi.mock('../api/auth', () => ({ readSession: vi.fn(), submitAction: vi.fn() }))

const guest = { setupRequired: false, user: null, csrfToken: 'test' }
const active = {
  ...guest,
  user: { id: 1, loginName: 'demo', displayName: '示例', roleCode: 'ADMIN' },
}

beforeEach(() => {
  setActivePinia(createPinia())
  vi.resetAllMocks()
})

it('会话失效后清空店铺信息并提示重新登录', async () => {
  const session = useSessionStore()
  vi.mocked(readSession).mockResolvedValueOnce(active).mockResolvedValueOnce(guest)
  await session.refresh()
  const scope = useScopeStore()
  scope.replaceStores([{ id: 1, name: '示例店铺', sites: [] }])
  await session.refresh()
  expect(scope.stores).toEqual([])
  expect(session.user).toBeNull()
  expect(session.error).toContain('重新登录')
})

it('无法确认会话时隐藏受保护页面，重试后可恢复身份', async () => {
  const session = useSessionStore()
  vi.mocked(readSession).mockRejectedValueOnce(new Error()).mockResolvedValueOnce(active)
  await session.refresh()
  expect(session.offline).toBe(true)
  expect(session.user).toBeUndefined()
  await session.refresh()
  expect(session.offline).toBe(false)
  expect(session.user).toEqual(active.user)
})

it('重复提交只发一次请求，主动退出时不显示会话过期提示', async () => {
  const session = useSessionStore()
  vi.mocked(readSession).mockResolvedValueOnce(active).mockResolvedValueOnce(guest)
  vi.mocked(submitAction).mockResolvedValue(null)
  await session.refresh()
  const logout = () => session.execute({ path: 'logout', body: null })
  await Promise.all([logout(), logout()])
  expect(submitAction).toHaveBeenCalledTimes(1)
  expect(session.error).toBe('')
  expect(session.message).toContain('退出')
})
