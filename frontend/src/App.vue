<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { readSession, submitAction, type SessionState } from './api/auth'
import './auth.css'

const session = ref<SessionState>()
const login = ref('')
const busy = ref(false)
const message = ref('')
const error = ref('')

async function refresh() {
  try {
    session.value = await readSession()
  } catch {
    session.value = undefined
    error.value = '暂时无法连接简账，请检查服务后重试。'
  }
}

async function submit(event: SubmitEvent) {
  const state = session.value
  if (!state || busy.value) return
  const form = event.currentTarget as HTMLFormElement
  const fields = new FormData(form)
  const read = (name: string) => String(fields.get(name) ?? '')
  const password = read('password')
  const logout = event.submitter?.getAttribute('value') === 'logout'
  message.value = ''
  error.value = ''
  if (!logout && (state.user || state.setupRequired) && password !== read('confirm')) {
    error.value = '两次输入的新密码不一致'
    return
  }
  busy.value = true
  try {
    const account = { login: login.value.trim(), password }
    const failure = await submitAction(
      logout
        ? { path: 'logout', body: null }
        : state.user
          ? { path: 'password', body: { current: read('current'), replacement: password } }
          : state.setupRequired
            ? { path: 'setup', body: { ...account, secret: read('secret') } }
            : { path: 'login', body: account },
      state.csrfToken,
    )
    if (failure) {
      error.value = failure.message
    } else {
      form.reset()
      if (logout) login.value = ''
      else if (state.user) message.value = '密码已更新，请重新登录。'
      else if (state.setupRequired) message.value = '管理员已创建，请登录。'
    }
  } catch {
    error.value = '请求未完成，请检查网络后重试。'
  } finally {
    await refresh()
    busy.value = false
  }
}

function reconnect() {
  error.value = ''
  void refresh()
}

onMounted(refresh)
</script>

<template>
  <main>
    <section aria-labelledby="title">
      <header>
        <svg width="36" height="36" viewBox="0 0 36 36" aria-hidden="true">
          <rect width="36" height="36" rx="10" fill="#126758" />
          <path
            d="M9 10h18v16H9zM14 10v16M18 15h6m-6 5h4"
            fill="none"
            stroke="white"
            stroke-width="2"
            stroke-linejoin="round"
          />
        </svg>
        简账
      </header>
      <template v-if="session">
        <h1 id="title">
          {{ session.user ? '账号安全' : session.setupRequired ? '创建首位管理员' : '登录简账' }}
        </h1>
        <p v-if="session.user">
          当前账号 · {{ session.user.displayName }}（{{ session.user.loginName }}）
        </p>
        <p v-else-if="session.setupRequired">请使用部署时配置的初始化密钥设置账号。</p>
        <form :key="session.user?.id ?? String(session.setupRequired)" @submit.prevent="submit">
          <fieldset :disabled="busy">
            <label v-if="session.setupRequired"
              >初始化密钥<input
                name="secret"
                type="password"
                autocomplete="off"
                maxlength="256"
                required
            /></label>
            <label v-if="!session.user"
              >登录名<input
                v-model="login"
                name="login"
                autocomplete="username"
                maxlength="64"
                required
            /></label>
            <label v-else
              >原密码<input
                name="current"
                type="password"
                autocomplete="current-password"
                required
                maxlength="128"
            /></label>
            <template v-if="session.user || session.setupRequired">
              <label
                >新密码<input
                  name="password"
                  type="password"
                  autocomplete="new-password"
                  placeholder="12 至 128 个字符"
                  minlength="12"
                  maxlength="128"
                  required
              /></label>
              <label
                >确认新密码<input
                  name="confirm"
                  type="password"
                  autocomplete="new-password"
                  required
                  maxlength="128"
              /></label>
            </template>
            <label v-else
              >密码<input
                name="password"
                type="password"
                autocomplete="current-password"
                required
                maxlength="128"
            /></label>
            <p v-if="message" role="status">{{ message }}</p>
            <button type="submit">
              {{
                busy
                  ? '处理中…'
                  : session.user
                    ? '修改密码并重新登录'
                    : session.setupRequired
                      ? '创建管理员'
                      : '登录'
              }}
            </button>
            <button
              v-if="session.user"
              type="submit"
              value="logout"
              formnovalidate
              class="secondary"
            >
              退出登录
            </button>
          </fieldset>
        </form>
      </template>
      <p v-else-if="!error">正在连接…</p>
      <p v-if="error" role="alert">{{ error }}</p>
      <button v-if="!session && error" @click="reconnect">重新连接</button>
    </section>
  </main>
</template>
