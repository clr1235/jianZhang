<script setup lang="ts">
import { Shop, Location, User, Coin, Wallet, Folder } from '@element-plus/icons-vue'
import '../views/settings.css'
</script>
<template>
  <nav aria-label="系统设置">
    <RouterLink to="/settings/stores"><Shop />店铺管理</RouterLink>
    <RouterLink to="/settings/sites"><Location />站点管理</RouterLink>
    <RouterLink to="/settings/rates"><Coin />汇率管理</RouterLink>
    <RouterLink to="/settings/references"><Folder />常用资料</RouterLink>
    <RouterLink to="/settings/accounts"><Wallet />收付款账户</RouterLink>
    <RouterLink to="/settings/members"><User />用户管理</RouterLink>
  </nav>
</template>
<style scoped>
@media (max-width: 570px) {
  .settings nav {
    gap: 12px;
  }
  .settings nav a {
    font-size: 14px;
    padding-inline: 0;
  }
  .settings nav svg {
    display: none;
  }
}
</style>
