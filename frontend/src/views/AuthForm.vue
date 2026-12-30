<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { storeToRefs } from 'pinia'
import { useSessionStore } from '../stores/session'
import BrandMark from '../components/BrandMark.vue'
import type { Action } from '../api/auth'

const session = useSessionStore()
const { state } = storeToRefs(session)
const login = ref('')
const router = useRouter()

async function submit(event: SubmitEvent) {
  const current = state.value
  if (!current || session.busy) return
  const form = event.currentTarget as HTMLFormElement
  const fields = new FormData(form)
  const read = (name: string) => String(fields.get(name) ?? '')
  const password = read('password')
  session.clearFeedback()
  if ((current.user || current.setupRequired) && password !== read('confirm')) {
    session.error = '两次输入的新密码不一致'
    return
  }
  const account = { login: login.value.trim(), password }
  let action: Action
  if (current.user) {
    action = { path: 'password', body: { current: read('current'), replacement: password } }
  } else if (current.setupRequired) {
    action = { path: 'setup', body: { ...account, secret: read('secret') } }
  } else {
    action = { path: 'login', body: account }
  }
  if (await session.execute(action)) form.reset()
  if (session.offline) return
  if (current.user && !session.user) await router.replace('/login')
  else if (!current.user && session.user) await router.replace('/')
}
</script>

<template>
  <div v-if="state" :class="state.user ? 'account-page' : 'auth-page'">
    <section class="auth-card" aria-labelledby="title">
      <BrandMark v-if="!state.user" />
      <h1 id="title">
        {{ state.user ? '账号安全' : state.setupRequired ? '创建首位管理员' : '登录简账' }}
      </h1>
      <p v-if="state.user">当前账号 · {{ state.user.displayName }}（{{ state.user.loginName }}）</p>
      <p v-else-if="state.setupRequired">请使用部署时配置的初始化密钥设置账号。</p>
      <form :key="state.user?.id ?? String(state.setupRequired)" @submit.prevent="submit">
        <fieldset :disabled="session.busy">
          <label v-if="state.setupRequired"
            >初始化密钥<input
              name="secret"
              type="password"
              autocomplete="off"
              maxlength="256"
              required
          /></label>
          <label v-if="!state.user"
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
          <template v-if="state.user || state.setupRequired">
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
          <p v-if="session.message" role="status">{{ session.message }}</p>
          <p v-if="session.error" role="alert">{{ session.error }}</p>
          <button type="submit">
            {{
              session.busy
                ? '处理中…'
                : state.user
                  ? '修改密码并重新登录'
                  : state.setupRequired
                    ? '创建管理员'
                    : '登录'
            }}
          </button>
        </fieldset>
      </form>
    </section>
  </div>
</template>
