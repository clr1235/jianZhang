import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { readSession, submitAction, type SessionState, type Action } from '../api/auth'
import { useScopeStore } from './scope'

export const useSessionStore = defineStore('session', () => {
  const state = ref<SessionState>()
  const user = computed(() => state.value?.user)
  const scope = useScopeStore()
  const busy = ref(false)
  const error = ref('')
  const message = ref('')
  const offline = ref(false)
  let pending: Promise<void> | undefined

  async function load() {
    try {
      const next = await readSession()
      if (user.value?.id !== next.user?.id) scope.replaceStores([])
      if (user.value && !next.user && !message.value) error.value = '登录已失效，请重新登录。'
      state.value = next
      offline.value = false
    } catch {
      offline.value = true
      state.value = undefined
      scope.replaceStores([])
    }
  }

  function refresh() {
    pending ??= load().finally(() => {
      pending = undefined
    })
    return pending
  }

  function clearFeedback() {
    error.value = ''
    message.value = ''
  }

  async function execute(action: Action) {
    if (busy.value || !state.value) return false
    busy.value = true
    clearFeedback()
    try {
      const failure = await submitAction(action, state.value.csrfToken)
      if (failure) {
        error.value = failure.message
        return false
      }
      if (action.path === 'password') message.value = '密码已更新，请重新登录。'
      if (action.path === 'setup') message.value = '管理员已创建，请登录。'
      if (action.path === 'logout') message.value = '已退出登录。'
      return true
    } catch {
      error.value = '请求未完成，请检查网络后重试。'
      return false
    } finally {
      await refresh()
      busy.value = false
    }
  }

  return { state, user, busy, error, message, offline, refresh, execute, clearFeedback }
})
