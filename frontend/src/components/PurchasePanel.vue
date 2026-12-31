<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { references, type Reference } from '../api/references'
import {
  purchases,
  fromPurchase,
  type PurchaseRow,
  type PurchaseDetail,
  type Draft,
} from '../api/purchases'
import type { Detail } from '../api/orderRecords'
import { useSessionStore } from '../stores/session'
import { useCatalogStore } from '../stores/catalog'
import SpecCheckPanel from './SpecCheckPanel.vue'
import RecognitionHistory from './RecognitionHistory.vue'
import PurchaseForm from './PurchaseForm.vue'
const props = defineProps<{ order?: Detail; storeId: number | null }>()
const emit = defineEmits<{ changed: [] }>()
const catalog = useCatalogStore()
const session = useSessionStore()
const rows = ref<PurchaseRow[]>([])
const options = ref<Reference[]>([])
const draft = ref<Draft>()
const attached = ref<PurchaseDetail>()
const candidates = ref(false)
const unlinked = ref(false)
const keyword = ref('')
const total = ref(0)
const page = ref(1)
const pages = ref(0)
const busy = ref(false)
const error = ref('')
const notice = ref('')
const browsing = computed(() => !props.order || candidates.value)
const csrf = () => session.state!.csrfToken
let generation = 0
async function run(task: () => Promise<void>) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    await task()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '采购请求失败'
  } finally {
    busy.value = false
  }
}
async function load(next = 1) {
  const current = ++generation
  rows.value = []
  total.value = 0
  pages.value = 0
  attached.value = undefined
  const result = await purchases.list(
    props.storeId,
    browsing.value ? null : props.order!.header.id,
    candidates.value || unlinked.value,
    browsing.value ? keyword.value : '',
    next,
  )
  if (current !== generation) return
  const first = result.items[0]
  const detail = !browsing.value && first ? await purchases.detail(first.id) : undefined
  if (current !== generation) return
  if (detail && detail.header.salesOrderId !== props.order?.header.id)
    throw new Error('关联已变化，请刷新')
  attached.value = detail
  rows.value = result.items
  total.value = result.total
  page.value = result.page
  pages.value = Math.ceil(result.total / result.size)
}
watch(
  [() => props.order?.header.id, () => props.storeId],
  () => {
    draft.value = undefined
    candidates.value = false
    keyword.value = ''
    void run(async () => {
      options.value = await references.options()
      await load()
    })
  },
  { immediate: true },
)
function retry() {
  draft.value = undefined
  return run(() => load())
}
function referenceName(id: number | null) {
  if (!id) return '未填'
  return options.value.find((option) => option.id === id)?.name ?? '历史资料 #' + id
}
function start() {
  const preferred = (kind: string) =>
    options.value.find((r) => r.kind === kind && r.preferred)?.id ?? null
  const store = props.storeId ?? catalog.data.stores.find((s) => s.enabled)?.id
  if (!store) {
    error.value = '请先启用店铺'
    return
  }
  notice.value = ''
  error.value = ''
  draft.value = {
    storeId: store,
    salesOrderId: props.order?.header.id ?? null,
    platformId: preferred('PLATFORM'),
    warehouseId: preferred('WAREHOUSE'),
    purchaseNo: '',
    purchasedOn: new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Shanghai' }),
    total: '',
    goods: null,
    freight: null,
    note: '',
    items: [],
  }
}
function edit(row: PurchaseRow) {
  return run(async () => {
    const result = await purchases.detail(row.id)
    if (result.header.version !== row.version) throw new Error('采购已变化，请重新加载')
    draft.value = fromPurchase(result)
  })
}
function toggleCandidates() {
  candidates.value = !candidates.value
  keyword.value = ''
  return run(() => load())
}
function save(data: Draft) {
  return run(async () => {
    await purchases.save(data, csrf())
    draft.value = undefined
    keyword.value = ''
    await load()
    notice.value = '采购已保存'
    emit('changed')
  })
}
function link(row: PurchaseRow, target: number | null) {
  if (!target && !globalThis.confirm('解除关联将清除销售行选择，保留采购及实购明细。确定继续？'))
    return
  return run(async () => {
    await purchases.link(row, target, csrf())
    candidates.value = false
    await load()
    notice.value = target
      ? '已关联原采购，请编辑采购并逐行选择对应商品'
      : '已解除关联，原采购保留在国内采购中'
    emit('changed')
  })
}
</script>
<template>
  <section class="purchase">
    <div class="row">
      <h2>{{ candidates ? '关联已有采购' : '国内采购' }}</h2>
      <div v-if="!draft && !busy" class="toggles">
        <button v-if="order && !attached" type="button" @click="toggleCandidates">
          {{ candidates ? '返回' : '关联已有采购' }}
        </button>
        <button v-if="!attached && !candidates" class="primary" @click="start">＋ 新增采购</button>
      </div>
    </div>
    <PurchaseForm
      v-if="draft"
      v-model="draft"
      :busy="busy"
      :options="options"
      :order="order"
      @cancel="draft = undefined"
      @save="save"
    />
    <template v-else-if="browsing">
      <form class="search" @submit.prevent="run(() => load())">
        <input
          v-model.trim="keyword"
          type="search"
          aria-label="查询采购"
          placeholder="采购单号、亚马逊订单号或实购商品"
        />
        <div class="toggles">
          <label v-if="!order"
            ><input v-model="unlinked" type="checkbox" @change="run(() => load())" />仅未关联</label
          >
          <button :disabled="busy">查询</button><small>共 {{ total }} 笔</small>
        </div>
      </form>
      <small v-if="!order">按店铺管理，不限站点。先独立录入，再从销售订单详情关联。</small>
      <article v-for="row in rows" :key="row.id" class="row">
        <div>
          <strong>{{ row.purchaseNo || '采购 #' + row.id }}</strong><small
            >{{ row.storeName }} · {{ row.purchasedOn }}</small
          >
        </div>
        <strong>¥ {{ row.total }}</strong>
        <RouterLink v-if="row.salesOrderId" :to="'/sales/' + row.salesOrderId"
          >{{ row.orderNo }} →</RouterLink
        >
        <span v-else>未关联</span>
        <button v-if="order" class="on" :disabled="busy" @click="link(row, order.header.id)">
          关联此采购
        </button>
        <RouterLink v-else-if="row.salesOrderId" :to="'/sales/' + row.salesOrderId"
          >查看采购</RouterLink
        >
        <button v-else :disabled="busy" @click="edit(row)">查看 / 编辑</button>
      </article>
      <p v-if="!busy && !rows.length" class="hint">没有匹配的采购记录。</p>
      <div v-if="pages > 1" class="actions">
        <button :disabled="page <= 1 || busy" @click="run(() => load(page - 1))">上一页</button
        >{{ page }} / {{ pages
        }}<button :disabled="page >= pages || busy" @click="run(() => load(page + 1))">
          下一页
        </button>
      </div>
    </template>
    <template v-else-if="attached">
      <div class="row">
        <strong
          >{{ attached.header.purchaseNo || '采购 #' + attached.header.id }} ·
          {{ attached.header.purchasedOn }}</strong
        ><strong class="on">含运总成本 ¥ {{ attached.header.total }}</strong>
      </div>
      <small v-if="attached.header.goods !== null"
        >商品 ¥ {{ attached.header.goods }} · 国内运费 ¥ {{ attached.header.freight }}</small
      >
      <small
        >采购平台 · {{ referenceName(attached.header.platformId) }} · 中转仓 ·
        {{ referenceName(attached.header.warehouseId) }}</small
      >
      <p v-if="attached.header.note">{{ attached.header.note }}</p>
      <p v-if="!attached.items.length" class="hint">已保存采购成本，实购明细待补。</p>
      <article v-for="item in attached.items" :key="item.id" class="row">
        <span>{{ item.name }} × {{ item.quantity }} 包 · {{ item.actualSpec || '未填规格' }}</span>
        <small>{{
          order?.items.find((i) => i.lineId === item.salesItemId)?.name || '待指定销售行'
        }}</small>
      </article>
      <SpecCheckPanel
        v-if="order"
        :key="[order.header.version, attached.header.id, attached.header.version].join('-')"
        :order="order"
        :purchase="attached"
      />
      <RecognitionHistory v-if="attached.history.length" :history="attached.history" />
      <div class="actions">
        <button
          v-if="attached.header.canUnlink"
          :disabled="busy"
          @click="link(attached.header, null)"
        >
          解除关联</button
        ><button class="on" :disabled="busy" @click="edit(attached.header)">编辑采购</button>
      </div>
    </template>
    <p v-else-if="!busy" class="hint">尚未关联采购，可快填含运总成本或关联同店采购。</p>
    <p v-if="notice" role="status">{{ notice }}</p>
    <p v-if="error" role="alert">{{ error }} <button @click="retry">重新加载</button></p>
  </section>
</template>
<style scoped>
.purchase {
  margin-top: 16px;
  overflow-wrap: anywhere;
}
.search {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}
.search label {
  white-space: nowrap;
}
.search > input {
  min-width: 0;
  flex: 1 1 240px;
}
article {
  border-top: 1px solid #dde6ee;
  padding-top: 14px;
}
article small {
  display: block;
  margin-top: 6px;
}
</style>
