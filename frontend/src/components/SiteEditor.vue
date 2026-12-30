<script setup lang="ts">
import { computed, reactive } from 'vue'
import { useCatalogStore, type Marketplace } from '../stores/catalog'
import type { SiteDraft } from '../api/settings'

const props = defineProps<{ item?: Marketplace }>()
const emit = defineEmits<{ save: [draft: SiteDraft]; cancel: [] }>()
const catalog = useCatalogStore()
const draft = reactive<SiteDraft>({
  name: props.item?.name ?? '',
  code: props.item?.code ?? '',
  currency: props.item?.currency ?? '',
  timeZone: props.item?.timeZone ?? '',
  enabled: props.item?.enabled ?? true,
  version: props.item?.version,
})
const linked = computed(() =>
  catalog.data.stores.filter((store) => props.item && store.siteIds.includes(props.item.id)),
)
const presets = [
  { code: 'US', name: '美国站', currency: 'USD', timeZone: 'America/Los_Angeles' },
  { code: 'CA', name: '加拿大站', currency: 'CAD', timeZone: 'America/Toronto' },
  { code: 'DE', name: '德国站', currency: 'EUR', timeZone: 'Europe/Berlin' },
  { code: 'JP', name: '日本站', currency: 'JPY', timeZone: 'Asia/Tokyo' },
  { code: 'UK', name: '英国站', currency: 'GBP', timeZone: 'Europe/London' },
  { code: 'FR', name: '法国站', currency: 'EUR', timeZone: 'Europe/Paris' },
]
const timeZones = Intl.supportedValuesOf('timeZone')
const currencies = Intl.supportedValuesOf('currency')
const templates = computed(() =>
  presets.filter((p) => !catalog.data.sites.some((site) => site.code === p.code)),
)
</script>
<template>
  <form @submit.prevent="emit('save', { ...draft, currency: draft.currency.toUpperCase() })">
    <div v-if="!item && templates.length" class="presets">
      <small>快速填写</small>
      <button
        v-for="preset in templates"
        :key="preset.code"
        type="button"
        @click="Object.assign(draft, preset)"
      >
        {{ preset.name }}
      </button>
    </div>
    <div class="pair">
      <label
        >站点名称<input v-model.trim="draft.name" required maxlength="64" placeholder="例如 美国站"
      /></label>
      <label
        >站点代码<input
          v-model.trim="draft.code"
          required
          maxlength="16"
          :readonly="!!item"
          pattern="[A-Za-z0-9_\-]+"
          title="使用英文字母、数字、下划线或短横线"
          placeholder="保存后不可修改"
      /></label>
    </div>
    <label
      >默认币种<input
        v-model.trim="draft.currency"
        list="currencies"
        pattern="[a-zA-Z]{3}"
        maxlength="3"
        required
        placeholder="例如 USD"
    /></label>
    <datalist id="currencies">
      <option v-for="code in currencies" :key="code" :value="code" />
    </datalist>
    <label
      >业务时区<input
        v-model.trim="draft.timeZone"
        list="zones"
        maxlength="64"
        required
        placeholder="例如 America/Los_Angeles"
    /></label>
    <datalist id="zones"><option v-for="zone in timeZones" :key="zone" :value="zone" /></datalist>
    <small>用于确定站点当地的下单日期，请按实际业务时区填写。</small>
    <div class="toggles">
      <label
        ><input
          v-model="draft.enabled"
          type="checkbox"
          :disabled="!!linked.length"
        />启用站点</label
      >
    </div>
    <p v-if="linked.length" class="hint">
      {{ linked.map((store) => store.name).join('、') }}
      已开通。请先在店铺管理取消关联，再停用站点。
    </p>
    <div class="actions">
      <button type="button" @click="emit('cancel')">取消</button
      ><button class="primary">{{ item ? '保存修改' : '保存站点' }}</button>
    </div>
  </form>
</template>
