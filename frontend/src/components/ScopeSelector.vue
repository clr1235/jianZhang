<script setup lang="ts">
import { computed } from 'vue'
import { Shop, Location } from '@element-plus/icons-vue'
import { useScopeStore } from '../stores/scope'

const scope = useScopeStore()
const store = computed({ get: () => scope.storeId, set: scope.selectStore })
</script>

<template>
  <div class="filters">
    <label
      ><Shop />
      <select v-model="store" aria-label="店铺" :disabled="!scope.stores.length">
        <option :value="null">{{ scope.stores.length ? '全部店铺' : '暂无店铺' }}</option>
        <option v-for="item in scope.stores" :key="item.id" :value="item.id">
          {{ item.name }}
        </option>
      </select>
    </label>
    <label
      ><Location />
      <select v-model="scope.siteId" aria-label="站点" :disabled="!scope.sites.length">
        <option :value="null">{{ scope.sites.length ? '全部站点' : '暂无站点' }}</option>
        <option v-for="item in scope.sites" :key="item.id" :value="item.id">{{ item.name }}</option>
      </select>
    </label>
  </div>
</template>

<style scoped>
.filters,
label {
  display: flex;
  gap: 8px;
  align-items: center;
}
.filters {
  gap: 24px;
}
svg {
  width: 19px;
  height: 19px;
}
select {
  border: 0;
  background: transparent;
  max-width: 140px;
  min-height: 36px;
  color: inherit;
  font: inherit;
  font-weight: 600;
  cursor: pointer;
}
label:has(:disabled) {
  color: #627488;
}
select:disabled {
  cursor: not-allowed;
  opacity: 1;
}
@media (max-width: 570px) {
  .filters {
    width: 100%;
    order: 1;
    gap: 12px;
    border-top: 1px solid #edf1f6;
    padding-top: 8px;
  }
  label {
    flex: 1;
    min-width: 0;
  }
  select {
    min-width: 0;
    flex: 1;
  }
}
</style>
