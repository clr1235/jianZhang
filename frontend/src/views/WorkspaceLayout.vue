<script setup lang="ts">
import { useRouter } from 'vue-router'
import {
  House,
  ShoppingCart,
  Box,
  Tickets,
  Setting,
  Lock,
  SwitchButton,
} from '@element-plus/icons-vue'
import BrandMark from '../components/BrandMark.vue'
import { useCatalogStore } from '../stores/catalog'
import ScopeSelector from '../components/ScopeSelector.vue'
import { useSessionStore } from '../stores/session'

const session = useSessionStore()
const catalog = useCatalogStore()
const router = useRouter()

async function logout() {
  await session.execute({ path: 'logout', body: null })
  if (!session.user && !session.offline) await router.replace('/login')
}
</script>

<template>
  <div v-if="session.user" class="workspace">
    <aside>
      <BrandMark />
      <nav aria-label="主导航">
        <RouterLink to="/"><House />工作台</RouterLink>
        <RouterLink to="/sales" :class="{ active: $route.path.startsWith('/sales/') }"
          ><Tickets />销售订单</RouterLink
        >
        <RouterLink to="/purchases"><ShoppingCart />国内采购</RouterLink>
        <RouterLink to="/products"><Box />商品管理</RouterLink>
        <RouterLink
          v-if="session.user.roleCode === 'ADMIN'"
          to="/settings/stores"
          :class="{ active: $route.meta.admin }"
          ><Setting />系统设置</RouterLink
        >
        <RouterLink to="/account"><Lock />账号安全</RouterLink>
      </nav>
    </aside>
    <header>
      <ScopeSelector v-if="!$route.path.startsWith('/sales/')" /><strong v-else>销售订单</strong>
      <span class="currency">记账币种 CNY</span>
      <RouterLink class="profile" to="/account" title="账号安全">
        <b>{{ session.user.displayName.slice(0, 1) }}</b><span>{{ session.user.displayName }}</span>
      </RouterLink>
      <button :disabled="session.busy" @click="logout"><SwitchButton />退出登录</button>
    </header>
    <main>
      <p v-if="session.error && $route.path === '/'" role="alert">{{ session.error }}</p>
      <p v-if="catalog.error" role="alert">
        {{ catalog.error }} <button @click="catalog.load()">重新加载</button>
      </p>
      <RouterView v-else :key="$route.path" />
    </main>
  </div>
</template>

<style scoped>
.workspace {
  min-height: 100dvh;
  display: grid;
  grid-template-columns: 212px minmax(0, 1fr);
  grid-template-rows: auto 1fr;
  color: #192c44;
  background: #f1f6fa;
}
aside {
  grid-row: span 2;
  padding: 0 14px;
  background: white;
  border-right: 1px solid #dde6ef;
}
.brand {
  height: 72px;
  padding-left: 18px;
}
nav {
  display: grid;
  gap: 8px;
  margin-top: 20px;
}
a,
button {
  display: flex;
  align-items: center;
  gap: 10px;
  color: inherit;
  font: inherit;
  text-decoration: none;
  font-weight: 550;
}
nav a {
  padding: 13px 18px;
  border-radius: 9px;
}
nav svg,
button svg {
  width: 19px;
  height: 19px;
}
nav .active,
nav .router-link-exact-active {
  background: #ddf6f1;
  color: #007b70;
}
a:hover,
button:hover {
  color: #007b70;
}
header {
  background: white;
  border-bottom: 1px solid #dde6ef;
  min-height: 72px;
  display: flex;
  align-items: center;
  gap: 20px;
  padding: 12px 28px;
  font-size: 14px;
}
.currency {
  margin-left: auto;
  border-right: 1px solid #dbe4eb;
  padding-right: 20px;
}
.profile b {
  display: grid;
  place-items: center;
  background: #ddf6f1;
  color: #007b70;
  border-radius: 50%;
  width: 34px;
  height: 34px;
}
.profile span {
  max-width: 9em;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
button {
  border: 0;
  background: none;
  cursor: pointer;
  padding: 6px 0;
  gap: 6px;
}
main {
  padding: 32px clamp(18px, 3vw, 52px);
}
[role='alert'] {
  color: #ad352b;
}
@media (max-width: 1050px) {
  .currency {
    display: none;
  }
  .profile {
    margin-left: auto;
  }
}
@media (max-width: 860px) {
  .workspace {
    display: block;
  }
  aside,
  nav {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin: 0;
  }
  .brand {
    height: 60px;
    padding: 0;
    font-size: 20px;
  }
  nav a {
    font-size: 14px;
    padding: 9px;
    gap: 4px;
  }
  header {
    flex-wrap: wrap;
    padding: 12px 16px;
    gap: 12px;
    min-height: auto;
  }
  .profile span {
    display: none;
  }
  main {
    padding-top: 22px;
  }
}
@media (max-width: 570px) {
  .profile {
    margin-left: 0;
  }
  header {
    justify-content: space-between;
  }
  aside {
    flex-wrap: wrap;
  }
  nav {
    flex-wrap: wrap;
    gap: 2px;
  }
  nav a {
    padding: 8px 5px;
  }
  nav svg {
    display: none;
  }
}
</style>
