<script setup lang="ts">
import { useCatalogStore } from './stores/catalog'
import { useRoute, useRouter } from 'vue-router'
import { useSessionStore } from './stores/session'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()

async function reconnect() {
  await session.refresh()
  if (session.offline || route.path === '/activate') return
  if (!session.user) await router.replace('/login')
  else if (route.path === '/login' || (route.meta.admin && session.user.roleCode !== 'ADMIN'))
    await router.replace('/')
  else await useCatalogStore().load()
}
</script>

<template>
  <main v-if="session.offline" class="auth-page">
    <section class="auth-card">
      <h1>暂时无法连接简账</h1>
      <p role="alert">请检查网络或后端服务后重试。</p>
      <button @click="reconnect">重新连接</button>
    </section>
  </main>
  <RouterView
    v-else-if="
      session.state && (session.user || route.path === '/login' || route.path === '/activate')
    "
  />
  <main v-else class="auth-page" role="status">正在连接简账…</main>
</template>
