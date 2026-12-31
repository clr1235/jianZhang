<script setup lang="ts">
import { ref } from 'vue'
import { products } from '../api/products'
import { match, sales, serializeItem, type Item, type Scope } from '../api/sales'
import { useSessionStore } from '../stores/session'
const props = defineProps<{ scope: Scope; position: number; removable: boolean }>()
const emit = defineEmits<{ remove: []; busy: [boolean] }>()
const item = defineModel<Item>({ required: true })
const session = useSessionStore()
const message = ref('')
const error = ref('')
const options = ref<{ sku: string; name: string }[]>([])
async function run(task: () => Promise<void>) {
  emit('busy', true)
  error.value = ''
  message.value = ''
  try {
    await task()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '操作失败，请重试'
  } finally {
    emit('busy', false)
  }
}
async function lookup(sku: string) {
  const [entry] = await sales.lookup(props.scope, sku)
  if (entry) {
    match(item.value, entry)
    options.value = []
  } else
    message.value = item.value.skuId
      ? '原销售 SKU 已变更，请移除此行并重新选择商品'
      : '未匹配档案，可按临时商品录入。'
}
function search() {
  return run(async () => {
    const sku = item.value.sku.trim()
    options.value = []
    if (sku) await lookup(sku)
    if (item.value.skuId) return
    const page = await products.list({ ...props.scope, keyword: sku, mode: '', page: 1 })
    options.value = page.items
      .filter((row) => row.productEnabled && row.variant.enabled)
      .map((row) => ({ sku: row.variant.sku, name: row.name }))
    if (!sku && !options.value.length) message.value = '没有可用档案，可直接录入临时商品。'
  })
}
function archive() {
  return run(async () => {
    const line = serializeItem(item.value)
    if (!line.sku) throw new Error('转为档案前请补充销售 SKU')
    if (line.salePieces !== 1 || line.packPieces !== 1)
      throw new Error('多件包装请先在商品管理中建立档案和默认采购来源')
    await products.save(
      {
        ...props.scope,
        name: line.name,
        mode: line.mode,
        enabled: true,
        requiredAttributes: line.requiredAttributes,
        variants: [{ sku: line.sku, enabled: true, attributes: item.value.attributes }],
      },
      session.state!.csrfToken,
    )
    await lookup(line.sku)
    message.value = '已单独保存商品档案'
  })
}
</script>
<template>
  <section>
    <div class="row">
      <h2>
        商品 {{ position }}
        <small :class="{ on: item.skuId }">{{
          item.skuId ? '已匹配档案' : '临时商品 / 匹配档案'
        }}</small>
      </h2>
      <button v-if="removable" type="button" @click="emit('remove')">移除此行</button>
    </div>
    <div class="pair">
      <div class="lookup">
        <label
          >销售 SKU<input
            v-model.trim="item.sku"
            :readonly="!!item.skuId"
            maxlength="100"
            placeholder="临时商品可不填"
            @keydown.enter.prevent="!item.skuId && search()"
        /></label>
        <button v-if="!item.skuId" type="button" class="on" @click="search">匹配档案</button>
        <button
          v-else-if="!item.lineId"
          type="button"
          class="on"
          @click="run(() => lookup(item.sku))"
        >
          刷新档案
        </button>
      </div>
      <label
        >商品名称<input
          v-model.trim="item.name"
          required
          maxlength="160"
          :readonly="!!item.skuId"
          placeholder="填写临时商品名称"
      /></label>
    </div>
    <div v-if="options.length" class="chips">
      <button
        v-for="option in options"
        :key="option.sku"
        type="button"
        @click="run(() => lookup(option.sku))"
      >
        {{ option.name }} · {{ option.sku }}
      </button>
    </div>
    <small v-if="message">{{ message }}</small>
    <div class="pair">
      <label
        >销售数量（份）<input
          v-model.number="item.quantity"
          type="number"
          required
          min="1"
          max="2147483647"
      /></label>
      <label
        >本行销售总额<input
          v-model.trim="item.lineTotal"
          inputmode="decimal"
          required
          pattern="[0-9]{1,15}(\.[0-9]{1,4})?"
          placeholder="已含数量，填原币总额"
      /></label>
    </div>
    <template v-if="item.skuId">
      <div class="chips hint">
        <strong>{{ item.mode === 'SPEC' ? '按规格核对' : '固定款' }}</strong>
        <span v-for="attr in item.attributes.filter((a) => a.required)" :key="attr.name"
          >{{ attr.name }} · {{ attr.value }}（必核）</span
        >
        <small>每份 {{ item.salePieces }} 件 · 每包 {{ item.packPieces }} 件</small>
      </div>
    </template>
    <template v-else>
      <div class="toggles">
        <strong>核对方式</strong>
        <label
          ><input
            v-model="item.mode"
            type="radio"
            :name="'rule' + item.key"
            value="BASIC"
            required
          />固定款</label
        >
        <label
          ><input
            v-model="item.mode"
            type="radio"
            :name="'rule' + item.key"
            value="SPEC"
          />按规格核对</label
        >
        <button
          type="button"
          class="on"
          @click="item.attributes.push({ name: '', value: '', required: true })"
        >
          ＋ 添加属性
        </button>
      </div>
      <div v-for="(attr, i) in item.attributes" :key="i" class="attrs">
        <input
          v-model.trim="attr.name"
          required
          aria-label="属性名称"
          maxlength="40"
          placeholder="如 颜色"
        />
        <input
          v-model.trim="attr.value"
          required
          aria-label="属性值"
          maxlength="160"
          placeholder="如 雾蓝色"
        />
        <div class="toggles">
          <label v-if="item.mode === 'SPEC'"
            ><input v-model="attr.required" type="checkbox" />必核</label
          >
          <button type="button" @click="item.attributes.splice(i, 1)">移除</button>
        </div>
      </div>
      <details>
        <summary>包装换算 · 每份 {{ item.salePieces }} 件 / 每包 {{ item.packPieces }} 件</summary>
        <div class="pair">
          <label
            >销售每份件数<input
              v-model.number="item.salePieces"
              required
              min="1"
              type="number"
              max="2147483647"
          /></label>
          <label
            >采购每包件数<input
              v-model.number="item.packPieces"
              required
              min="1"
              type="number"
              max="2147483647"
          /></label>
        </div>
      </details>
      <div v-if="session.user?.roleCode === 'ADMIN' && item.sku && item.name" class="row">
        <small>建档会立即保存商品，独立于订单。</small
        ><button type="button" @click="archive">转为商品档案</button>
      </div>
    </template>
    <p v-if="error" role="alert">{{ error }}</p>
  </section>
</template>
<style scoped>
.lookup,
.attrs {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 8px;
  align-items: end;
}
.attrs {
  grid-template-columns: repeat(2, minmax(0, 1fr)) auto;
  align-items: center;
}
.lookup button {
  height: 42px;
}
section .toggles input[type='radio'] {
  width: 16px;
  height: 16px;
  min-height: 16px;
  padding: 0;
  margin: 0;
  accent-color: #008578;
}
summary {
  cursor: pointer;
  color: #526982;
  font-size: 13px;
}
details[open] summary {
  margin-bottom: 12px;
}
.chips button {
  max-width: 100%;
  overflow-wrap: anywhere;
}
@media (max-width: 650px) {
  .attrs {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .attrs .toggles {
    grid-column: 1/-1;
  }
}
</style>
