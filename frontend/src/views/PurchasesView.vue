<script setup lang="ts">
import { useScopeStore } from '../stores/scope'
import PurchasePanel from '../components/PurchasePanel.vue'
import './settings.css'
const scope = useScopeStore()
</script>
<template>
  <div class="settings">
    <h1>采购管理</h1>
    <PurchasePanel :key="scope.storeId ?? 0" :store-id="scope.storeId" />
  </div>
</template>
