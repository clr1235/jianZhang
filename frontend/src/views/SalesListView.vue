<script setup lang="ts">
import { computed, ref, watch, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useScopeStore } from '../stores/scope'
import { useSessionStore } from '../stores/session'
import { records, statuses, orderStatus, OrderError, type Header } from '../api/orderRecords'
import './settings.css'
const scope = useScopeStore()
const session = useSessionStore()
const router = useRouter()
const route = useRoute()
const admin = computed(() => session.user?.roleCode === 'ADMIN')
const creators = ref<{ id: number; name: string }[]>([])
function queryFilters() {
  const values = { keyword: '', start: '', end: '', status: '', creator: '' }
  for (const key of Object.keys(values) as (keyof typeof values)[]) {
    const value = route.query[key]
    values[key] = typeof value === 'string' ? value : ''
  }
  if (!admin.value) values.creator = ''

  return values
}
const filters = ref(queryFilters())
const items = ref<Header[]>([])
const total = ref(0)
const page = ref(1)
const pages = ref(0)
const loading = ref(false)
const error = ref('')
let generation = 0
function apply(next = 1) {
  const query: Record<string, string> = {}
  for (const [key, value] of Object.entries(filters.value)) if (value) query[key] = value
  if (next > 1) query.page = String(next)
  if (router.resolve({ path: '/sales', query }).fullPath === route.fullPath) void load()
  else void router.replace({ path: '/sales', query })
}
function reset() {
  filters.value = { keyword: '', start: '', end: '', status: '', creator: '' }
  apply()
}
async function load() {
  const request = ++generation
  loading.value = true
  error.value = ''
  total.value = 0
  items.value = []
  pages.value = 0
  try {
    const result = await records.list({
      ...queryFilters(),
      storeId: scope.storeId,
      marketplaceId: scope.siteId,
      page: Number(route.query.page) || 1,
    })
    if (request !== generation) return
    items.value = result.items
    total.value = result.total
    page.value = result.page
    pages.value = Math.ceil(result.total / result.size)
  } catch (cause) {
    if (request !== generation) return
    error.value = cause instanceof Error ? cause.message : '订单加载失败'
    if (cause instanceof OrderError && [401, 403].includes(cause.status)) await session.refresh()
  } finally {
    if (request === generation) loading.value = false
  }
}
watch(
  () => route.fullPath,
  () => {
    if (route.path === '/sales') void load()
  },
  { immediate: true },
)
watch(
  () => [scope.storeId, scope.siteId],
  () => {
    if (route.path === '/sales') apply()
  },
)
onMounted(async () => {
  if (!admin.value) return
  try {
    creators.value = await records.creators()
  } catch {
    error.value = '创建人列表加载失败，请刷新页面。'
  }
})
</script>
<template>
  <div class="settings orders">
    <div class="row title">
      <h1>销售订单</h1>
      <button class="primary" @click="router.push('/sales/new')">＋ 新增订单</button>
    </div>
    <section>
      <div class="row">
        <h2>{{ admin ? '全部订单' : '我的订单' }}</h2>
        <small>共 {{ total }} 单 · FBM 自发货</small>
      </div>
      <form @submit.prevent="apply()">
        <div class="filters">
          <label
            >搜索<input
              v-model.trim="filters.keyword"
              type="search"
              placeholder="订单号、商品或 SKU"
          /></label>
          <label>开始日期<input v-model="filters.start" type="date" /></label>
          <label>结束日期<input v-model="filters.end" type="date" /></label>
          <label
            >订单状态<select v-model="filters.status" aria-label="订单状态">
              <option value="">全部状态</option>
              <option v-for="(label, key) in statuses" :key="key" :value="key">{{ label }}</option>
            </select></label
          >
          <label v-if="admin"
            >创建人<select v-model="filters.creator" aria-label="创建人">
              <option value="">全部创建人</option>
              <option v-for="person in creators" :key="person.id" :value="String(person.id)">
                {{ person.name }} · {{ person.id }}
              </option>
            </select></label
          >
          <div class="buttons">
            <button class="primary">查询</button><button type="button" @click="reset">重置</button>
          </div>
        </div>
      </form>
      <p v-if="error" role="alert">{{ error }}</p>
      <p v-if="loading" class="hint">正在加载订单…</p>
      <p v-else-if="!error && !items.length" class="hint">当前范围没有符合条件的订单。</p>
      <div v-else-if="items.length" class="results">
        <div class="grid labels">
          <span>订单号 / 商品</span><span>店铺 / 站点</span><span>日期 / 创建人</span
          ><span>销售额</span><span>订单状态</span><span>操作</span>
        </div>
        <div v-for="row in items" :key="row.id" class="grid entry">
          <div>
            <RouterLink :to="{ path: '/sales/' + row.id, query: route.query }">{{
              row.orderNo
            }}</RouterLink><small>{{ row.products }}</small>
          </div>
          <div>
            {{ row.storeName }}<small>{{ row.siteName }}</small>
          </div>
          <div>
            {{ row.orderedOn }}<small>{{ row.creator }}</small>
          </div>
          <strong>{{ row.currency }} {{ row.salesTotal }}</strong>
          <div class="tags">
            <span v-for="label in orderStatus(row)" :key="label">{{ label }}</span>
          </div>
          <button class="on" @click="router.push({ path: '/sales/' + row.id, query: route.query })">
            查看详情
          </button>
        </div>
      </div>
      <div v-if="pages > 1 || page > 1" class="actions">
        <button :disabled="page <= 1" @click="apply(page - 1)">上一页</button>{{ page }} / {{ pages
        }}<button :disabled="page >= pages" @click="apply(page + 1)">下一页</button>
      </div>
    </section>
  </div>
</template>
<style scoped>
.title {
  margin-bottom: 18px;
}
.filters,
.buttons,
.tags {
  display: flex;
  align-items: end;
  gap: 10px;
  flex-wrap: wrap;
}
.filters label {
  flex: 1;
  min-width: 128px;
}
.filters label:first-child {
  flex: 1.5;
  min-width: 185px;
}
.filters button {
  min-height: 42px;
}
.grid {
  display: grid;
  grid-template-columns: 2fr 1fr 1fr 1fr 1fr 96px;
  align-items: center;
  gap: 14px;
  padding: 18px 12px;
  border-bottom: 1px solid #e3ebf1;
  overflow-wrap: anywhere;
}
.labels {
  background: #f1f6fa;
  border-radius: 8px;
  font-weight: 600;
  padding-block: 12px;
}
.entry small {
  display: block;
  margin-top: 5px;
}
.entry a {
  font-weight: 650;
  text-decoration: none;
}
.entry a:hover {
  text-decoration: underline;
}
.tags span {
  border-radius: 12px;
  background: #fff3dc;
  color: #935600;
  padding: 4px 9px;
  font-size: 13px;
}
@media (max-width: 1150px) {
  .grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .labels {
    display: none;
  }
}
@media (max-width: 670px) {
  .grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    padding-inline: 0;
  }
  .entry > div:first-child {
    grid-column: 1/-1;
  }
  .filters label:first-child {
    flex-basis: 100%;
  }
}
</style>
