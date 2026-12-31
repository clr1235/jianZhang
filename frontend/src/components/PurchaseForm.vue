<script setup lang="ts">
import { computed, ref } from 'vue'
import type { Reference } from '../api/references'
import type { Detail } from '../api/orderRecords'
import PasteEditor from './PasteEditor.vue'
import RecognitionHistory from './RecognitionHistory.vue'
import { corrected, cost, type Draft } from '../api/purchases'
import { useCatalogStore } from '../stores/catalog'
const draft = defineModel<Draft>({ required: true })
defineProps<{ options: Reference[]; order?: Detail; busy: boolean }>()
const emit = defineEmits<{ save: [data: Draft]; cancel: [] }>()
const pending = ref(false)
const split = ref(draft.value.goods !== null)
const total = computed(() =>
  split.value ? cost(draft.value.goods, draft.value.freight) : draft.value.total,
)
const catalog = useCatalogStore()
function toggle() {
  if (split.value && total.value) draft.value.total = total.value
  split.value = !split.value
}
function submit() {
  if (pending.value) return
  emit('save', {
    ...draft.value,
    total: total.value,
    goods: split.value ? draft.value.goods : null,
    freight: split.value ? draft.value.freight : null,
  })
}
</script>
<template>
  <fieldset :disabled="busy">
    <form @submit.prevent="submit">
      <div class="row">
        <h2>{{ draft.id ? '编辑采购' : '新增采购' }}</h2>
        <small>人民币 CNY</small>
      </div>
      <div class="pair">
        <label
          >采购店铺<select
            v-model="draft.storeId"
            aria-label="采购店铺"
            required
            :disabled="!!order || !!draft.id"
          >
            <option
              v-for="s in catalog.data.stores.filter((s) => s.enabled || s.id === draft.storeId)"
              :key="s.id"
              :value="s.id"
            >
              {{ s.name }}
            </option>
          </select></label
        >
        <label>采购日期<input v-model="draft.purchasedOn" required type="date" /></label>
        <label
          >采购平台<select v-model="draft.platformId" aria-label="采购平台">
            <option :value="null">暂不填</option>
            <option
              v-if="draft.platformId && !options.some((r) => r.id === draft.platformId)"
              :value="draft.platformId"
              disabled
            >
              历史资料 #{{ draft.platformId }}
            </option>
            <option
              v-for="r in options.filter((r) => r.kind === 'PLATFORM')"
              :key="r.id"
              :value="r.id"
            >
              {{ r.name }}
            </option>
          </select></label
        >
        <label
          >采购单号<input
            v-model.trim="draft.purchaseNo"
            maxlength="100"
            placeholder="国内平台订单号"
        /></label>
        <label
          >中转仓<select v-model="draft.warehouseId" aria-label="中转仓">
            <option :value="null">暂不填</option>
            <option
              v-if="draft.warehouseId && !options.some((r) => r.id === draft.warehouseId)"
              :value="draft.warehouseId"
              disabled
            >
              历史资料 #{{ draft.warehouseId }}
            </option>
            <option
              v-for="r in options.filter((r) => r.kind === 'WAREHOUSE')"
              :key="r.id"
              :value="r.id"
            >
              {{ r.name }}
            </option>
          </select></label
        >
        <label>备注<input v-model.trim="draft.note" maxlength="500" /></label>
      </div>
      <div class="amount">
        <div class="row">
          <strong>采购总成本（含国内运费）</strong
          ><button type="button" class="on" @click="toggle">
            {{ split ? '切换总额快填' : '展开费用明细' }}
          </button>
        </div>
        <template v-if="split">
          <div class="pair">
            <label
              >商品金额<input
                v-model.trim="draft.goods"
                required
                inputmode="decimal"
                pattern="[0-9]{1,15}(\.[0-9]{1,4})?"
            /></label>
            <label
              >国内运费<input
                v-model.trim="draft.freight"
                required
                inputmode="decimal"
                pattern="[0-9]{1,15}(\.[0-9]{1,4})?"
                placeholder="包邮填 0"
            /></label>
          </div>
          <strong>合计 ¥ {{ total || '—' }}</strong>
        </template>
        <input
          v-else
          v-model.trim="draft.total"
          aria-label="含运总成本"
          required
          pattern="[0-9]{1,15}(\.[0-9]{1,4})?"
          inputmode="decimal"
          placeholder="填写含运总额，国内运费只计一次"
        />
      </div>
      <div class="row">
        <h2>实购明细</h2>
        <button
          type="button"
          class="on"
          @click="draft.items.push({ name: '', actualSpec: null, quantity: 1, salesItemId: null })"
        >
          ＋ 添加实购行
        </button>
      </div>
      <small>可先保存成本，稍后按实际采购填写。关联销售行不会自动填入实购规格。</small>
      <PasteEditor
        v-model="draft.items"
        :history="draft.history ?? []"
        @pending="pending = $event"
      />
      <div v-for="(item, i) in draft.items" :key="item.id ?? 'new' + i" class="line">
        <div class="pair">
          <label>实购商品<input v-model.trim="item.name" required maxlength="160" /></label>
          <label
            >采购数量（包）<input
              v-model.number="item.quantity"
              type="number"
              min="1"
              max="2147483647"
              required
          /></label>
          <label
            >实购规格<input
              v-model.trim="item.actualSpec"
              maxlength="500"
              placeholder="按国内订单填写"
          /></label>
          <label v-if="order"
            >对应销售行<select v-model="item.salesItemId" aria-label="对应销售行">
              <option :value="null">暂未指定</option>
              <option v-for="(sale, n) in order.items" :key="sale.lineId" :value="sale.lineId">
                {{ n + 1 }} · {{ sale.name }} {{ sale.sku }}
                {{ Object.values(sale.attributes).join(' / ') }}
              </option>
            </select></label
          >
        </div>
        <label v-if="item.paste || corrected(item, item.original)"
          >修正原因<input
            v-model.trim="item.reason"
            :required="corrected(item, item.original)"
            maxlength="300"
            placeholder="修改识别结果时必填"
        /></label>
        <button type="button" @click="draft.items.splice(i, 1)">移除此行</button>
      </div>
      <RecognitionHistory v-if="draft.history?.length" :history="draft.history" />
      <div class="actions">
        <button type="button" @click="emit('cancel')">取消</button
        ><button class="primary" :disabled="pending || !draft.storeId || !total">保存采购</button>
      </div>
    </form>
  </fieldset>
</template>
<style scoped>
.amount,
.line {
  display: grid;
  gap: 10px;
  padding: 14px;
  border-radius: 10px;
  background: #eff9f6;
  grid-template-columns: minmax(0, 1fr);
}
.line {
  background: #f3f7fb;
}
.line button {
  justify-self: end;
}
</style>
