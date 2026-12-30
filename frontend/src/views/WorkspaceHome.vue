<script setup lang="ts">
import { useSessionStore } from '../stores/session'
import { useCatalogStore } from '../stores/catalog'
import { useScopeStore } from '../stores/scope'

const session = useSessionStore()
const catalog = useCatalogStore()
const scope = useScopeStore()
</script>

<template>
  <h1>工作台</h1>
  <section v-if="!scope.stores.length">
    <svg width="190" height="145" viewBox="0 0 190 145" aria-hidden="true">
      <ellipse cx="95" cy="127" rx="84" ry="7" fill="#e6f1f4" />
      <circle cx="95" cy="71" r="66" fill="#edf9f6" />
      <path
        d="M12 61h14m-7-7v14m141-36h12m-6-6v12"
        stroke="#77cec3"
        stroke-width="3"
        stroke-linecap="round"
      />
      <rect
        x="40"
        y="50"
        width="110"
        height="76"
        rx="5"
        fill="#fff"
        stroke="#86c6bc"
        stroke-width="2"
      />
      <path d="M31 55 48 22h94l17 33v7H31Z" fill="#a2e3d8" />
      <path d="M31 55 48 22h19L57 55Zm51 0 4-33h18l4 33Zm51 0-10-33h19l17 33Z" fill="#12ac97" />
      <path
        d="M31 55h26a13 13 0 0 1-26 0m51 0h26a13 13 0 0 1-26 0m51 0h26a13 13 0 0 1-26 0"
        fill="#008778"
      />
      <path d="M57 55h25a12.5 12.5 0 0 1-25 0m51 0h25a12.5 12.5 0 0 1-25 0" fill="#77cdbf" />
      <rect x="54" y="80" width="43" height="30" rx="3" fill="#cae6f3" />
      <path d="M62 101 76 87m-5 16 14-14" stroke="white" stroke-width="3" />
      <path d="M109 126V79h27v47" fill="#448599" />
      <circle cx="116" cy="102" r="2" fill="white" />
      <path d="M43 126c-22-9-19-31-11-26 4 3 7 8 8 15 3-25 21-16 3 11" fill="#42b6a3" />
    </svg>
    <template v-if="session.user?.roleCode === 'ADMIN'">
      <h2>{{ catalog.data.stores.length ? '暂无启用的店铺' : '还没有店铺' }}</h2>
      <p>先维护亚马逊站点，再为店铺选择已开通的站点。</p>
      <RouterLink v-if="!catalog.available.length" to="/settings/sites">去设置站点 →</RouterLink>
      <RouterLink v-else to="/settings/stores">去管理店铺 →</RouterLink>
    </template>
    <template v-else>
      <h2>暂无可访问的店铺</h2>
      <p>请联系管理员为你分配店铺。</p>
    </template>
  </section>
  <section v-else>
    <h2>{{ scope.stores.find((store) => store.id === scope.storeId)?.name ?? '全部店铺' }}</h2>
    <p>
      {{ scope.sites.find((site) => site.id === scope.siteId)?.name ?? '全部站点' }} ·
      可在顶部切换查看范围
    </p>
    <RouterLink v-if="session.user?.roleCode === 'ADMIN'" to="/settings/stores"
      >管理店铺和站点 →</RouterLink
    >
  </section>
</template>
<style scoped>
h1 {
  margin: 0 0 20px;
  font-size: 26px;
}
section {
  background: white;
  border: 1px solid #dfe9f1;
  border-radius: 14px;
  min-height: clamp(390px, 62vh, 620px);
  padding: 36px 20px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  text-align: center;
}
h2 {
  margin: 18px 0 6px;
  font-size: 21px;
}
p {
  color: #5b6e82;
  margin: 0;
  line-height: 1.8;
}
a {
  color: #00796e;
  margin-top: 20px;
  font-weight: 600;
  text-decoration: none;
}
</style>
