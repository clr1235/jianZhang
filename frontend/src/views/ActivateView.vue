<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import BrandMark from '../components/BrandMark.vue'
import { members } from '../api/members'
import { useSessionStore } from '../stores/session'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const error = ref('')
const busy = ref(false)
async function activate(event: SubmitEvent) {
  if (!session.state || busy.value) return
  const fields = new FormData(event.currentTarget as HTMLFormElement)
  const password = String(fields.get('password') ?? '')
  if (password !== fields.get('confirm')) {
    error.value = '两次密码输入不一致'
    return
  }
  busy.value = true
  try {
    await members.activate(String(route.query.token ?? ''), password, session.state.csrfToken)
    session.message = '账号已激活，请使用管理员提供的登录名登录。'
    await router.replace('/login')
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '激活失败，请重试'
    await session.refresh()
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <main class="auth-page">
    <section class="auth-card">
      <BrandMark />
      <h1>激活账号</h1>
      <p v-if="session.user">当前已登录其他账号。请在独立浏览器中打开邀请链接，或先退出登录。</p>
      <form v-else @submit.prevent="activate">
        <fieldset :disabled="busy">
          <label
            >设置密码<input
              name="password"
              type="password"
              required
              minlength="12"
              maxlength="128"
              autocomplete="new-password"
              placeholder="12 至 128 个字符"
          /></label>
          <label
            >确认密码<input
              name="confirm"
              type="password"
              required
              minlength="12"
              maxlength="128"
              autocomplete="new-password"
          /></label>
          <p v-if="error" role="alert">{{ error }}</p>
          <button>激活账号</button>
        </fieldset>
      </form>
      <RouterLink :to="session.user ? '/' : '/login'">{{
        session.user ? '返回工作台' : '返回登录'
      }}</RouterLink>
    </section>
  </main>
</template>
<style scoped>
a {
  display: block;
  text-align: center;
  margin-top: 18px;
  color: #00796e;
}
</style>
