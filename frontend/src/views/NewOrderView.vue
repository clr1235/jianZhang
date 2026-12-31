<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useScopeStore } from '../stores/scope'
import { useSessionStore } from '../stores/session'
import { useCatalogStore } from '../stores/catalog'
import { blankItem, sales, totals, type Order, type Exchange } from '../api/sales'
import SalesItemEditor from '../components/SalesItemEditor.vue'
import './settings.css'

const session = useSessionStore()
const scope = useScopeStore()
const catalog = useCatalogStore()
const initialStore = scope.stores.find((shop) => shop.sites.some((s) => s.id === scope.siteId))
const storeId = ref(scope.storeId ?? initialStore?.id ?? scope.stores[0]?.id ?? 0)
const store = computed(() => scope.stores.find((row) => row.id === storeId.value))
const marketplaceId = ref(
  scope.siteId ?? store.value?.defaultSiteId ?? store.value?.sites[0]?.id ?? 0,
)
const site = computed(() => catalog.data.sites.find((row) => row.id === marketplaceId.value))
const context = computed(() => ({ storeId: storeId.value, marketplaceId: marketplaceId.value }))
function today() {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: site.value?.timeZone ?? 'Asia/Shanghai',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts()
  return ['year', 'month', 'day'].map((type) => parts.find((p) => p.type === type)?.value).join('-')
}
let sequence = 0
function empty(date: string): Order {
  return {
    ...context.value,
    orderNo: '',
    orderedOn: date,
    platformFee: '',
    note: '',
    items: [blankItem(++sequence)],
  }
}
const draft = ref(empty(today()))
const busy = ref(false)
const error = ref('')
const saved = ref('')
const complete = ref(false)
const savedId = ref<number>()
const exchange = ref<Exchange>()
const rateError = ref('')
const loadingRate = ref(false)
const amounts = computed(() =>
  totals(
    draft.value.items.map((line) => line.lineTotal),
    draft.value.platformFee,
    exchange.value?.rateToCny,
  ),
)
const locked = computed(
  () =>
    !!(
      draft.value.orderNo ||
      draft.value.platformFee ||
      draft.value.note ||
      draft.value.items.length > 1 ||
      draft.value.items.some(
        (i) =>
          i.sku ||
          i.name ||
          i.mode ||
          i.lineTotal ||
          i.attributes.length ||
          i.quantity !== 1 ||
          i.salePieces !== 1 ||
          i.packPieces !== 1,
      )
    ),
)
function switchScope(shopChanged: boolean) {
  if (shopChanged)
    marketplaceId.value = store.value?.defaultSiteId ?? store.value?.sites[0]?.id ?? 0
  draft.value = empty(today())
  error.value = ''
  saved.value = ''
}
let generation = 0
async function refreshRate() {
  const request = ++generation
  exchange.value = undefined
  rateError.value = ''
  loadingRate.value = false
  if (!marketplaceId.value || !draft.value.orderedOn) return
  loadingRate.value = true
  try {
    const result = await sales.exchange(context.value, draft.value.orderedOn)
    if (request !== generation) return
    if (result.currency !== site.value?.currency) {
      rateError.value = '站点币种已变更，请刷新页面重新核对'
      return
    }
    exchange.value = result
  } catch {
    if (request === generation) rateError.value = '汇率加载失败，请重试'
  } finally {
    if (request === generation) loadingRate.value = false
  }
}
watch(() => [storeId.value, marketplaceId.value, draft.value.orderedOn], refreshRate, {
  immediate: true,
})
function clear() {
  complete.value = false
  draft.value = empty(draft.value.orderedOn || today())
  error.value = ''
  saved.value = ''
}
function resetOrder() {
  if (!locked.value || globalThis.confirm('确定清空尚未保存的本单内容？')) clear()
}
function removeItem(index: number) {
  draft.value.items.splice(index, 1)
  if (!draft.value.items.length) addItem()
}
function addItem() {
  draft.value.items.push(blankItem(++sequence))
}
async function save(another: boolean) {
  if (busy.value || complete.value) return
  busy.value = true
  error.value = ''
  saved.value = ''
  try {
    const result = await sales.save(draft.value, session.state!.csrfToken)
    savedId.value = result.id
    const receipt =
      '已保存 ' +
      result.orderNo +
      ' · ' +
      result.currency +
      ' ' +
      result.salesTotal +
      (result.rateToCny ? '' : ' · 汇率待补')
    if (another) clear()
    else complete.value = true
    saved.value = receipt
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '保存失败，请稍后重试'
  } finally {
    busy.value = false
  }
}
const form = ref<globalThis.HTMLFormElement>()
function saveNext() {
  if (form.value?.reportValidity()) void save(true)
}
</script>
<template>
  <div class="settings sales">
    <RouterLink to="/sales">← 返回销售订单</RouterLink>
    <div class="row title">
      <h1>新增销售订单</h1>
      <small>FBM 自发货</small>
    </div>
    <p v-if="!scope.stores.length" class="hint">暂无可用店铺和站点，请联系管理员开通。</p>
    <template v-else>
      <p v-if="saved" role="status">{{ saved }}</p>
      <section v-if="complete">
        <h2>订单已保存</h2>
        <RouterLink :to="'/sales/' + savedId">查看订单并录入国内采购 →</RouterLink>
        <div><button class="primary" @click="clear">继续新增</button></div>
      </section>
      <form v-else ref="form" @submit.prevent="save(false)">
        <fieldset :disabled="busy">
          <section>
            <div class="row">
              <h2>订单信息</h2>
              <small v-if="locked">更换店铺或站点前请先清空本单</small>
            </div>
            <div class="pair">
              <label
                >店铺<select
                  v-model="storeId"
                  aria-label="订单店铺"
                  :disabled="locked"
                  @change="switchScope(true)"
                >
                  <option v-for="s in scope.stores" :key="s.id" :value="s.id">{{ s.name }}</option>
                </select></label
              >
              <label
                >站点<select
                  v-model="marketplaceId"
                  aria-label="订单站点"
                  :disabled="locked"
                  @change="switchScope(false)"
                >
                  <option v-for="s in store?.sites" :key="s.id" :value="s.id">{{ s.name }}</option>
                </select></label
              >
              <label>订单日期<input v-model="draft.orderedOn" required type="date" /></label>
              <label
                >亚马逊订单号<input
                  v-model.trim="draft.orderNo"
                  required
                  maxlength="64"
                  pattern="[A-Za-z0-9_\-]+"
                  placeholder="113-4826190-7352104"
              /></label>
            </div>
          </section>
          <SalesItemEditor
            v-for="(line, index) in draft.items"
            :key="line.key"
            :model-value="line"
            :position="index + 1"
            :scope="context"
            :removable="draft.items.length > 1 || !!line.skuId"
            @update:model-value="draft.items[index] = $event"
            @remove="removeItem(index)"
            @busy="busy = $event"
          />
          <button type="button" class="on" @click="addItem">＋ 添加商品</button>
          <section>
            <label
              >订单备注<input v-model.trim="draft.note" maxlength="1000" placeholder="选填"
            /></label>
          </section>
        </fieldset>
        <section class="summary">
          <div class="row">
            <h2>销售汇总</h2>
            <strong class="on">{{ site?.currency }}</strong>
          </div>
          <div class="row">
            <small>销售总额</small><strong>{{ amounts?.sales ?? '—' }}</strong>
          </div>
          <label
            >预估平台费（整单）<input
              v-model.trim="draft.platformFee"
              :disabled="busy"
              inputmode="decimal"
              pattern="[0-9]{1,15}(\.[0-9]{1,4})?"
              placeholder="原币，未知留空"
          /></label>
          <div class="row">
            <small>预计回款</small><strong>{{ amounts?.net ?? '—' }}</strong>
          </div>
          <div class="hint">
            <div v-if="rateError" class="row">
              {{ rateError }}<button type="button" @click="refreshRate">重试</button>
            </div>
            <template v-else-if="loadingRate">正在查询汇率…</template>
            <template v-else-if="exchange?.rateToCny"
              >1 {{ exchange.currency }} ≈ {{ exchange.rateToCny }} CNY <br /><small
                v-if="exchange.effectiveOn"
                >{{ exchange.effectiveOn }} 起生效</small
              ></template
            >
            <template v-else>汇率待补，可先保存原币金额。</template>
          </div>
          <div class="row">
            <small>销售收入（元）</small><strong>{{ amounts?.salesCny ?? '—' }}</strong>
          </div>
          <div class="row">
            <small>预计回款（元）</small><strong>{{ amounts?.netCny ?? '—' }}</strong>
          </div>
          <div class="profit">
            <div class="row"><strong>预计利润</strong><strong>—</strong></div>
            <small>采购及物流成本待补，暂不计算利润。</small>
          </div>
          <p v-if="error" role="alert">{{ error }}</p>
          <button class="primary" :disabled="busy || loadingRate || !!rateError">保存订单</button>
          <button
            type="button"
            class="on"
            :disabled="busy || loadingRate || !!rateError"
            @click="saveNext"
          >
            保存并继续新增
          </button>
          <button type="button" :disabled="busy" @click="resetOrder">清空本单</button>
        </section>
      </form>
    </template>
  </div>
</template>
<style scoped>
.title,
[role='status'] {
  margin-bottom: 16px;
}
.sales form {
  grid-template-columns: minmax(0, 1fr) minmax(285px, 31%);
  gap: 20px;
  align-items: start;
}
fieldset {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 16px;
}
.summary {
  position: sticky;
  top: 12px;
  overflow-wrap: anywhere;
}
.profit {
  background: #fff5e2;
  border-radius: 10px;
  padding: 14px;
  display: grid;
  gap: 8px;
}
@media (max-width: 1160px) {
  .sales form {
    grid-template-columns: minmax(0, 1fr);
  }
  .summary {
    position: static;
  }
}
</style>
