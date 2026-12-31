<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Box } from '@element-plus/icons-vue'
import { useScopeStore } from '../stores/scope'
import { useSessionStore } from '../stores/session'
import PurchaseSources from '../components/PurchaseSources.vue'
import ProductEditor from '../components/ProductEditor.vue'
import {
  products,
  modes,
  blankVariant,
  editProduct,
  type Draft,
  type Mode,
  type Entry,
} from '../api/products'
import './settings.css'
const scope = useScopeStore()
const session = useSessionStore()
const admin = computed(() => session.user?.roleCode === 'ADMIN')
const keyword = ref('')
const mode = ref<Mode | ''>('')
const selected = ref<Entry>()
const draft = ref<Draft>()
const rows = ref<Entry[]>([])
const page = ref(1)
const pages = ref(1)
const total = ref(0)
const busy = ref(false)
const error = ref('')
const notice = ref('')
let generation = 0
function scopeName(storeId: number, marketplaceId: number) {
  const shop = scope.stores.find((item) => item.id === storeId)
  return [shop?.name, shop?.sites.find((item) => item.id === marketplaceId)?.name].join(' · ')
}
async function run(task: (request: number) => Promise<void>) {
  const request = ++generation
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    await task(request)
  } catch (cause) {
    if (request === generation)
      error.value = cause instanceof Error ? cause.message : '请求失败，请刷新重试'
  } finally {
    if (request === generation) busy.value = false
  }
}
function load(target = 1, message = '') {
  rows.value = []
  total.value = 0
  pages.value = 1
  return run(async (request) => {
    const result = await products.list({
      storeId: scope.storeId,
      marketplaceId: scope.siteId,
      keyword: keyword.value,
      mode: mode.value,
      page: target,
    })
    if (request !== generation) return
    rows.value = result.items
    total.value = result.total
    page.value = result.page
    pages.value = Math.ceil(result.total / result.size)
    notice.value = message
  })
}
watch(
  () => [scope.storeId, scope.siteId],
  () => {
    selected.value = undefined
    if (!draft.value) void load()
  },
  { immediate: true },
)
function closeSources() {
  selected.value = undefined
  return load(page.value)
}
function resetSearch() {
  keyword.value = ''
  mode.value = ''
  return load()
}
function create() {
  if (!scope.storeId || !scope.siteId) return
  draft.value = {
    storeId: scope.storeId,
    marketplaceId: scope.siteId,
    name: '',
    enabled: true,
    mode: 'UNSET',
    requiredAttributes: [],
    variants: [blankVariant()],
  }
  error.value = ''
}
function edit(id: number) {
  return run(async (request) => {
    const entries = await products.detail(id)
    if (request === generation) draft.value = editProduct(entries)
  })
}
function close(message = '') {
  draft.value = undefined
  if (message) {
    keyword.value = ''
    mode.value = ''
  }
  return load(1, message)
}
function save() {
  if (busy.value) return
  return run(async () => {
    if (!draft.value) return
    await products.save(draft.value, session.state!.csrfToken)
    await close('商品已保存')
  })
}
</script>
<template>
  <div class="settings products">
    <PurchaseSources
      v-if="selected"
      :product="selected"
      :scope-name="scopeName(selected.storeId, selected.marketplaceId)"
      @close="closeSources"
    />
    <ProductEditor
      v-else-if="draft && admin"
      v-model="draft"
      :scope-name="scopeName(draft.storeId, draft.marketplaceId)"
      :busy="busy"
      :error="error"
      @save="save"
      @cancel="close()"
    />
    <template v-else>
      <div class="row title">
        <h1>商品管理</h1>
        <button
          v-if="admin"
          class="primary"
          :disabled="busy || !scope.storeId || !scope.siteId"
          @click="create"
        >
          ＋ 新增商品
        </button>
      </div>
      <section>
        <div class="row">
          <h2>商品档案</h2>
          <small>共 {{ total }} 个销售 SKU</small>
        </div>
        <p v-if="admin && (!scope.storeId || !scope.siteId)" class="hint">
          新增商品前，请在顶部选择一家店铺和一个站点。
        </p>
        <form class="filters" @submit.prevent="load()">
          <input
            v-model.trim="keyword"
            type="search"
            placeholder="商品名称 / 销售 SKU"
            aria-label="搜索商品"
          />
          <select v-model="mode" aria-label="核对方式" @change="load()">
            <option value="">全部核对方式</option>
            <option v-for="(label, key) in modes" :key="key" :value="key">{{ label }}</option>
          </select>
          <button class="primary">查询</button>
          <button type="button" @click="resetSearch">重置</button>
        </form>
        <p v-if="notice" role="status">{{ notice }}</p>
        <p v-if="error" role="alert">{{ error }}</p>
        <div v-if="rows.length" class="records">
          <div class="record labels">
            <span>商品名称 / 店铺站点</span><span>销售 SKU</span><span>自定义属性</span
            ><span>核对方式</span><span>状态</span><span>采购来源</span
            ><span v-if="admin">操作</span>
          </div>
          <div v-for="row in rows" :key="row.variant.id" class="record">
            <div class="name">
              <Box />
              <div>
                <strong>{{ row.name }}</strong><small>{{
                  scopeName(row.storeId, row.marketplaceId)
                }}</small>
              </div>
            </div>
            <strong class="sku">{{ row.variant.sku }}</strong>
            <div class="chips">
              <span v-for="(value, key) in row.variant.attributes" :key="key"
                >{{ key }} · {{ value }}</span
              ><small v-if="!Object.keys(row.variant.attributes).length">无属性</small>
            </div>
            <div class="rule-label">
              <span class="mode" :class="{ specified: row.mode === 'SPEC' }">{{
                modes[row.mode]
              }}</span><small v-if="row.mode === 'SPEC'">{{
                ['商品', ...row.requiredAttributes, '数量'].join('、')
              }}</small>
            </div>
            <span :class="{ on: row.productEnabled && row.variant.enabled }">{{
              !row.productEnabled ? '商品停用' : row.variant.enabled ? '在用' : '变体停用'
            }}</span>
            <button class="on" @click="selected = row">
              {{ row.sourceCount ? row.sourceCount + ' 个来源' : '查看来源'
              }}<small v-if="row.pendingCount">{{ row.pendingCount }} 待审核</small>
            </button>
            <button v-if="admin" class="on" :disabled="busy" @click="edit(row.productId)">
              编辑
            </button>
          </div>
        </div>
        <p v-else-if="!error" class="hint">
          {{ busy ? '正在加载商品…' : '当前范围没有匹配的商品。' }}
        </p>
        <div v-if="pages > 1" class="actions">
          <button :disabled="page <= 1" @click="load(page - 1)">上一页</button>{{ page }} /
          {{ pages }}<button :disabled="page >= pages" @click="load(page + 1)">下一页</button>
        </div>
      </section>
    </template>
  </div>
</template>
<style scoped>
.title {
  margin-bottom: 18px;
}
.filters {
  grid-template-columns: minmax(0, 350px) minmax(0, 200px) auto auto;
  justify-content: start;
  gap: 10px;
}
.filters select {
  margin: 0;
}
.record {
  display: grid;
  grid-template-columns: 1.6fr 1.1fr 1.5fr 1fr 0.7fr 92px 60px;
  gap: 12px;
  align-items: center;
  padding: 16px 12px;
  border-bottom: 1px solid #e4ebf0;
  overflow-wrap: anywhere;
}
.labels {
  background: #f1f6fa;
  border-radius: 8px;
  font-weight: 600;
  padding-block: 12px;
}
.name {
  display: flex;
  align-items: center;
  gap: 12px;
}
.name small {
  display: block;
  margin-top: 6px;
}
.name svg {
  width: 38px;
  flex: none;
  padding: 8px;
  color: #008578;
  background: #e5f8f2;
  border-radius: 9px;
}
.rule-label {
  display: grid;
  gap: 7px;
  min-width: 0;
}
.mode.specified {
  background: #def6ec;
  color: #006e60;
}
.mode {
  color: #48627f;
  background: #edf4fc;
  border-radius: 16px;
  padding: 5px 9px;
  width: fit-content;
  font-size: 13px;
}
.record button small {
  display: block;
  color: #995300;
}
.record button {
  padding-inline: 8px;
}
@media (max-width: 1100px) {
  .record {
    grid-template-columns: 1fr 1fr;
  }
  .labels {
    display: none;
  }
  .sku:before {
    content: 'SKU · ';
  }
}
@media (max-width: 680px) {
  .filters {
    grid-template-columns: 1fr 1fr;
  }
  .filters input,
  .filters select,
  .name,
  .sku,
  .chips {
    grid-column: 1/-1;
  }
  .record {
    padding-inline: 0;
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
