<script setup lang="ts">
import { computed, reactive, watch } from 'vue'
import { useCatalogStore, type Store } from '../stores/catalog'
import type { StoreDraft } from '../api/settings'

const props = defineProps<{ item?: Store }>()
const emit = defineEmits<{ save: [draft: StoreDraft]; cancel: [] }>()
const catalog = useCatalogStore()
const draft = reactive<StoreDraft>({
  name: props.item?.name ?? '',
  code: props.item?.code ?? '',
  enabled: props.item?.enabled ?? true,
  version: props.item?.version,
  fulfillment: 'FBM',
  siteIds: [...(props.item?.siteIds ?? [])],
  defaultSiteId: props.item?.defaultSiteId ?? null,
  defaultStore: props.item
    ? catalog.data.defaultStoreId === props.item.id
    : !catalog.data.stores.length,
})
const opened = computed(() => catalog.available.filter((site) => draft.siteIds.includes(site.id)))
const primary = computed(() => opened.value.find((site) => site.id === draft.defaultSiteId))
watch(opened, (sites) => {
  if (!primary.value) draft.defaultSiteId = sites[0]?.id ?? null
})
watch(
  () => draft.enabled,
  (enabled) => {
    if (!enabled) draft.defaultStore = false
  },
)
</script>
<template>
  <p v-if="!catalog.available.length && !item" class="hint">
    请先添加并启用站点，再创建店铺。<RouterLink to="/settings/sites">去设置站点 →</RouterLink>
  </p>
  <form v-else @submit.prevent="emit('save', draft)">
    <div class="pair">
      <label
        >店铺名称<input
          v-model.trim="draft.name"
          required
          maxlength="100"
          placeholder="例如 松屿一店"
      /></label>
      <label
        >店铺编码<input
          v-model.trim="draft.code"
          required
          maxlength="32"
          :readonly="!!item"
          pattern="[A-Za-z0-9_\-]+"
          title="使用英文字母、数字、下划线或短横线"
          placeholder="保存后不可修改"
      /></label>
    </div>
    <div class="row">
      <span>已开通站点</span><small>已选 {{ opened.length }} 个</small>
    </div>
    <div class="choices">
      <label
        v-for="site in catalog.available"
        :key="site.id"
        :class="{ checked: draft.siteIds.includes(site.id) }"
      >
        <input v-model="draft.siteIds" type="checkbox" :value="site.id" />{{ site.name }}
      </label>
    </div>
    <div class="pair">
      <label
        >默认站点<select v-model="draft.defaultSiteId" :required="draft.enabled">
          <option :value="null" :disabled="draft.enabled">请选择站点</option>
          <option v-for="site in opened" :key="site.id" :value="site.id">{{ site.name }}</option>
        </select></label
      >
      <label
        >默认配送方式<select v-model="draft.fulfillment" disabled>
          <option value="FBM">FBM 自发货</option>
        </select></label
      >
    </div>
    <div class="toggles">
      <label><input v-model="draft.enabled" type="checkbox" />启用店铺</label>
      <label
        ><input
          v-model="draft.defaultStore"
          type="checkbox"
          :disabled="!draft.enabled"
        />设为我的默认店铺</label
      >
    </div>
    <p v-if="!draft.enabled" class="hint">停用后保留历史资料，店铺不再出现在可选范围中。</p>
    <p v-else-if="primary" class="preview">
      录单预览 {{ draft.name || '店铺' }} / {{ primary.name }} / {{ primary.currency }} / FBM
    </p>
    <p v-else class="hint">启用店铺至少需要开通一个站点。</p>
    <div class="actions">
      <button type="button" @click="emit('cancel')">取消</button>
      <button class="primary" :disabled="draft.enabled && !primary">
        {{ item ? '保存修改' : '保存店铺' }}
      </button>
    </div>
  </form>
</template>
