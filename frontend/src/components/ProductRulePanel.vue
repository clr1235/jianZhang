<script setup lang="ts">
import { computed, ref } from 'vue'
import { previewRows, ruleError, type Draft } from '../api/products'
const draft = defineModel<Draft>({ required: true })
const selected = ref(0)
const index = computed(() => (draft.value.variants[selected.value] ? selected.value : 0))
const choices = computed(() => {
  const keys = draft.value.variants.flatMap((v) => v.attributes.map((a) => a.name.trim()))
  // Keep removed attributes visible until the administrator explicitly unchecks them.
  return [...new Set([...keys, ...draft.value.requiredAttributes])].filter(
    (k) => k && k !== '商品' && k !== '数量',
  )
})
const rows = computed(() => previewRows(draft.value, index.value))
const warning = computed(() => ruleError(draft.value))
</script>
<template>
  <div class="rules">
    <section>
      <h2>采购核对规则</h2>
      <div class="toggles">
        <label
          ><input
            v-model="draft.mode"
            type="radio"
            name="checkMode"
            value="SPEC"
          />按规格核对</label
        >
        <label
          ><input
            v-model="draft.mode"
            type="radio"
            name="checkMode"
            value="BASIC"
          />固定款（仅商品和数量）</label
        >
      </div>
      <strong>必核项目</strong>
      <div class="toggles">
        <label v-for="base in ['商品', '数量']" :key="base"
          ><input type="checkbox" checked disabled />{{ base }}</label
        >
        <template v-if="draft.mode === 'SPEC'">
          <label v-for="key in choices" :key="key"
            ><input v-model="draft.requiredAttributes" type="checkbox" :value="key" />{{
              key
            }}</label
          >
        </template>
      </div>
      <small v-if="draft.mode === 'SPEC'"
        >从上方变体属性中选择。所有启用的 SKU 都须填写选中的属性。</small
      >
      <small v-if="draft.mode === 'BASIC'">保留变体属性，核对时只显示商品与数量。</small>
      <p v-if="warning" class="warning">{{ warning }}</p>
    </section>
    <section>
      <div class="row">
        <h2>录单预览</h2>
        <small>示例数量为 1 件</small>
      </div>
      <select v-if="draft.variants.length > 1" v-model="selected" aria-label="预览 SKU">
        <option v-for="(variant, i) in draft.variants" :key="i" :value="i">
          {{ variant.sku || '变体 ' + (i + 1) }}{{ variant.enabled ? '' : '（已停用）' }}
        </option>
      </select>
      <p v-if="draft.mode === 'UNSET'" class="hint">选择核对方式后查看录单项目。</p>
      <dl v-else aria-label="录单预览">
        <template v-for="row in rows" :key="row.label"
          ><dt>{{ row.label }}</dt>
          <dd :class="{ warning: !row.value }">{{ row.value || '待填写' }}</dd></template
        >
      </dl>
    </section>
  </div>
</template>
<style scoped>
.rules {
  display: grid;
  grid-template-columns: minmax(0, 1.25fr) minmax(0, 1fr);
  gap: 16px;
}
.rules section {
  align-content: start;
}
.rules .toggles input[type='radio'] {
  width: 16px;
  min-height: 16px;
  height: 16px;
  padding: 0;
  accent-color: #008578;
  margin: 0;
}
dl {
  margin: 0;
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 2fr);
  gap: 14px;
  border-radius: 10px;
  padding: 18px;
  background: #edf9f6;
  overflow-wrap: anywhere;
}
dt {
  color: #516779;
}
dd {
  margin: 0;
  color: #006b60;
  font-weight: 600;
}
.warning {
  color: #934600;
}
@media (max-width: 840px) {
  .rules {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
