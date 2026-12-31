<script setup lang="ts">
import { computed, ref } from 'vue'
import type { Reference } from '../api/references'
import type { SourceDraft, Source } from '../api/purchaseSources'
const draft = defineModel<SourceDraft>({ required: true })
const props = defineProps<{
  admin: boolean
  original?: Source
  platforms: Reference[]
  attributes: Record<string, string>
  busy: boolean
}>()
defineEmits<{ save: []; cancel: [] }>()
const locked = computed(() => props.original && props.original.status !== 'PENDING')
const field = ref(Object.keys(props.attributes)[0] ?? '')
function addAlias() {
  const salesValue = props.attributes[field.value]
  if (salesValue)
    draft.value.aliases.push({ attribute: field.value, salesValue, domesticValue: '' })
}
</script>
<template>
  <section>
    <h2>
      {{
        !admin
          ? '建议新来源'
          : original?.status === 'PENDING'
            ? '审核采购来源'
            : original
              ? '编辑采购来源'
              : '新增采购来源'
      }}
    </h2>
    <fieldset :disabled="busy">
      <form @submit.prevent="$emit('save')">
        <div class="pair">
          <label
            >采购平台<select
              v-model="draft.details.platformId"
              required
              :disabled="!!locked"
              aria-label="采购平台"
            >
              <option v-for="platform in platforms" :key="platform.id" :value="platform.id">
                {{ platform.name }}
              </option>
            </select></label
          >
          <label
            >供应商<input
              v-model.trim="draft.details.supplier"
              required
              maxlength="100"
              :readonly="!!locked"
              placeholder="国内店铺或供应商名称"
          /></label>
          <label
            >国内 SKU<input
              v-model.trim="draft.details.domesticSku"
              maxlength="100"
              placeholder="选填"
          /></label>
          <label
            >参考单价（元/包）<input
              v-model.trim="draft.details.referencePrice"
              inputmode="decimal"
              pattern="[0-9]{1,15}(\.[0-9]{1,4})?"
              placeholder="人民币，选填"
          /></label>
          <label
            >销售每份件数<input
              v-model.number="draft.details.salePieces"
              type="number"
              required
              min="1"
              max="2147483647"
          /></label>
          <label
            >采购每包件数<input
              v-model.number="draft.details.packPieces"
              type="number"
              required
              min="1"
              max="2147483647"
          /></label>
        </div>
        <small>按相同的单件单位填写。例如销售一份含两件，采购每包一件，分别填 2 和 1。</small>
        <label
          >推荐采购规格<input
            v-model.trim="draft.details.recommendedSpec"
            maxlength="500"
            placeholder="例如 象牙白 / 140 × 200 cm / 长方形"
        /></label>
        <label
          >采购链接<input
            v-model.trim="draft.details.purchaseUrl"
            type="url"
            maxlength="2048"
            placeholder="https://"
        /></label>
        <template v-if="admin">
          <div v-if="field" class="aliases">
            <strong>确认属性别名</strong>
            <small>仅对当前 SKU 和此来源有效。请核实供应商的叫法后再保存。</small>
            <div class="row">
              <select v-model="field" aria-label="销售属性">
                <option v-for="(value, key) in attributes" :key="key" :value="key">
                  {{ key }} · {{ value }}
                </option>
              </select>
              <button type="button" class="on" @click="addAlias">＋ 添加别名</button>
            </div>
            <div v-for="(alias, i) in draft.aliases" :key="i" class="alias">
              <span>{{ alias.attribute }} · {{ alias.salesValue }}</span>
              <input
                v-model.trim="alias.domesticValue"
                required
                maxlength="160"
                aria-label="供应商别名"
                placeholder="供应商的叫法"
              />
              <button type="button" @click="draft.aliases.splice(i, 1)">移除</button>
            </div>
          </div>
          <div class="toggles">
            <label><input v-model="draft.preferred" type="checkbox" />设为此 SKU 的默认来源</label>
          </div>
          <small v-if="locked"
            >已确认的平台和供应商固定。更换供应商请新增来源，单独核实别名。</small
          >
        </template>
        <div class="actions">
          <button type="button" @click="$emit('cancel')">取消</button>
          <button class="primary">
            {{
              !admin
                ? '提交建议'
                : original?.status === 'PENDING'
                  ? '确认并启用'
                  : original?.status === 'DISABLED'
                    ? '保存并启用'
                    : '保存对应关系'
            }}
          </button>
        </div>
      </form>
    </fieldset>
  </section>
</template>
<style scoped>
.aliases {
  display: grid;
  gap: 10px;
  border-top: 1px solid #e2ebf1;
  padding-top: 16px;
}
.aliases select {
  flex: 1;
  margin: 0;
}
.alias {
  display: grid;
  align-items: center;
  gap: 10px;
  grid-template-columns: minmax(0, 1fr) minmax(0, 2fr) auto;
  overflow-wrap: anywhere;
}
@media (max-width: 570px) {
  .alias span {
    grid-column: 1/-1;
  }
  .alias {
    grid-template-columns: minmax(0, 1fr) auto;
  }
}
</style>
