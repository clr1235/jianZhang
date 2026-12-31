<script setup lang="ts">
import { computed, ref } from 'vue'
import { lineChecks, measureUnit, results, type Context, type History } from '../api/specChecks'
import type { PurchaseDetail } from '../api/purchases'
import type { Detail } from '../api/orderRecords'
import { useSessionStore } from '../stores/session'
import SpecResult from './SpecResult.vue'

const props = defineProps<{ order: Detail; purchase: PurchaseDetail }>()
const session = useSessionStore()
const selected = ref<number>()
const line = computed(() => props.order.items.find((row) => row.lineId === selected.value))
const context = ref<Context>()
const saved = ref<History>()
const error = ref('')
const busy = ref(false)
const tolerances = ref<Record<string, string>>({})
const rows = ref<
  {
    itemId: number
    name: string
    spec: string | null
    quantity: number | null
    verified: boolean
    packPieces: number | null
    sourceId: number | null
  }[]
>([])
const measures = computed(() => line.value?.requiredAttributes.filter(measureUnit) ?? [])
async function select(id: number) {
  if (busy.value) return
  selected.value = id
  context.value = undefined
  saved.value = undefined
  tolerances.value = {}
  error.value = ''
  rows.value = props.purchase.items
    .filter((i) => i.salesItemId === id)
    .map((i) => ({
      itemId: i.id!,
      name: i.name,
      spec: i.actualSpec,
      quantity: i.quantity,
      verified: false,
      packPieces: null,
      sourceId: null,
    }))
  busy.value = true
  try {
    context.value = await lineChecks(props.purchase.header.id, id).context()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '加载核对记录失败'
  } finally {
    busy.value = false
  }
}
async function check() {
  if (!line.value || !context.value || busy.value) return
  busy.value = true
  error.value = ''
  saved.value = undefined
  try {
    const entry = await lineChecks(props.purchase.header.id, line.value.lineId).run(
      {
        orderVersion: props.order.header.version,
        purchaseVersion: props.purchase.header.version,
        tolerances: Object.fromEntries(
          Object.entries(tolerances.value).filter(([, value]) => value !== ''),
        ),
        items: rows.value.map(({ itemId, packPieces, verified, sourceId }) => ({
          itemId,
          packPieces: packPieces!,
          verified,
          sourceId,
          sourceVersion: context.value?.sources.find((s) => s.id === sourceId)?.version,
        })),
      },
      session.state!.csrfToken,
    )
    saved.value = entry
    context.value.history.unshift(entry)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '比对失败'
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <section class="checks">
    <div class="row">
      <h3>逐行规格比对</h3>
      <small>选择销售行，分行核实商品和每包件数</small>
    </div>
    <div class="tabs">
      <button
        v-for="(sale, index) in order.items"
        :key="sale.lineId"
        type="button"
        :disabled="busy"
        :class="{ primary: selected === sale.lineId }"
        @click="select(sale.lineId)"
      >
        {{ index + 1 }} · {{ sale.name }} {{ sale.sku }}
      </button>
    </div>
    <p v-if="error" role="alert">{{ error }}</p>
    <template v-if="line && context">
      <div>
        <strong>销售要求 · {{ line.quantity }} 份 × {{ line.salePieces }} 件 / 份</strong>
        <p v-if="line.requiredAttributes.length">
          {{
            line.requiredAttributes.map((key) => key + ' · ' + line?.attributes[key]).join(' / ')
          }}
        </p>
        <p v-else>固定款，仅核商品和数量</p>
      </div>
      <form @submit.prevent="check" @input="saved = undefined" @change="saved = undefined">
        <fieldset :disabled="busy">
          <article v-for="item in rows" :key="item.itemId">
            <strong>实购 · {{ item.name }} × {{ item.quantity }} 包</strong>
            <span v-if="item.spec || line.requiredAttributes.length">{{
              item.spec || '未填规格'
            }}</span>
            <div class="pair">
              <label v-if="context.sources.length && line.requiredAttributes.length"
                >实际采购来源<select v-model="item.sourceId">
                  <option :value="null">未选来源，不使用别名</option>
                  <option v-for="source in context.sources" :key="source.id" :value="source.id">
                    {{ source.supplier }} · {{ source.domesticSku || '无货号' }} · 每份
                    {{ source.salePieces }} 件 / 每包 {{ source.packPieces }} 件
                  </option>
                </select></label
              >
              <label
                >实际每包件数<input
                  v-model.number="item.packPieces"
                  type="number"
                  required
                  min="1"
                  max="2147483647"
                  placeholder="请按实物填写"
              /></label>
            </div>
            <div class="toggles">
              <label><input v-model="item.verified" type="checkbox" />已核实为该销售商品</label>
            </div>
          </article>
          <small v-if="!rows.length">该销售行还没有对应的实购行，请在「编辑采购」中指定。</small>
          <small v-else-if="line.requiredAttributes.length"
            >实购规格不明确时，请在「编辑采购」中按“属性名：实购值”补录，多项用分号分隔。</small
          >
          <div v-if="session.user?.roleCode === 'ADMIN' && measures.length" class="pair">
            <label v-for="key in measures" :key="key"
              >本次{{ key }}容差（{{ measureUnit(key) }}）<input
                v-model.trim="tolerances[key]"
                inputmode="decimal"
                pattern="[0-9]{1,6}(\.[0-9]{1,4})?"
                placeholder="0 · 默认严格相等"
            /></label>
          </div>
          <div class="actions"><button class="primary">比对并记录本行</button></div>
        </fieldset>
      </form>
      <SpecResult v-if="saved" :entry="saved" />
      <details v-for="entry in context.history.filter((h) => h.id !== saved?.id)" :key="entry.id">
        <summary>
          历史记录 #{{ entry.id }} · {{ results[entry.snapshot.result] }} · {{ entry.actor }} ·
          {{ new Date(entry.checkedAt).toLocaleString('zh-CN', { timeZone: 'Asia/Shanghai' }) }}
        </summary>
        <SpecResult :entry="entry" />
      </details>
    </template>
  </section>
</template>
<style scoped>
.checks,
fieldset,
article {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 12px;
  min-width: 0;
}
.checks {
  background: #f2f7fa;
  border-radius: 12px;
  padding: 16px;
}
fieldset,
h3,
p {
  margin: 0;
  padding: 0;
  border: 0;
}
.tabs {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}
.tabs button {
  white-space: normal;
  overflow-wrap: anywhere;
  max-width: 100%;
}
article {
  padding: 14px;
  border: 1px solid #dce7ed;
  border-radius: 10px;
  background: white;
}
summary {
  cursor: pointer;
  color: #16635c;
}
</style>
