<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { useSessionStore } from '../stores/session'
import { blankItem, totals, type Order } from '../api/sales'
import { records, orderStatus, draftFrom, OrderError, type Detail } from '../api/orderRecords'
import PurchasePanel from '../components/PurchasePanel.vue'
import SalesItemEditor from '../components/SalesItemEditor.vue'
import './settings.css'

const route = useRoute()
const session = useSessionStore()
const id = Number(route.params.id)
const detail = ref<Detail>()
const draft = ref<Order>()
const header = computed(() => detail.value?.header)
const busy = ref(false)
const error = ref('')
const stale = ref(false)
const notice = ref('')
const admin = computed(() => session.user?.roleCode === 'ADMIN')
let sequence = 0
const amounts = computed(() => {
  const h = header.value
  if (!h) return null
  const order = draft.value
  const rate = !order || order.orderedOn === h.orderedOn ? h.rateToCny : null
  return totals(
    order ? order.items.map((i) => i.lineTotal) : [h.salesTotal],
    order ? order.platformFee : (h.platformFee ?? ''),
    rate,
  )
})
function time(value: string) {
  return new Date(value).toLocaleString('zh-CN', { timeZone: 'Asia/Shanghai', hour12: false })
}
function cancel() {
  draft.value = undefined
  error.value = ''
  notice.value = ''
  stale.value = false
}
function edit() {
  if (!detail.value) return
  cancel()
  draft.value = draftFrom(detail.value)
}
function add() {
  draft.value?.items.push(blankItem(--sequence))
}
async function run(request: () => Promise<Detail>, saved = false) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    detail.value = await request()
    cancel()
    if (saved) notice.value = '订单修改已保存'
  } catch (cause) {
    if (cause instanceof OrderError) {
      stale.value = cause.code === 'ORDER_STALE'
      if ([401, 403, 404].includes(cause.status)) {
        detail.value = undefined
        cancel()
        await session.refresh()
      }
    }
    error.value = cause instanceof Error ? cause.message : '请求失败，请重试'
  } finally {
    busy.value = false
  }
}
function reload() {
  return run(() => records.detail(id))
}
function save() {
  const order = draft.value
  const original = header.value
  if (!order || !original || stale.value) return
  return run(() => records.edit(original, order, session.state!.csrfToken), true)
}
onMounted(reload)
</script>
<template>
  <div class="settings detail">
    <div class="row title">
      <RouterLink :to="{ path: '/sales', query: route.query }">← 返回销售订单</RouterLink>
      <button v-if="header && !draft" class="primary" @click="edit">编辑订单</button>
    </div>
    <p v-if="notice" role="status">{{ notice }}</p>
    <p v-if="error" role="alert">
      {{ error }}
      <button v-if="stale || !detail" :disabled="busy" @click="reload">
        {{ stale ? '放弃本次修改并重新载入' : '重新加载' }}
      </button>
    </p>
    <template v-if="detail && header">
      <div class="row heading">
        <h1>{{ draft ? '编辑订单' : header.orderNo }}</h1>
        <small
          >{{ header.storeName }} · {{ header.siteName }} · FBM · 版本 {{ header.version }}</small
        >
      </div>
      <div class="layout">
        <form v-if="draft" @submit.prevent="save">
          <fieldset :disabled="busy || stale">
            <section>
              <div class="pair">
                <label
                  >亚马逊订单号<input
                    v-model.trim="draft.orderNo"
                    required
                    maxlength="64"
                    pattern="[A-Za-z0-9_\-]+"
                /></label>
                <label>订单日期<input v-model="draft.orderedOn" required type="date" /></label>
                <label
                  >预估平台费（整单）<input
                    v-model.trim="draft.platformFee"
                    inputmode="decimal"
                    pattern="[0-9]{1,15}(\.[0-9]{1,4})?"
                    placeholder="未知留空"
                /></label>
                <label>订单备注<input v-model.trim="draft.note" maxlength="1000" /></label>
              </div>
              <small
                >修改日期或原单缺少汇率时，保存会按下单日期取汇率。其他修改保留原汇率和档案快照。</small
              >
            </section>
            <SalesItemEditor
              v-for="(line, index) in draft.items"
              :key="line.key"
              :model-value="line"
              :scope="draft"
              :position="index + 1"
              :removable="draft.items.length > 1 && (!line.lineId || !line.skuId || admin)"
              @update:model-value="draft.items[index] = $event"
              @remove="draft.items.splice(index, 1)"
              @busy="busy = $event"
            />
            <button type="button" class="on" @click="add">＋ 添加商品</button>
          </fieldset>
          <div class="actions">
            <button type="button" :disabled="busy" @click="cancel">取消</button>
            <button class="primary" :disabled="busy || stale">保存修改</button>
          </div>
        </form>
        <div v-else class="read">
          <section>
            <div class="row">
              <h2>订单信息</h2>
              <span class="on">{{ orderStatus(header).join(' · ') }}</span>
            </div>
            <div class="pair">
              <div>
                <small>下单日期</small>
                <p>{{ header.orderedOn }}</p>
              </div>
              <div>
                <small>创建人</small>
                <p>{{ header.creator }}</p>
              </div>
              <div>
                <small>最后修改人</small>
                <p>{{ header.editor }}</p>
              </div>
              <div>
                <small>最后修改时间（北京时间）</small>
                <p>{{ time(header.updatedAt) }}</p>
              </div>
            </div>
            <p class="hint">备注 · {{ header.note || '—' }}</p>
          </section>
          <section>
            <h2>销售明细 · {{ detail.items.length }} 行</h2>
            <article v-for="line in detail.items" :key="line.lineId">
              <div class="row">
                <strong>{{ line.name }} × {{ line.quantity }}</strong
                ><strong>{{ header.currency }} {{ line.lineTotal }}</strong>
              </div>
              <small
                >{{ line.sku || '无 SKU' }} · {{ line.skuId ? '档案商品' : '临时商品' }} · 每份
                {{ line.salePieces }} 件 / 每包 {{ line.packPieces }} 件</small
              >
              <div class="chips">
                <span v-for="(v, k) in line.attributes" :key="k">{{ k }} · {{ v }}</span>
              </div>
              <small
                >必核项目 · {{ ['商品', ...line.requiredAttributes, '数量'].join('、') }}</small
              >
            </article>
          </section>
        </div>
        <section class="summary">
          <div class="row">
            <h2>销售汇总</h2>
            <strong class="on">{{ header.currency }}</strong>
          </div>
          <div class="row">
            <small>销售总额</small><strong>{{ amounts?.sales ?? '—' }}</strong>
          </div>
          <div class="row">
            <small>预估平台费</small
            ><strong>{{
              draft ? draft.platformFee || '待补' : (header.platformFee ?? '待补')
            }}</strong>
          </div>
          <div class="row">
            <small>预计回款</small><strong>{{ amounts?.net ?? '—' }}</strong>
          </div>
          <p class="hint">
            {{
              draft && draft.orderedOn !== header.orderedOn
                ? '保存时重新取汇率'
                : header.rateToCny
                  ? '1 ' + header.currency + ' ≈ ' + header.rateToCny + ' CNY'
                  : '汇率待补'
            }}
          </p>
          <div class="row">
            <small>销售收入（元）</small><strong>{{ amounts?.salesCny ?? '—' }}</strong>
          </div>
          <div class="row">
            <small>预计回款（元）</small><strong>{{ amounts?.netCny ?? '—' }}</strong>
          </div>
        </section>
      </div>
      <PurchasePanel v-if="!draft" :order="detail" :store-id="header.storeId" @changed="reload" />
      <section class="history">
        <h2>改动记录</h2>
        <article v-for="(event, index) in detail.history" :key="index">
          <div class="row">
            <strong>{{ event.actor }}</strong><small>{{ time(event.time) }} · 北京时间</small>
          </div>
          <p v-for="(change, i) in event.changes" :key="i">{{ change }}</p>
        </article>
      </section>
    </template>
  </div>
</template>
<style scoped>
.layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(275px, 30%);
  align-items: start;
  gap: 18px;
}
.read,
fieldset,
article {
  display: grid;
  gap: 14px;
  grid-template-columns: minmax(0, 1fr);
}
.title a {
  font-weight: 600;
  text-decoration: none;
}
.history,
[role='alert'],
[role='status'] {
  margin-top: 18px;
}
article {
  padding-top: 14px;
  border-top: 1px solid #e0e9ee;
  gap: 9px;
  overflow-wrap: anywhere;
}
.summary {
  overflow-wrap: anywhere;
}
@media (max-width: 1100px) {
  .layout {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
